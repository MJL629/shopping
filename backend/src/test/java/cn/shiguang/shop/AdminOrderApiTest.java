// AI 辅助测试（ZCode）。通过 HTTP 验证后台发货接口（C05）：只有已付款的订单可以发货，发货后生成邮件任务。
package cn.shiguang.shop;

import static cn.shiguang.shop.ShopTestSupport.admin;
import static cn.shiguang.shop.ShopTestSupport.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:adminorder;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000",
      "shop.demo.seed-orders=false"
    })
@AutoConfigureMockMvc
@Transactional
class AdminOrderApiTest {
  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired ObjectMapper json;

  long user;

  /** 以顾客身份把一件商品下单，返回订单编号；订单此时为待付款。 */
  private long createOrder() throws Exception {
    user = ShopTestSupport.newUser(jdbc);
    var customer = authentication(customer(user));
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(customer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":1,\"quantity\":1}"))
        .andExpect(status().isOk());
    String created =
        mvc.perform(
                post("/api/orders")
                    .with(csrf())
                    .with(customer)
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        json.writeValueAsBytes(
                            Map.of(
                                "recipientName", "测试顾客",
                                "recipientEmail", "test@example.test",
                                "recipientPhone", "13800000000",
                                "shippingAddress", "校园测试地址第一教学楼"))))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return json.readTree(created).get("id").asLong();
  }

  private void pay(long order) throws Exception {
    mvc.perform(
            post("/api/orders/" + order + "/pay").with(csrf()).with(authentication(customer(user))))
        .andExpect(status().isOk());
  }

  private MockHttpServletRequestBuilder ship(long id, String tracking) throws Exception {
    return post("/api/admin/orders/" + id + "/ship")
        .with(csrf())
        .with(authentication(admin()))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsBytes(Map.of("trackingNumber", tracking)));
  }

  @Test
  void onlyAPaidOrderCanBeShippedAndOnlyOnce() throws Exception {
    long order = createOrder();
    // 未付款的订单不能发货。
    mvc.perform(ship(order, "SF1234567890")).andExpect(status().isConflict());
    pay(order);

    String shipped =
        mvc.perform(ship(order, "SF1234567890"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    JsonNode view = json.readTree(shipped);
    assertThat(view.get("status").asText()).isEqualTo("SHIPPED");
    assertThat(view.get("trackingNumber").asText()).isEqualTo("SF1234567890");
    assertThat(view.hasNonNull("shippedAt")).isTrue();
    // 发货与邮件任务在同一事务中写入：发货成功后发件箱里正好有一条邮件任务。
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM mail_outbox WHERE order_id = :order")
                .param("order", order)
                .query(Long.class)
                .single())
        .isEqualTo(1);
    // 已发货的订单不能重复发货。
    mvc.perform(ship(order, "SF-AGAIN")).andExpect(status().isConflict());
  }

  @Test
  void aTrackingNumberIsRequired() throws Exception {
    long order = createOrder();
    pay(order);
    String body =
        mvc.perform(ship(order, "  "))
            .andExpect(status().isBadRequest())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(json.readTree(body).get("detail").asText()).isEqualTo("请填写物流单号");
  }

  @Test
  void onlyAdministratorsCanShip() throws Exception {
    long order = createOrder();
    pay(order);
    mvc.perform(
            post("/api/admin/orders/" + order + "/ship")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"trackingNumber\":\"SF1234567890\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(
            post("/api/admin/orders/" + order + "/ship")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"trackingNumber\":\"SF1234567890\"}"))
        .andExpect(status().isUnauthorized());
  }
}
