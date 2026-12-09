// AI 辅助实现（Codex、ZCode）。定时取消超时未付款的订单并释放其占用的库存。
package cn.shiguang.shop.order;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 订单维护任务：每分钟检查一次，取消超过付款时限仍待付款的订单。 */
@Component
public class OrderMaintenance {
  /** 每轮最多处理的订单数，避免一次锁定过多行。 */
  private static final int BATCH_SIZE = 100;

  private final JdbcClient jdbc;
  private final OrderService orders;

  public OrderMaintenance(JdbcClient jdbc, OrderService orders) {
    this.jdbc = jdbc;
    this.orders = orders;
  }

  // 启动一分钟后开始，此后每次执行完间隔一分钟再执行。
  @Scheduled(fixedDelay = 60000, initialDelay = 60000)
  public void expire() {
    List<Long> ids =
        jdbc.sql(
                """
                SELECT id FROM shop_order
                WHERE status = 'PENDING_PAYMENT' AND created_at < :cutoff
                ORDER BY id
                LIMIT 100
                """)
            .param("cutoff", LocalDateTime.now().minus(OrderService.PAYMENT_WINDOW))
            .query(Long.class)
            .list();
    // 每个订单在独立事务里加锁、判断状态后再取消；已付款的订单不会被取消。
    for (long id : ids) orders.expire(id);
  }
}
