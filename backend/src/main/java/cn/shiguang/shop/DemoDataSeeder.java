// AI 辅助实现（Codex、ZCode）。可选的预置演示订单；全部带 sample 标记，不冒充真实经营历史。
package cn.shiguang.shop;

import cn.shiguang.shop.order.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 启动时写入 32 笔预置演示订单，让经营概览在没有任何真实订单时也有数据可看。
 *
 * <p>只有配置 shop.demo.seed-orders=true 时才执行。演示订单在数据库和页面上都带有“预置演示”标记， 统计报表可以选择排除它们。
 */
@Component
@Order(10)
public class DemoDataSeeder implements ApplicationRunner {
  /** 预置订单的数量。 */
  static final int SAMPLE_ORDERS = 32;

  /** 五种状态轮流出现，让订单流转图看起来完整。 */
  private static final OrderStatus[] STATUSES = {
    OrderStatus.COMPLETED,
    OrderStatus.COMPLETED,
    OrderStatus.SHIPPED,
    OrderStatus.PAID,
    OrderStatus.CANCELLED
  };

  private final JdbcClient jdbc;
  private final boolean seedOrders;

  /** 生成预置订单时可以使用的商品。 */
  record Item(long id, String name, String imageUrl, BigDecimal price, int stock) {}

  public DemoDataSeeder(JdbcClient jdbc, ShopProperties properties) {
    this.jdbc = jdbc;
    this.seedOrders = properties.demo().seedOrders();
  }

  // 排在 DemoAccounts 之后执行：预置订单属于体验顾客 demo。
  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (!seedOrders) return;
    Optional<Long> user =
        jdbc.sql("SELECT id FROM app_user WHERE username = 'demo'").query(Long.class).optional();
    if (user.isEmpty()) return;
    List<Item> products =
        jdbc.sql(
                """
                SELECT id, name, image_url, price, stock
                FROM product
                WHERE active = TRUE AND stock >= 10
                ORDER BY id
                LIMIT 40
                """)
            .query(Item.class)
            .list();
    if (products.size() < 5) return;
    // 每笔订单使用固定的幂等键：已经写入过的会跳过，重复启动不会重复生成。
    for (int i = 0; i < SAMPLE_ORDERS; i++) {
      String key = "showcase-v1-" + i;
      long existing =
          jdbc.sql("SELECT COUNT(*) FROM shop_order WHERE user_id = :user AND request_key = :key")
              .param("user", user.get())
              .param("key", key)
              .query(Long.class)
              .single();
      if (existing > 0) continue;
      // 每隔 7 件取一件商品，数量在 1 到 3 之间，日期分布在最近 14 天内。
      Item product = products.get((i * 7) % products.size());
      int quantity = 1 + i % 3;
      OrderStatus status = STATUSES[i % STATUSES.length];
      LocalDateTime created =
          LocalDateTime.now()
              .minusDays(i % 14)
              .withHour(9 + (i % 9))
              .withMinute(12 + i % 30)
              .withSecond(0)
              .withNano(0);
      // 今天的下单时间还没到，就改成 20 分钟前。
      if (created.isAfter(LocalDateTime.now())) created = LocalDateTime.now().minusMinutes(20);
      boolean paid = status.isPaid();
      boolean delivered = status == OrderStatus.SHIPPED || status == OrderStatus.COMPLETED;
      BigDecimal amount = product.price().multiply(BigDecimal.valueOf(quantity));
      // 已付款的演示订单同样扣减库存，让演示数据与库存保持一致；库存不足就跳过这笔。
      if (paid
          && jdbc.sql(
                      "UPDATE product SET stock = stock - :quantity WHERE id = :id AND stock >= :quantity")
                  .param("quantity", quantity)
                  .param("id", product.id())
                  .update()
              != 1) continue;
      String number =
          "SAMPLE-"
              + created.toLocalDate().toString().replace("-", "")
              + "-"
              + String.format("%03d", i + 1);
      jdbc.sql(
              """
              INSERT INTO shop_order (order_number, user_id, request_key, status, total_amount,
                                      recipient_name, recipient_email, recipient_phone,
                                      shipping_address, tracking_number, created_at, paid_at,
                                      shipped_at, completed_at, sample)
              VALUES (:number, :user, :key, :status, :amount, '预置体验顾客', 'demo@example.test',
                      '13800000000', '虚构校园展示地址', :tracking, :created, :paid, :shipped,
                      :completed, TRUE)
              """)
          .param("number", number)
          .param("user", user.get())
          .param("key", key)
          .param("status", status.name())
          .param("amount", amount)
          .param("tracking", delivered ? "SAMPLE-TRACK-" + i : null)
          .param("created", created)
          .param("paid", paid ? created.plusMinutes(2) : null)
          .param("shipped", delivered ? created.plusMinutes(5) : null)
          .param("completed", status == OrderStatus.COMPLETED ? created.plusMinutes(8) : null)
          .update();
      long id =
          jdbc.sql("SELECT id FROM shop_order WHERE order_number = :number")
              .param("number", number)
              .query(Long.class)
              .single();
      jdbc.sql(
              """
              INSERT INTO order_item (order_id, product_id, product_name, image_url, unit_price, quantity)
              VALUES (:order, :product, :name, :image, :price, :quantity)
              """)
          .param("order", id)
          .param("product", product.id())
          .param("name", product.name())
          .param("image", product.imageUrl())
          .param("price", product.price())
          .param("quantity", quantity)
          .update();
      // 付款方式记为 FIXTURE，与真实操作产生的 DEMO 付款区分开。
      if (paid) {
        jdbc.sql(
                """
                INSERT INTO payment_record (order_id, reference_number, amount, method, created_at)
                VALUES (:order, :reference, :amount, 'FIXTURE', :created)
                """)
            .param("order", id)
            .param("reference", "FIXTURE-" + id)
            .param("amount", amount)
            .param("created", created.plusMinutes(2))
            .update();
      }
    }
  }
}
