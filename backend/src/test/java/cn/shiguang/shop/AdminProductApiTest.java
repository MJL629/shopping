// AI 辅助测试（ZCode）。通过 HTTP 验证后台商品目录管理（A01）的权限、校验、下架与重新上架。
package cn.shiguang.shop;

import static cn.shiguang.shop.ShopTestSupport.admin;
import static cn.shiguang.shop.ShopTestSupport.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.HashMap;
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
      "spring.datasource.url=jdbc:h2:mem:adminproduct;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000"
    })
@AutoConfigureMockMvc
@Transactional
class AdminProductApiTest {
  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired ObjectMapper json;

  /** 一份合法的商品资料，名称带随机后缀以便按关键词精确搜索。 */
  private Map<String, Object> product(String name) {
    Map<String, Object> product = new HashMap<>();
    product.put("name", name);
    product.put("category", "测试分类");
    product.put("price", new BigDecimal("19.90"));
    product.put("stock", 7);
    product.put("imageUrl", "/images/notebook.svg");
    product.put("tagline", "测试用商品");
    product.put("description", "这是一件用于自动测试的商品。");
    product.put("active", true);
    return product;
  }

  /** 以管理员身份携带 CSRF 令牌和 JSON 请求体发出写请求。 */
  private MockHttpServletRequestBuilder adminWrite(
      MockHttpServletRequestBuilder request, Map<String, Object> body) throws Exception {
    return request
        .with(csrf())
        .with(authentication(admin()))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsBytes(body));
  }

  private long create(String name) throws Exception {
    String response =
        mvc.perform(adminWrite(post("/api/admin/products"), product(name)))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return json.readTree(response).get("id").asLong();
  }

  private long activeProducts() {
    return jdbc.sql("SELECT COUNT(*) FROM product WHERE active=TRUE").query(Long.class).single();
  }

  @Test
  void onlyAdministratorsWithCsrfMayManageProducts() throws Exception {
    // 已登录管理员但缺少 CSRF 令牌。
    mvc.perform(
            post("/api/admin/products")
                .with(authentication(admin()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(product("测试商品"))))
        .andExpect(status().isForbidden());
    // 普通顾客即使带有令牌也不能访问管理接口。
    long userId = ShopTestSupport.newUser(jdbc);
    mvc.perform(
            post("/api/admin/products")
                .with(csrf())
                .with(authentication(customer(userId)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(product("测试商品"))))
        .andExpect(status().isForbidden());
    mvc.perform(get("/api/admin/products")).andExpect(status().isUnauthorized());
  }

  @Test
  void aProductCanBeCreatedEditedAndFoundBySearch() throws Exception {
    long before = activeProducts();
    String marker = UUID.randomUUID().toString().substring(0, 8);
    long id = create("测试商品" + marker);
    assertThat(activeProducts()).isEqualTo(before + 1);
    // 新商品立即出现在前台。
    mvc.perform(get("/api/products/" + id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.price").value(19.90))
        .andExpect(jsonPath("$.stock").value(7));
    // 后台列表的字段名是固定的驼峰写法，不随所用数据库变化。
    mvc.perform(get("/api/admin/products").with(authentication(admin())).param("keyword", marker))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.page").value(1))
        .andExpect(jsonPath("$.items[0].id").value(id))
        .andExpect(jsonPath("$.items[0].imageUrl").value("/images/notebook.svg"))
        .andExpect(jsonPath("$.items[0].active").value(true));
    // 修改价格与库存后前台同步变化。
    Map<String, Object> edited = product("测试商品" + marker);
    edited.put("price", new BigDecimal("25.00"));
    edited.put("stock", 3);
    mvc.perform(adminWrite(put("/api/admin/products/" + id), edited))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.saved").value(true));
    mvc.perform(get("/api/products/" + id))
        .andExpect(jsonPath("$.price").value(25.00))
        .andExpect(jsonPath("$.stock").value(3));
  }

  @Test
  void invalidInputIsRejected() throws Exception {
    Map<String, Object> free = product("测试商品");
    free.put("price", BigDecimal.ZERO);
    mvc.perform(adminWrite(post("/api/admin/products"), free)).andExpect(status().isBadRequest());
    // 外部图片地址不再被接受，只能使用本站图片或上传生成的路径。
    Map<String, Object> external = product("测试商品");
    external.put("imageUrl", "https://example.com/cover.jpg");
    mvc.perform(adminWrite(post("/api/admin/products"), external))
        .andExpect(status().isBadRequest());
    Map<String, Object> unnamed = product("测试商品");
    unnamed.put("name", "");
    mvc.perform(adminWrite(post("/api/admin/products"), unnamed))
        .andExpect(status().isBadRequest());
    mvc.perform(adminWrite(put("/api/admin/products/999999"), product("测试商品")))
        .andExpect(status().isNotFound());
  }

  @Test
  void takingAProductDownHidesItWithoutErasingItAndItCanBeRestored() throws Exception {
    String marker = UUID.randomUUID().toString().substring(0, 8);
    long id = create("测试商品" + marker);
    long userId = ShopTestSupport.newUser(jdbc);
    mvc.perform(delete("/api/admin/products/" + id).with(csrf()).with(authentication(admin())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.removed").value(true));
    // 前台看不到，也不能再加入购物袋。
    mvc.perform(get("/api/products/" + id)).andExpect(status().isNotFound());
    mvc.perform(
            post("/api/cart")
                .with(csrf())
                .with(authentication(customer(userId)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("productId", id, "quantity", 1))))
        .andExpect(status().isConflict());
    // 后台仍能查到这条记录，只是标记为已下架。
    mvc.perform(get("/api/admin/products").with(authentication(admin())).param("keyword", marker))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.items[0].id").value(id))
        .andExpect(jsonPath("$.items[0].active").value(false));
    assertThat(
            jdbc.sql("SELECT active FROM product WHERE id=:id")
                .param("id", id)
                .query(Boolean.class)
                .single())
        .isFalse();
    // 重新上架后恢复展示。
    mvc.perform(
            post("/api/admin/products/" + id + "/restore")
                .with(csrf())
                .with(authentication(admin())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.restored").value(true));
    mvc.perform(get("/api/products/" + id)).andExpect(status().isOk());
  }
}
