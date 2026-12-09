// AI 辅助测试辅助（ZCode）。集中放置各测试共用的数据准备与登录身份构造。
package cn.shiguang.shop;

import cn.shiguang.shop.auth.ShopPrincipal;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** 测试数据准备与登录身份构造，本身不包含测试用例。 */
public final class ShopTestSupport {
  private ShopTestSupport() {}

  /** 直接在数据库中创建一位顾客（密码不参与接口测试），返回用户 id。 */
  public static long newUser(JdbcClient jdbc) {
    String name = "t_" + UUID.randomUUID().toString().substring(0, 12);
    jdbc.sql(
            "INSERT INTO app_user (username, display_name, email, password_hash)"
                + " VALUES (:name, '测试顾客', :email, 'test-only')")
        .param("name", name)
        .param("email", name + "@example.test")
        .update();
    return jdbc.sql("SELECT id FROM app_user WHERE username = :name")
        .param("name", name)
        .query(Long.class)
        .single();
  }

  /** 构造“已登录”的安全上下文，配合 MockMvc 的 authentication() 使用。 登录流程本身由 ShoppingFlowTest 覆盖，这里只负责拿到指定身份。 */
  public static Authentication login(long id, String username, String role) {
    return UsernamePasswordAuthenticationToken.authenticated(
        new ShopPrincipal(id, username, role),
        null,
        List.of(new SimpleGrantedAuthority("ROLE_" + role)));
  }

  public static Authentication customer(long id) {
    return login(id, "customer" + id, "CUSTOMER");
  }

  public static Authentication admin() {
    return login(0, "admin", "ADMIN");
  }
}
