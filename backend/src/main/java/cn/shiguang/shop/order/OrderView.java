// AI 辅助实现（Codex、ZCode）。返回给前端的订单数据。
package cn.shiguang.shop.order;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单视图。
 *
 * @param status 订单状态，序列化为状态名（如 PAID），前端据此显示中文说明
 * @param sample 是否为预置的演示订单
 * @param payment 付款记录；未付款时为 null
 * @param items 商品快照：保存下单时的名称、图片与单价，之后修改商品不影响历史订单
 */
public record OrderView(
    long id,
    String orderNumber,
    OrderStatus status,
    BigDecimal totalAmount,
    String recipientName,
    String recipientEmail,
    String recipientPhone,
    String shippingAddress,
    String trackingNumber,
    LocalDateTime createdAt,
    LocalDateTime paidAt,
    LocalDateTime shippedAt,
    boolean sample,
    Payment payment,
    List<Item> items) {
  /** 商品快照中的一行。 */
  public record Item(
      long productId, String productName, String imageUrl, BigDecimal unitPrice, int quantity) {}

  /**
   * 付款记录。
   *
   * @param referenceNumber 付款流水号，供顾客与店长核对
   * @param method 付款方式：DEMO（顾客在本店完成的演示付款）或 FIXTURE（预置演示数据）
   */
  public record Payment(String referenceNumber, BigDecimal amount, String method) {}
}
