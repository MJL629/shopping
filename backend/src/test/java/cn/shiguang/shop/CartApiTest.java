// AI 辅助测试（ZCode）。通过 HTTP 验证购物袋接口的校验、权限与用户隔离（C03）。
package cn.shiguang.shop;

import static cn.shiguang.shop.ShopTestSupport.customer;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:cartapi;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000",
      // 本类断言商品 1 的库存是迁移写入的初始值，预置演示订单会扣减库存，因此关闭。
      "shop.demo.seed-orders=false"
    })
@AutoConfigureMockMvc
@Transactional
class CartApiTest {
  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired ObjectMapper json;

  long user;

  @BeforeEach
  void createCustomer() {
    user = ShopTestSupport.newUser(jdbc);
  }

  private String body(Object value) throws Exception {
    return json.writeValueAsString(value);
  }

  @Test
  void anonymousReadsAndUnsignedWritesAreRejected() throws Exception {
    mvc.perform(get("/api/cart")).andExpect(status().isUnauthorized());
    // 写操作必须携带 CSRF 令牌，即使已经登录。
    mvc.perform(
            post("/api/cart")
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", 1, "quantity", 1))))
        .andExpect(status().isForbidden());
  }

  @Test
  void amountsAndCountsComeFromTheDatabase() throws Exception {
    // 商品 1 为单价 28.00 的原创笔记本。
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", 1, "quantity", 2))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(2))
        .andExpect(jsonPath("$.totalAmount").value(56.00))
        .andExpect(jsonPath("$.items[0].productId").value(1))
        .andExpect(jsonPath("$.items[0].stock").value(80));
  }

  @Test
  void invalidQuantitiesAndUnknownProductsAreRejected() throws Exception {
    for (int quantity : new int[] {0, 100}) {
      mvc.perform(
              post("/api/cart")
                  .with(csrf())
                  .with(authentication(customer(user)))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body(Map.of("productId", 1, "quantity", quantity))))
          .andExpect(status().isBadRequest());
    }
    // 缺少商品编号时校验失败，而不是落到商品 0 上。
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("quantity", 1))))
        .andExpect(status().isBadRequest());
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", 999999, "quantity", 1))))
        .andExpect(status().isNotFound());
  }

  @Test
  void stockAndShelfStatusLimitWhatCanBeAdded() throws Exception {
    jdbc.sql("UPDATE product SET stock=3 WHERE id=1").update();
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", 1, "quantity", 4))))
        .andExpect(status().isConflict());
    // 已下架的商品不能再加入购物袋。
    jdbc.sql("UPDATE product SET active=FALSE WHERE id=2").update();
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", 2, "quantity", 1))))
        .andExpect(status().isConflict());
  }

  @Test
  void quantityCanBeChangedAndItemRemoved() throws Exception {
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", 1, "quantity", 2))))
        .andExpect(status().isOk());
    mvc.perform(
            put("/api/cart/1")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("quantity", 5))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.quantity").value(5))
        .andExpect(jsonPath("$.totalAmount").value(140.00));
    mvc.perform(
            put("/api/cart/1")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("quantity", 0))))
        .andExpect(status().isBadRequest());
    mvc.perform(delete("/api/cart/1").with(csrf()).with(authentication(customer(user))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(0)))
        .andExpect(jsonPath("$.quantity").value(0));
  }

  @Test
  void cartsAreIsolatedPerCustomer() throws Exception {
    long other = ShopTestSupport.newUser(jdbc);
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(user)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("productId", 1, "quantity", 1))))
        .andExpect(status().isOk());
    mvc.perform(get("/api/cart").with(authentication(customer(other))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(0)));
    mvc.perform(get("/api/cart").with(authentication(customer(user))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items", hasSize(1)));
  }
}
