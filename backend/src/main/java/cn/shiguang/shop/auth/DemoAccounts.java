// AI 辅助实现（Codex、ZCode）。启动时创建演示账号；密码只来自环境变量，不写进源码。
package cn.shiguang.shop.auth;

import cn.shiguang.shop.ShopProperties;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 启动时按配置创建管理员 admin 与体验顾客 demo。
 *
 * <p>密码来自环境变量；为空时跳过，已存在时保留原密码。
 *
 * <p>必须在 {@link cn.shiguang.shop.DemoDataSeeder} 之前执行，因为预置订单属于 demo 账号。
 */
@Component
@Order(-20)
public class DemoAccounts implements ApplicationRunner {
  /** 演示密码的最短长度，避免部署时误用弱口令。 */
  private static final int MIN_PASSWORD_LENGTH = 12;

  private final JdbcClient jdbc;
  private final PasswordEncoder passwords;
  private final ShopProperties.Demo demo;

  public DemoAccounts(JdbcClient jdbc, PasswordEncoder passwords, ShopProperties properties) {
    this.jdbc = jdbc;
    this.passwords = passwords;
    this.demo = properties.demo();
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!demo.adminPassword().isBlank()) {
      create("admin", "拾光店长", "admin@example.test", "ADMIN", demo.adminPassword());
    }
    if (!demo.customerPassword().isBlank()) {
      create("demo", "体验顾客", "demo@example.test", "CUSTOMER", demo.customerPassword());
    }
  }

  private void create(String username, String name, String email, String role, String password) {
    if (password.length() < MIN_PASSWORD_LENGTH) {
      throw new IllegalStateException("演示账号的密码至少需要 " + MIN_PASSWORD_LENGTH + " 个字符");
    }
    // 账号已存在时不重复创建，也不会重置密码。
    if (jdbc.sql("SELECT COUNT(*) FROM app_user WHERE username=:user")
            .param("user", username)
            .query(Long.class)
            .single()
        > 0) return;
    jdbc.sql(
            """
            INSERT INTO app_user (username, display_name, email, password_hash, role)
            VALUES (:user, :name, :email, :hash, :role)
            """)
        .param("user", username)
        .param("name", name)
        .param("email", email)
        // 数据库里只保存 BCrypt 哈希，不保存密码原文。
        .param("hash", passwords.encode(password))
        .param("role", role)
        .update();
  }
}
