// AI 辅助实现（Codex、ZCode）。经营概览接口返回的统计数据。
package cn.shiguang.shop.admin;

import cn.shiguang.shop.order.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 经营概览。
 *
 * @param summary 订单数量与销售额汇总
 * @param trend 销售趋势：按付款日期统计每一天的销售额与订单数
 * @param topProducts 畅销商品：按销售额排序
 * @param statusDistribution 各订单状态的数量
 * @param range 本次统计采用的日期范围，以及是否包含预置演示订单
 */
public record DashboardView(
    Summary summary,
    long activeProducts,
    long customers,
    List<TrendPoint> trend,
    List<TopProduct> topProducts,
    List<StatusCount> statusDistribution,
    Range range) {
  /**
   * 汇总数据。
   *
   * @param totalOrders 订单总数（按创建时间统计，含待付款与已取消）
   * @param revenue 已付款销售额：只统计待发货、已发货、已完成的订单（按付款时间统计）
   */
  public record Summary(
      long totalOrders, long pendingPayment, long pendingShipment, BigDecimal revenue) {}

  /** 某一天的销售额。 */
  public record TrendPoint(LocalDate day, BigDecimal revenue, long orders) {}

  /** 畅销商品中的一行。 */
  public record TopProduct(long productId, String productName, long units, BigDecimal revenue) {}

  /** 某个订单状态对应的订单数。 */
  public record StatusCount(OrderStatus status, long count) {}

  /** 报表使用的日期范围（含首尾两天）。 */
  public record Range(String from, String to, boolean includeSamples) {}
}
