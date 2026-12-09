// AI 辅助测试（ZCode）。验证预置演示订单（shop.demo.seed-orders=true）自身满足的约束。
package cn.shiguang.shop;

import static cn.shiguang.shop.ShopTestSupport.admin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 预置数据在上下文启动时就已经提交，因此本类不使用 @Transactional，只读取并核对。
 *
 * <p>其余测试类默认关闭预置数据以便断言初始值；预置逻辑的覆盖由本类单独负责。
 */
@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:demoseed;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000",
      // 预置订单属于体验顾客 demo，所以需要同时给出 demo 的密码。
      "shop.demo.customer-password=demo-customer-password",
      "shop.demo.seed-orders=true"
    })
@AutoConfigureMockMvc
class DemoDataSeederTest {
  /** 已付款的三种状态。 */
  private static final List<String> PAID = List.of("PAID", "SHIPPED", "COMPLETED");

  @Autowired JdbcClient jdbc;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired DemoDataSeeder seeder;

  private long count(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }

  @Test
  void sampleOrdersAreMarkedAndMatchTheirPayments() {
    assertThat(count("SELECT COUNT(*) FROM shop_order WHERE sample = TRUE"))
        .isEqualTo(DemoDataSeeder.SAMPLE_ORDERS);
    // 每笔预置订单都属于体验顾客 demo 并带固定的幂等键；带标记的订单全部满足这两点。
    assertThat(
            count(
                """
                SELECT COUNT(*) FROM shop_order o
                WHERE o.sample = TRUE
                  AND (o.request_key NOT LIKE 'showcase-v1-%'
                       OR o.user_id <> (SELECT id FROM app_user WHERE username = 'demo'))
                """))
        .isZero();
    // 已付款的订单恰好对应一条付款记录，未付款和已取消的订单没有付款记录。
    assertThat(
            count(
                """
                SELECT COUNT(*) FROM shop_order o
                LEFT JOIN payment_record p ON p.order_id = o.id
                WHERE o.sample = TRUE
                  AND ((o.status IN ('PAID', 'SHIPPED', 'COMPLETED') AND p.id IS NULL)
                       OR (o.status IN ('PENDING_PAYMENT', 'CANCELLED') AND p.id IS NOT NULL))
                """))
        .isZero();
    // 已付款的预置订单会扣减库存，扣减之后不能出现负库存。
    assertThat(count("SELECT COUNT(*) FROM product WHERE stock < 0")).isZero();
  }

  @Test
  void samplePaymentsShowUpInTheAdminOrderList() throws Exception {
    byte[] body =
        mvc.perform(get("/api/admin/orders").param("size", "50").with(authentication(admin())))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    JsonNode items = json.readTree(body).get("items");
    int paid = 0;
    for (JsonNode order : items) {
      if (PAID.contains(order.get("status").asText())) {
        // 已付款的预置订单带着 FIXTURE 付款记录，与顾客的真实演示付款（DEMO）区分开。
        assertThat(order.get("payment").get("method").asText()).isEqualTo("FIXTURE");
        assertThat(order.get("payment").get("amount").decimalValue())
            .isEqualByComparingTo(order.get("totalAmount").decimalValue());
        paid++;
      } else {
        assertThat(order.get("payment").isNull()).isTrue();
      }
    }
    assertThat(paid).isGreaterThan(0);
  }

  @Test
  void runningTheSeederAgainAddsNothing() {
    long before = count("SELECT COUNT(*) FROM shop_order");
    seeder.run(new DefaultApplicationArguments());
    assertThat(count("SELECT COUNT(*) FROM shop_order")).isEqualTo(before);
  }
}
