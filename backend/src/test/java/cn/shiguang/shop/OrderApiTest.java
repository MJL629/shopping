// AI 辅助测试（ZCode）。通过 HTTP 走通下单、演示付款、取消与确认收货，并验证幂等与越权（C04、C06）。
package cn.shiguang.shop;

import static cn.shiguang.shop.ShopTestSupport.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:orderapi;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000",
      // 本类断言订单表起初为空、商品 1 的库存为初始值，因此不写入预置演示订单。
      "shop.demo.seed-orders=false"
    })
@AutoConfigureMockMvc
@Transactional
class OrderApiTest {
  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired ObjectMapper json;

  long user;

  @BeforeEach
  void createCustomer() {
    user = ShopTestSupport.newUser(jdbc);
  }

  private Map<String, Object> address() {
    // 故意带上金额字段：服务端必须忽略客户端提交的金额。
    Map<String, Object> address = new HashMap<>();
    address.put("recipientName", "测试顾客");
    address.put("recipientEmail", "test@example.test");
    address.put("recipientPhone", "13800000000");
    address.put("shippingAddress", "校园测试地址第一教学楼");
    address.put("totalAmount", 1);
    return address;
  }

  private void addToCart(int productId, int quantity) throws Exception {
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    json.writeValueAsString(Map.of("productId", productId, "quantity", quantity))))
        .andExpect(status().isOk());
  }

  private ResultActions checkout(String key, Map<String, Object> address) throws Exception {
    MockHttpServletRequestBuilder request =
        post("/api/orders")
            .with(csrf())
            .with(authentication(customer(user)))
            .contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsBytes(address));
    if (key != null) request = request.header("Idempotency-Key", key);
    return mvc.perform(request);
  }

  /** 以当前顾客身份调用 /api/orders/{id}/pay、cancel 或 complete。 */
  private ResultActions action(long orderId, String name) throws Exception {
    return mvc.perform(
        post("/api/orders/" + orderId + "/" + name)
            .with(csrf())
            .with(authentication(customer(user))));
  }

  private long createOrder(int quantity) throws Exception {
    addToCart(1, quantity);
    String response =
        checkout(UUID.randomUUID().toString(), address())
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return json.readTree(response).get("id").asLong();
  }

  private ResultActions listOrders() throws Exception {
    return mvc.perform(get("/api/orders").with(authentication(customer(user))));
  }

  private int stockOfNotebook() {
    return jdbc.sql("SELECT stock FROM product WHERE id=1").query(Integer.class).single();
  }

  @Test
  void checkoutNeedsAWellFormedKeyAndAValidAddress() throws Exception {
    addToCart(1, 1);
    checkout(null, address()).andExpect(status().isBadRequest());
    checkout("too-short", address()).andExpect(status().isBadRequest());
    Map<String, Object> invalid = address();
    invalid.put("recipientEmail", "not-an-email");
    checkout(UUID.randomUUID().toString(), invalid).andExpect(status().isBadRequest());
    // 三次失败的请求都没有生成订单，也没有扣库存。
    assertThat(jdbc.sql("SELECT COUNT(*) FROM shop_order").query(Long.class).single()).isZero();
    assertThat(stockOfNotebook()).isEqualTo(80);
  }

  @Test
  void anEmptyCartCannotBeCheckedOut() throws Exception {
    checkout(UUID.randomUUID().toString(), address()).andExpect(status().isConflict());
  }

  @Test
  void theOrderAmountComesFromTheDatabaseNotTheClient() throws Exception {
    addToCart(1, 2);
    checkout(UUID.randomUUID().toString(), address())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
        .andExpect(jsonPath("$.totalAmount").value(56.00))
        .andExpect(jsonPath("$.items[0].unitPrice").value(28.00))
        .andExpect(jsonPath("$.items[0].quantity").value(2))
        // 尚未付款的订单没有付款记录。
        .andExpect(jsonPath("$.payment").value(nullValue()));
    assertThat(stockOfNotebook()).isEqualTo(78);
    // 下单成功后购物袋被清空。
    mvc.perform(get("/api/cart").with(authentication(customer(user))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(0));
  }

  @Test
  void replayingTheSameKeyReturnsTheSameOrderWithoutChargingStockTwice() throws Exception {
    addToCart(1, 2);
    String key = UUID.randomUUID().toString();
    long first =
        json.readTree(checkout(key, address()).andReturn().getResponse().getContentAsString())
            .get("id")
            .asLong();
    // 模拟客户端重试：购物袋被重新填上同样的商品，再发一次相同的幂等键。
    addToCart(1, 2);
    long second =
        json.readTree(checkout(key, address()).andReturn().getResponse().getContentAsString())
            .get("id")
            .asLong();
    assertThat(second).isEqualTo(first);
    assertThat(stockOfNotebook()).isEqualTo(78);
  }

  @Test
  void cancellationRestoresStockAndClosesTheOrder() throws Exception {
    long order = createOrder(1);
    // 未发货的订单不能确认收货。
    action(order, "complete").andExpect(status().isConflict());
    action(order, "cancel")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
    assertThat(stockOfNotebook()).isEqualTo(80);
    // 重复取消是幂等的：仍返回已取消状态，库存不会再次恢复。
    action(order, "cancel")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CANCELLED"));
    assertThat(stockOfNotebook()).isEqualTo(80);
    // 已取消的订单不能再付款。
    action(order, "pay").andExpect(status().isConflict());
  }

  @Test
  void paymentIsIdempotentAndPrecedesShipmentAndCompletion() throws Exception {
    long order = createOrder(1);
    action(order, "complete").andExpect(status().isConflict());
    action(order, "pay")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PAID"))
        .andExpect(jsonPath("$.paidAt").isNotEmpty())
        // 付款记录随订单一起返回，顾客可以核对付款方式、金额与流水号。
        .andExpect(jsonPath("$.payment.method").value("DEMO"))
        .andExpect(jsonPath("$.payment.amount").value(28.00))
        .andExpect(jsonPath("$.payment.referenceNumber").value(startsWith("DEMO-")));
    // 重复付款返回同一状态，且只有一条付款记录。
    action(order, "pay").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
    assertThat(
            jdbc.sql("SELECT COUNT(*) FROM payment_record WHERE order_id=:order")
                .param("order", order)
                .query(Long.class)
                .single())
        .isEqualTo(1);
    // 已付款的订单不能取消；未发货时不能确认收货。
    action(order, "cancel").andExpect(status().isConflict());
    action(order, "complete").andExpect(status().isConflict());
  }

  @Test
  void ordersCanBeListedByStatusAndPage() throws Exception {
    createOrder(1);
    long paid = createOrder(1);
    createOrder(1);
    action(paid, "pay").andExpect(status().isOk());
    listOrders()
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(3))
        .andExpect(jsonPath("$.items", hasSize(3)));
    mvc.perform(get("/api/orders").with(authentication(customer(user))).param("status", "PAID"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.items[0].id").value(paid))
        .andExpect(jsonPath("$.items[0].payment.method").value("DEMO"));
    mvc.perform(get("/api/orders").with(authentication(customer(user))).param("size", "2"))
        .andExpect(jsonPath("$.total").value(3))
        .andExpect(jsonPath("$.items", hasSize(2)));
    mvc.perform(
            get("/api/orders")
                .with(authentication(customer(user)))
                .param("size", "2")
                .param("page", "2"))
        .andExpect(jsonPath("$.items", hasSize(1)));
  }

  @Test
  void anotherCustomersOrderIsInvisible() throws Exception {
    long order = createOrder(1);
    long other = ShopTestSupport.newUser(jdbc);
    mvc.perform(get("/api/orders/" + order).with(authentication(customer(other))))
        .andExpect(status().isNotFound());
    mvc.perform(
            post("/api/orders/" + order + "/pay")
                .with(csrf())
                .with(authentication(customer(other))))
        .andExpect(status().isNotFound());
    mvc.perform(get("/api/orders").with(authentication(customer(other))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(0));
  }
}
