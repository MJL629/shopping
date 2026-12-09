// AI 辅助实现（Codex、ZCode）。健康检查接口，供部署脚本与容器探活使用。
package cn.shiguang.shop;

import java.util.Map;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 健康检查：GET /api/health。
 *
 * <p>每次请求都实际查询一次数据库，数据库不可用时请求会失败，而不是返回“正常”。 启动过程中预置数据可能还在写入，所以启动完成前状态显示为 STARTING。
 */
@RestController
public class HealthController {
  private final JdbcClient jdbc;

  /** 启动流程（含演示账号与预置数据写入）全部结束后才置为 true。 */
  private volatile boolean ready;

  public HealthController(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @EventListener(ApplicationReadyEvent.class)
  public void markReady() {
    ready = true;
  }

  @GetMapping("/api/health")
  public Map<String, String> health() {
    jdbc.sql("SELECT 1").query(Integer.class).single();
    return Map.of(
        "status", ready ? "UP" : "STARTING", "database", "UP", "application", "shiguang-shop");
  }
}
