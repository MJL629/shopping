// AI 辅助实现（Codex、ZCode）。下单事务、库存扣减与订单状态流转；提交前请理解并能讲解。
package cn.shiguang.shop.order;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import cn.shiguang.shop.LikePattern;
import cn.shiguang.shop.cart.CartService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 订单业务：下单、演示付款、取消、发货、确认收货与超时释放。
 *
 * <p>所有“写”方法都带事务：方法内任何一步抛出异常，此前的库存变动和写入都会回滚。
 */
@Service
public class OrderService {
  /** 待付款订单保留库存的时长；超时后由 {@link OrderMaintenance} 取消并释放库存。 */
  static final Duration PAYMENT_WINDOW = Duration.ofMinutes(30);

  private static final Logger log = LoggerFactory.getLogger(OrderService.class);

  private static final String COLUMNS =
      """
      id, order_number, user_id, status AS status_name, total_amount, recipient_name,
      recipient_email, recipient_phone, shipping_address, tracking_number, created_at,
      paid_at, shipped_at, sample
      """;

  private final JdbcClient jdbc;
  private final CartService cart;

  public OrderService(JdbcClient jdbc, CartService cart) {
    this.jdbc = jdbc;
    this.cart = cart;
  }

  /** 收件资料。由控制器校验格式，订单保存填写时的内容。 */
  public record Address(
      String recipientName, String recipientEmail, String recipientPhone, String shippingAddress) {}

  /** 与 shop_order 表对应的读取模型；statusName 是数据库中保存的状态名。 */
  record OrderRow(
      long id,
      String orderNumber,
      long userId,
      String statusName,
      BigDecimal totalAmount,
      String recipientName,
      String recipientEmail,
      String recipientPhone,
      String shippingAddress,
      String trackingNumber,
      LocalDateTime createdAt,
      LocalDateTime paidAt,
      LocalDateTime shippedAt,
      boolean sample) {
    OrderStatus status() {
      return OrderStatus.of(statusName);
    }
  }

  /** 与 order_item 表对应的读取模型，比对外展示的多一个所属订单 id。 */
  record ItemRow(
      long orderId,
      long productId,
      String productName,
      String imageUrl,
      BigDecimal unitPrice,
      int quantity) {
    OrderView.Item item() {
      return new OrderView.Item(productId, productName, imageUrl, unitPrice, quantity);
    }
  }

  /** 与 payment_record 表对应的读取模型；每个订单最多有一条付款记录。 */
  record PaymentRow(long orderId, String referenceNumber, BigDecimal amount, String method) {
    OrderView.Payment payment() {
      return new OrderView.Payment(referenceNumber, amount, method);
    }
  }

  /**
   * 下单。金额完全由服务端按数据库中的商品单价计算，客户端提交的金额不会被使用。
   *
   * @param requestKey 幂等键：同一顾客用同一个键重复提交，只会生成一笔订单
   */
  @Transactional
  public OrderView checkout(long userId, String requestKey, Address address) {
    // 1) 锁住顾客记录：同一顾客并发的下单、修改购物袋在这里排队，避免同时清空购物袋。
    cart.lockUser(userId);
    // 2) 幂等检查：这个键已经下过单，就直接返回原订单，不再扣库存。
    var previous =
        jdbc.sql("SELECT id FROM shop_order WHERE user_id = :user AND request_key = :key")
            .param("user", userId)
            .param("key", requestKey)
            .query(Long.class)
            .optional();
    if (previous.isPresent()) return get(userId, previous.get(), false);
    // 3) 逐件扣减库存。条件更新保证库存不会被扣成负数；任一商品不足就抛出异常，
    //    整个事务回滚，前面已经扣掉的库存也会一起恢复。
    var lines = cart.get(userId).items();
    if (lines.isEmpty()) throw fail(CONFLICT, "购物车为空，请先挑选商品");
    BigDecimal total = BigDecimal.ZERO;
    for (var line : lines) {
      int changed =
          jdbc.sql(
                  """
                  UPDATE product
                  SET stock = stock - :quantity
                  WHERE id = :id AND active = TRUE AND stock >= :quantity
                  """)
              .param("quantity", line.quantity())
              .param("id", line.productId())
              .update();
      if (changed != 1) {
        throw fail(CONFLICT, "商品库存发生变化，请返回购物车调整：" + line.name());
      }
      total = total.add(line.price().multiply(BigDecimal.valueOf(line.quantity())));
    }
    // 4) 写入订单和商品快照（名称、图片、下单时的单价），之后修改商品不影响历史订单。
    String number = newOrderNumber();
    jdbc.sql(
            """
            INSERT INTO shop_order (order_number, user_id, request_key, total_amount,
                                    recipient_name, recipient_email, recipient_phone, shipping_address)
            VALUES (:number, :user, :key, :total, :name, :email, :phone, :address)
            """)
        .param("number", number)
        .param("user", userId)
        .param("key", requestKey)
        .param("total", total)
        .param("name", address.recipientName())
        .param("email", address.recipientEmail())
        .param("phone", address.recipientPhone())
        .param("address", address.shippingAddress())
        .update();
    long id =
        jdbc.sql("SELECT id FROM shop_order WHERE order_number = :number")
            .param("number", number)
            .query(Long.class)
            .single();
    for (var line : lines) {
      jdbc.sql(
              """
              INSERT INTO order_item (order_id, product_id, product_name, image_url, unit_price, quantity)
              VALUES (:order, :product, :name, :image, :price, :quantity)
              """)
          .param("order", id)
          .param("product", line.productId())
          .param("name", line.name())
          .param("image", line.imageUrl())
          .param("price", line.price())
          .param("quantity", line.quantity())
          .update();
    }
    // 5) 清空购物袋，与本事务一起提交。
    jdbc.sql("DELETE FROM cart_item WHERE user_id = :user").param("user", userId).update();
    OrderView created = get(userId, id, false);
    log.info("新订单 {} 已创建：用户 {}，{} 种商品，应付 {} 元", number, userId, lines.size(), total);
    return created;
  }

  public OrderPage list(long userId, boolean admin, String status, int page, int size) {
    return list(userId, admin, status, page, size, "");
  }

  /**
   * 订单分页查询。顾客只能看到自己的订单；管理员还可以按订单号关键字检索。
   *
   * @param status 为空字符串表示不过滤状态
   */
  public OrderPage list(
      long userId, boolean admin, String status, int page, int size, String keyword) {
    String filter =
        """
        FROM shop_order
        WHERE (:admin = TRUE OR user_id = :user)
          AND (:status = '' OR status = :status)
          AND order_number LIKE :pattern ESCAPE '!'
        """;
    long total =
        jdbc.sql("SELECT COUNT(*) " + filter)
            .param("admin", admin)
            .param("user", userId)
            .param("status", status)
            .param("pattern", LikePattern.contains(keyword))
            .query(Long.class)
            .single();
    List<OrderRow> rows =
        jdbc.sql(
                "SELECT "
                    + COLUMNS
                    + filter
                    + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset")
            .param("admin", admin)
            .param("user", userId)
            .param("status", status)
            .param("pattern", LikePattern.contains(keyword))
            .param("limit", size)
            .param("offset", (long) (page - 1) * size)
            .query(OrderRow.class)
            .list();
    return new OrderPage(views(rows), total, page, size);
  }

  /** 查询单个订单。顾客只能查到自己的订单，查不到时按“不存在”处理，不泄露订单是否存在。 */
  public OrderView get(long userId, long id, boolean admin) {
    OrderRow row = row(userId, id, admin, false);
    return view(row, itemsOf(List.of(id)), paymentsOf(List.of(id)));
  }

  @Transactional
  public OrderView pay(long userId, long id) {
    OrderRow order = row(userId, id, false, true);
    // 已经付过款（或之后的状态）时重复请求：直接返回当前订单，不会重复记账。
    if (order.status().isPaid()) return view(order);
    require(order, OrderStatus.PENDING_PAYMENT);
    // payment_record.order_id 上有唯一约束，即使出现并发重复请求也只会留下一条付款记录。
    jdbc.sql(
            """
            INSERT INTO payment_record (order_id, reference_number, amount, method)
            VALUES (:id, :reference, :amount, 'DEMO')
            """)
        .param("id", id)
        .param("reference", "DEMO-" + UUID.randomUUID())
        .param("amount", order.totalAmount())
        .update();
    jdbc.sql("UPDATE shop_order SET status = 'PAID', paid_at = CURRENT_TIMESTAMP WHERE id = :id")
        .param("id", id)
        .update();
    log.info("订单 {} 已完成演示付款：{} 元", order.orderNumber(), order.totalAmount());
    return get(userId, id, false);
  }

  /** 取消未付款订单并恢复库存。重复取消是幂等的：库存只会恢复一次。 */
  @Transactional
  public OrderView cancel(long userId, long id) {
    OrderRow order = row(userId, id, false, true);
    if (order.status() == OrderStatus.CANCELLED) return view(order);
    require(order, OrderStatus.PENDING_PAYMENT);
    for (var item : view(order).items()) {
      jdbc.sql("UPDATE product SET stock = stock + :quantity WHERE id = :id")
          .param("quantity", item.quantity())
          .param("id", item.productId())
          .update();
    }
    jdbc.sql("UPDATE shop_order SET status = 'CANCELLED' WHERE id = :id").param("id", id).update();
    log.info("订单 {} 已取消，占用的库存已恢复", order.orderNumber());
    return get(userId, id, false);
  }

  /** 顾客确认收货。 */
  @Transactional
  public OrderView complete(long userId, long id) {
    OrderRow order = row(userId, id, false, true);
    if (order.status() == OrderStatus.COMPLETED) return view(order);
    require(order, OrderStatus.SHIPPED);
    jdbc.sql(
            "UPDATE shop_order SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP"
                + " WHERE id = :id")
        .param("id", id)
        .update();
    log.info("订单 {} 已确认收货", order.orderNumber());
    return get(userId, id, false);
  }

  /** 管理员发货：更新状态与物流单号，并把发货确认邮件写入发件箱（与发货在同一事务中提交）。 */
  @Transactional
  public OrderView ship(long id, String tracking) {
    OrderRow order = row(0, id, true, true);
    require(order, OrderStatus.PAID);
    jdbc.sql(
            """
            UPDATE shop_order
            SET status = 'SHIPPED', shipped_at = CURRENT_TIMESTAMP, tracking_number = :tracking
            WHERE id = :id
            """)
        .param("tracking", tracking)
        .param("id", id)
        .update();
    // Transactional Outbox：邮件任务和发货状态一起落库。真正的 SMTP 发送由 MailDispatcher
    // 在事务之外完成，失败可以重试，应用重启也不会丢任务。
    jdbc.sql(
            """
            INSERT INTO mail_outbox (order_id, recipient, subject, body)
            VALUES (:order, :recipient, :subject, :body)
            """)
        .param("order", id)
        .param("recipient", order.recipientEmail())
        .param("subject", "拾光小铺发货确认 · " + order.orderNumber())
        .param("body", shipmentMessage(order, tracking))
        .update();
    log.info("订单 {} 已发货，物流单号 {}，发货邮件已写入发件箱", order.orderNumber(), tracking);
    return get(0, id, true);
  }

  /** 取消超过付款时限的待付款订单；已付款的订单不受影响。 */
  @Transactional
  public void expire(long id) {
    OrderRow order = row(0, id, true, true);
    if (order.status() == OrderStatus.PENDING_PAYMENT
        && order.createdAt().isBefore(LocalDateTime.now().minus(PAYMENT_WINDOW))) {
      cancel(order.userId(), id);
      log.info("订单 {} 超过 {} 分钟未付款，已自动取消", order.orderNumber(), PAYMENT_WINDOW.toMinutes());
    }
  }

  /** 订单号：时间戳加随机后缀，便于人工辨认，又不暴露连续的订单数量。 */
  private String newOrderNumber() {
    return "SG"
        + System.currentTimeMillis()
        + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
  }

  private String shipmentMessage(OrderRow order, String tracking) {
    return "你好，"
        + order.recipientName()
        + "：\n\n你的拾光小铺订单 "
        + order.orderNumber()
        + " 已发货。\n物流单号："
        + tracking
        + "\n订单金额：¥"
        + order.totalAmount()
        + "\n\n这是课程演示订单，不产生实际物流或扣款。\n感谢你的体验。";
  }

  /** 断言订单正处于 expected 状态，否则说明请求重叠或已被别人处理。 */
  private void require(OrderRow order, OrderStatus expected) {
    if (order.status() != expected) {
      throw fail(CONFLICT, "订单状态已变化，请刷新后重试");
    }
  }

  /** 按主键读取订单；lock 为 true 时加行锁（FOR UPDATE），让付款、取消、发货等操作串行执行。 */
  private OrderRow row(long userId, long id, boolean admin, boolean lock) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM shop_order WHERE id = :id AND (:admin = TRUE OR user_id = :user)"
                + (lock ? " FOR UPDATE" : ""))
        .param("id", id)
        .param("admin", admin)
        .param("user", userId)
        .query(OrderRow.class)
        .optional()
        .orElseThrow(() -> fail(NOT_FOUND, "订单不存在"));
  }

  private OrderView view(OrderRow row) {
    return view(row, itemsOf(List.of(row.id())), paymentsOf(List.of(row.id())));
  }

  /** 组装视图；items 与 payments 是已经批量读取好的商品快照和付款记录，按订单编号取用。 */
  private OrderView view(
      OrderRow row, Map<Long, List<OrderView.Item>> items, Map<Long, OrderView.Payment> payments) {
    return new OrderView(
        row.id(),
        row.orderNumber(),
        row.status(),
        row.totalAmount(),
        row.recipientName(),
        row.recipientEmail(),
        row.recipientPhone(),
        row.shippingAddress(),
        row.trackingNumber(),
        row.createdAt(),
        row.paidAt(),
        row.shippedAt(),
        row.sample(),
        payments.get(row.id()),
        items.getOrDefault(row.id(), List.of()));
  }

  /** 把一页订单转换成视图：商品快照和付款记录各用一次查询批量读取。 */
  private List<OrderView> views(List<OrderRow> rows) {
    if (rows.isEmpty()) return List.of();
    List<Long> ids = rows.stream().map(OrderRow::id).toList();
    Map<Long, List<OrderView.Item>> items = itemsOf(ids);
    Map<Long, OrderView.Payment> payments = paymentsOf(ids);
    return rows.stream().map(row -> view(row, items, payments)).toList();
  }

  /** 一次查询取回若干订单的全部商品快照，避免列表页对每个订单再查一次（N+1 查询）。 */
  private Map<Long, List<OrderView.Item>> itemsOf(List<Long> orderIds) {
    Map<Long, List<OrderView.Item>> items = new HashMap<>();
    for (ItemRow row :
        jdbc.sql(
                """
                SELECT order_id, product_id, product_name, image_url, unit_price, quantity
                FROM order_item
                WHERE order_id IN (:orders)
                ORDER BY id
                """)
            .param("orders", orderIds)
            .query(ItemRow.class)
            .list()) {
      items.computeIfAbsent(row.orderId(), ignored -> new ArrayList<>()).add(row.item());
    }
    return items;
  }

  /** 一次查询取回若干订单的付款记录；没有付款记录的订单不会出现在结果中。 */
  private Map<Long, OrderView.Payment> paymentsOf(List<Long> orderIds) {
    Map<Long, OrderView.Payment> payments = new HashMap<>();
    for (PaymentRow row :
        jdbc.sql(
                """
                SELECT order_id, reference_number, amount, method
                FROM payment_record
                WHERE order_id IN (:orders)
                """)
            .param("orders", orderIds)
            .query(PaymentRow.class)
            .list()) {
      payments.put(row.orderId(), row.payment());
    }
    return payments;
  }

  private ResponseStatusException fail(HttpStatus status, String message) {
    return new ResponseStatusException(status, message);
  }
}
