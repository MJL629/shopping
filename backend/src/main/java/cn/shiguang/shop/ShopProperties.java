// AI 辅助实现（ZCode）。本项目的自有配置，对应 application.yml 中的 shop.* 一节。
package cn.shiguang.shop;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 应用自有配置。每个环境通过环境变量覆盖取值，例如 DEMO_ADMIN_PASSWORD、MAIL_MODE、SHOP_UPLOAD_DIR； 变量名与默认值统一写在
 * application.yml 里。
 *
 * @param demo 演示账号与预置数据
 * @param mail 发货邮件
 * @param uploadDir 后台上传图片的保存目录
 */
@ConfigurationProperties(prefix = "shop")
public record ShopProperties(Demo demo, Mail mail, String uploadDir) {

  /** 演示账号：对应的环境变量为空时，不创建该账号。 */
  public record Demo(String adminPassword, String customerPassword, boolean seedOrders) {}

  /**
   * 发货邮件设置。
   *
   * @param mode {@code LOCAL_CAPTURE}（本机测试邮箱）或 {@code SMTP}（真实邮件服务）
   * @param pollInterval 发件箱轮询间隔，单位毫秒
   * @param initialDelay 启动后首次轮询的延迟，单位毫秒
   */
  public record Mail(String from, String mode, long pollInterval, long initialDelay) {}
}
