// AI 辅助测试（ZCode）。验证 A03 的验收标准：统计值必须与实际订单数据一致。
package cn.shiguang.shop;

import static cn.shiguang.shop.ShopTestSupport.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:adminstats;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000",
      // 本类按自己写入的订单逐项核对统计值，预置演示订单会混入销售额，因此关闭。
      "shop.demo.seed-orders=false"
    })
@AutoConfigureMockMvc
@Transactional
class AdminStatsConsistencyTest {
  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired ObjectMapper json;

  /** 直接写入一笔订单及其商品快照：金额 amount，状态 status；已付款的状态带有今天的付款时间。 这样统计值可以由传入的金额直接算出，便于逐项核对。 */
  private void order(long user, String status, int amount, boolean sample) {
    boolean paid = !"PENDING_PAYMENT".equals(status) && !"CANCELLED".equals(status);
    String number = "STATS-" + UUID.randomUUID().toString().substring(0, 12);
    jdbc.sql(
            "INSERT INTO shop_order (order_number, user_id, request_key, status, total_amount,"
                + " recipient_name, recipient_email, recipient_phone, shipping_address,"
                + " paid_at, sample) VALUES (:number, :user, :key, :status, :amount,"
                + " '测试顾客', 'stats@example.test', '13800000000', '校园测试地址第一教学楼',"
                + " :paidAt, :sample)")
        .param("number", number)
        .param("user", user)
        .param("key", number)
        .param("status", status)
        .param("amount", new BigDecimal(amount))
        .param("paidAt", paid ? LocalDateTime.now() : null)
        .param("sample", sample)
        .update();
    long order =
        jdbc.sql("SELECT id FROM shop_order WHERE order_number=:number")
            .param("number", number)
            .query(Long.class)
            .single();
    jdbc.sql(
            "INSERT INTO order_item (order_id, product_id, product_name, image_url, unit_price,"
                + " quantity) VALUES (:order, 1, '山野随行笔记本', '/images/notebook.svg',"
                + " :amount, 1)")
        .param("order", order)
        .param("amount", new BigDecimal(amount))
        .update();
  }

  private JsonNode stats(String query) throws Exception {
    byte[] body =
        mvc.perform(get("/api/admin/stats" + query).with(authentication(admin())))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    return json.readTree(body);
  }

  private Map<String, Integer> countsByStatus(JsonNode distribution) {
    Map<String, Integer> counts = new HashMap<>();
    for (JsonNode row : distribution) {
      counts.put(row.get("status").asText(), row.get("count").asInt());
    }
    return counts;
  }

  @Test
  void summaryMatchesTheOrdersItIsComputedFrom() throws Exception {
    long user = ShopTestSupport.newUser(jdbc);
    order(user, "PAID", 100, false);
    order(user, "PAID", 30, false);
    order(user, "SHIPPED", 70, false);
    order(user, "COMPLETED", 50, false);
    // 待付款与已取消的订单不计入销售额。
    order(user, "PENDING_PAYMENT", 999, false);
    order(user, "CANCELLED", 999, false);
    JsonNode stats = stats("");
    // 销售额只统计已付款、已发货、已完成的订单：100 + 30 + 70 + 50。
    assertThat(stats.get("summary").get("revenue").decimalValue()).isEqualByComparingTo("250.00");
    assertThat(stats.get("summary").get("totalOrders").asInt()).isEqualTo(6);
    assertThat(stats.get("summary").get("pendingShipment").asInt()).isEqualTo(2);
    assertThat(stats.get("summary").get("pendingPayment").asInt()).isEqualTo(1);
    assertThat(countsByStatus(stats.get("statusDistribution")))
        .containsExactlyInAnyOrderEntriesOf(
            Map.of(
                "PAID", 2,
                "SHIPPED", 1,
                "COMPLETED", 1,
                "PENDING_PAYMENT", 1,
                "CANCELLED", 1));
    // 趋势图每天的销售额之和、畅销商品的销售额之和都必须等于总销售额。
    BigDecimal trendTotal = BigDecimal.ZERO;
    for (JsonNode point : stats.get("trend")) {
      trendTotal = trendTotal.add(point.get("revenue").decimalValue());
    }
    assertThat(trendTotal).isEqualByComparingTo("250.00");
    JsonNode top = stats.get("topProducts").get(0);
    assertThat(top.get("units").asInt()).isEqualTo(4);
    assertThat(top.get("revenue").decimalValue()).isEqualByComparingTo("250.00");
  }

  @Test
  void sampleOrdersCanBeExcludedFromTheReport() throws Exception {
    long user = ShopTestSupport.newUser(jdbc);
    order(user, "PAID", 100, true);
    order(user, "PAID", 40, false);
    assertThat(stats("").get("summary").get("revenue").decimalValue())
        .isEqualByComparingTo("140.00");
    JsonNode excluded = stats("?includeSamples=false");
    assertThat(excluded.get("summary").get("revenue").decimalValue()).isEqualByComparingTo("40.00");
    assertThat(excluded.get("summary").get("totalOrders").asInt()).isEqualTo(1);
  }
}
