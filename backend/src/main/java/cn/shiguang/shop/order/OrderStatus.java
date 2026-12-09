// AI 辅助实现（Codex、ZCode）。
package cn.shiguang.shop.order;

/**
 * 订单状态与允许的流转。
 *
 * <p>数据库中保存的是状态名（例如 PENDING_PAYMENT）。所有状态判断都集中在这里，业务代码不再直接比较字符串。
 *
 * <pre>
 *   下单 ──→ 待付款 ──付款──→ 待发货 ──发货──→ 已发货 ──确认收货──→ 已完成
 *                │
 *                └──取消 / 超时──→ 已取消（释放库存）
 * </pre>
 */
public enum OrderStatus {
  /** 待付款：下单成功但尚未付款，库存已扣减；可以取消并释放库存。 */
  PENDING_PAYMENT("待付款"),
  /** 待发货：已付款，等待管理员发货。 */
  PAID("待发货"),
  /** 已发货：管理员已录入物流单号并发出确认邮件，顾客可以确认收货。 */
  SHIPPED("已发货"),
  /** 已完成：顾客确认收货，流程结束。 */
  COMPLETED("已完成"),
  /** 已取消：未付款订单被顾客或超时任务取消，库存已恢复。 */
  CANCELLED("已取消");

  private final String label;

  OrderStatus(String label) {
    this.label = label;
  }

  /** 中文名称。 */
  public String label() {
    return label;
  }

  /** 是否已经产生付款：待发货、已发货、已完成。销售额只统计这三类订单。 */
  public boolean isPaid() {
    return this == PAID || this == SHIPPED || this == COMPLETED;
  }

  /** 从当前状态能否直接进入 next。不允许跳步，也不允许回退。 */
  public boolean canMoveTo(OrderStatus next) {
    return switch (this) {
      case PENDING_PAYMENT -> next == PAID || next == CANCELLED;
      case PAID -> next == SHIPPED;
      case SHIPPED -> next == COMPLETED;
      case CANCELLED, COMPLETED -> false;
    };
  }

  /** 把数据库里的状态名转换为枚举；遇到未知状态立即报错，而不是悄悄继续。 */
  public static OrderStatus of(String name) {
    try {
      return valueOf(name);
    } catch (IllegalArgumentException | NullPointerException error) {
      throw new IllegalStateException("未知的订单状态：" + name, error);
    }
  }
}
