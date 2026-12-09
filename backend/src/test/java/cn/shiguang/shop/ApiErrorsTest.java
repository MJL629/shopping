// AI 辅助测试（ZCode）。验证接口出错时返回的是可以直接展示的中文说明（problem+json 的 detail）。
package cn.shiguang.shop;

import static cn.shiguang.shop.ShopTestSupport.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:errors;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000"
    })
@AutoConfigureMockMvc
class ApiErrorsTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  /** 发送请求并断言状态码，返回解析后的响应体。 */
  private JsonNode send(MockHttpServletRequestBuilder request, int status) throws Exception {
    byte[] body =
        mvc.perform(request)
            .andExpect(status().is(status))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    return json.readTree(body);
  }

  /** 一份有效的收件资料，可以按需覆盖其中的字段。 */
  private Map<String, Object> address() {
    return new HashMap<>(
        Map.of(
            "recipientName", "测试顾客",
            "recipientEmail", "test@example.test",
            "recipientPhone", "13800000000",
            "shippingAddress", "校园测试地址第一教学楼"));
  }

  private MockHttpServletRequestBuilder checkout(Map<String, Object> address) throws Exception {
    return post("/api/orders")
        .with(csrf())
        .with(authentication(customer(1)))
        .contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsBytes(address));
  }

  @Test
  void anInvalidFieldIsNamedWithAChineseExplanation() throws Exception {
    Map<String, Object> address = address();
    address.put("recipientEmail", "not-an-email");
    JsonNode body =
        send(checkout(address).header("Idempotency-Key", UUID.randomUUID().toString()), 400);
    assertThat(body.get("detail").asText()).isEqualTo("收件邮箱格式不正确");
    JsonNode error = body.get("errors").get(0);
    assertThat(error.get("field").asText()).isEqualTo("recipientEmail");
    assertThat(error.get("message").asText()).isEqualTo("收件邮箱格式不正确");
  }

  @Test
  void everyInvalidFieldIsListedAtOnce() throws Exception {
    // 用户名过短、邮箱格式错误、密码过短：三个问题在同一次响应里全部指出。
    Map<String, Object> register =
        Map.of("username", "ab", "displayName", "测试", "email", "not-an-email", "password", "123");
    JsonNode body =
        send(
            post("/api/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(register)),
            400);
    List<String> fields = new ArrayList<>();
    body.get("errors").forEach(error -> fields.add(error.get("field").asText()));
    assertThat(fields).containsExactlyInAnyOrder("username", "email", "password");
    assertThat(body.get("detail").asText())
        .contains("用户名须为3到32位字母、数字或下划线", "邮箱格式不正确", "密码长度须为8到72位");
  }

  @Test
  void queryParametersOutsideTheirRangeAreNamed() throws Exception {
    assertThat(send(get("/api/products").param("page", "0"), 400).get("detail").asText())
        .isEqualTo("请求参数不合法：page");
    assertThat(
            send(get("/api/products").param("sort", "bad").param("page", "0"), 400)
                .get("detail")
                .asText())
        .startsWith("请求参数不合法：")
        .contains("page", "sort");
    // 类型无法转换时指出是哪一个参数。
    assertThat(send(get("/api/products").param("page", "abc"), 400).get("detail").asText())
        .isEqualTo("请求参数 page 的格式不正确");
  }

  @Test
  void aMissingOrMalformedIdempotencyKeyIsReported() throws Exception {
    assertThat(send(checkout(address()), 400).get("detail").asText())
        .isEqualTo("缺少请求头 Idempotency-Key，请刷新页面后重试");
    assertThat(
            send(checkout(address()).header("Idempotency-Key", "too-short"), 400)
                .get("detail")
                .asText())
        .isEqualTo("请求参数不合法：Idempotency-Key");
  }

  @Test
  void aBodyThatCannotBeParsedIsRejected() throws Exception {
    // 第一个是没写完的 JSON，第二个把数量写成了文字。
    for (String content :
        List.of("{\"productId\": 1, \"quantity\": ", "{\"productId\": 1, \"quantity\": \"two\"}")) {
      JsonNode body =
          send(
              post("/api/cart")
                  .with(csrf())
                  .with(authentication(customer(1)))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(content),
              400);
      assertThat(body.get("detail").asText()).isEqualTo("提交的内容格式不正确，请检查后重试");
    }
  }
}
