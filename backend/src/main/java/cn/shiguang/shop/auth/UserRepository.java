// AI 辅助实现（Codex、ZCode）。账号表（app_user）的数据访问。
package cn.shiguang.shop.auth;

import java.util.Locale;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 账号数据的读取与写入。
 *
 * <p>对外接口一律返回 {@link UserView}；带密码哈希的 {@link Credential} 只用于服务端的登录校验。
 */
@Repository
public class UserRepository {
  private final JdbcClient jdbc;

  public UserRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 登录校验所需的账号信息。passwordHash 只在服务端比对，永远不会返回给浏览器。 */
  record Credential(long id, String username, String role, String passwordHash) {}

  /** 按用户名查找账号；用户名不区分大小写。 */
  Credential credential(String username) {
    return jdbc.sql(
            """
            SELECT id, username, role, password_hash
            FROM app_user
            WHERE username = :username
            """)
        .param("username", normalize(username))
        .query(Credential.class)
        .optional()
        .orElse(null);
  }

  /**
   * 新增一位顾客。
   *
   * <p>用户名或邮箱已被占用时抛出 DuplicateKeyException，由调用方转成 409。
   */
  void insert(String username, String displayName, String email, String passwordHash) {
    jdbc.sql(
            """
            INSERT INTO app_user (username, display_name, email, password_hash)
            VALUES (:username, :display, :email, :hash)
            """)
        .param("username", normalize(username))
        .param("display", displayName)
        .param("email", normalize(email))
        .param("hash", passwordHash)
        .update();
  }

  /** 账号的公开信息。 */
  UserView find(long id) {
    return jdbc.sql(
            """
            SELECT id, username, display_name, email, role
            FROM app_user
            WHERE id = :id
            """)
        .param("id", id)
        .query(UserView.class)
        .single();
  }

  /** 用户名和邮箱统一去掉首尾空白并按小写保存，登录时也按同样的规则查找。 */
  private static String normalize(String value) {
    return value.trim().toLowerCase(Locale.ROOT);
  }
}
