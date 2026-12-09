// AI 辅助实现（Codex、ZCode）。Spring Boot 启动类。
package cn.shiguang.shop;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 应用入口。
 *
 * <p>排除 UserDetailsServiceAutoConfiguration：本项目使用自己的登录逻辑（AuthController），不需要 Spring Security
 * 默认生成的内存用户。
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
// 启用 @Scheduled 定时任务：订单超时取消、邮件发送。
@EnableScheduling
// 扫描并绑定 application.yml 中以 shop 开头的自有配置，见 ShopProperties。
@ConfigurationPropertiesScan
public class ShopApplication {
  public static void main(String[] args) {
    SpringApplication.run(ShopApplication.class, args);
  }
}
