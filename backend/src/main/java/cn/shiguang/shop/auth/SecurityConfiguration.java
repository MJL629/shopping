// AI 辅助实现（Codex、ZCode）。Spring Security 配置：Session 登录状态、CSRF 防护与接口访问规则。
package cn.shiguang.shop.auth;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

/**
 * 安全配置。
 *
 * <p>访问规则按声明顺序匹配，先命中的生效：后台接口只允许管理员；认证入口与健康检查对所有人开放； 其余 /api/** 需要登录；静态页面与前端路由放行。
 */
@Configuration
public class SecurityConfiguration {
  /**
   * 内容安全策略。
   *
   * <p>脚本、样式、连接和图片只允许来自本站（图片另允许 data: 内嵌图）；不允许被其他页面嵌入（frame-ancestors 'none'）。 样式保留
   * 'unsafe-inline'，因为 Vue 的部分运行时样式会写在元素的 style 属性里。
   */
  private static final String CONTENT_SECURITY_POLICY =
      "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline';"
          + " script-src 'self'; connect-src 'self'; object-src 'none';"
          + " frame-ancestors 'none'";

  /** BCrypt 的强度参数；每增加 1，计算耗时翻倍。12 在登录耗时与抗暴力破解之间取平衡。 */
  private static final int BCRYPT_STRENGTH = 12;

  /** 登录身份保存在服务器端的 Session 中，浏览器只持有会话 Cookie。 */
  @Bean
  SecurityContextRepository contexts() {
    return new HttpSessionSecurityContextRepository();
  }

  @Bean
  PasswordEncoder passwords() {
    return new BCryptPasswordEncoder(BCRYPT_STRENGTH);
  }

  @Bean
  SecurityFilterChain security(HttpSecurity http, SecurityContextRepository contexts)
      throws Exception {
    return http
        // CSRF 令牌保存在 Cookie 中，前端读取后放入请求头 X-XSRF-TOKEN；写请求缺少或不匹配时返回 403。
        .csrf(csrf -> csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse()))
        .securityContext(context -> context.securityContextRepository(contexts))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers("/api/admin/**")
                    .hasRole("ADMIN")
                    .requestMatchers("/api/auth/session", "/api/auth/register", "/api/auth/login")
                    .permitAll()
                    // 商品浏览与健康检查无需登录。
                    .requestMatchers(
                        HttpMethod.GET,
                        "/api/products",
                        "/api/products/*",
                        "/api/categories",
                        "/api/health")
                    .permitAll()
                    .requestMatchers("/api/**")
                    .authenticated()
                    .anyRequest()
                    .permitAll())
        // 未登录返回 401，已登录但权限不足返回 403；两者都以 JSON 格式说明原因，前端可以直接展示。
        .exceptionHandling(
            errors ->
                errors
                    .authenticationEntryPoint(
                        (request, response, error) -> writeJson(response, 401, "请先登录后继续操作"))
                    .accessDeniedHandler(
                        (request, response, error) ->
                            writeJson(response, 403, "操作验证失败，请刷新页面后重试，或检查账号权限")))
        // 退出时删除会话 Cookie；成功后返回 204，没有响应体。
        .logout(
            logout ->
                logout
                    .logoutUrl("/api/auth/logout")
                    .deleteCookies("JSESSIONID")
                    .logoutSuccessHandler(
                        (request, response, authentication) -> response.setStatus(204)))
        .headers(
            headers ->
                headers.contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY)))
        .build();
  }

  /** 输出一个只含 detail 字段的 JSON 对象，与接口出错时的返回格式保持一致。 */
  private static void writeJson(HttpServletResponse response, int status, String detail)
      throws IOException {
    response.setStatus(status);
    response.setContentType("application/json;charset=UTF-8");
    response.getWriter().write("{\"detail\":\"" + detail + "\"}");
  }
}
