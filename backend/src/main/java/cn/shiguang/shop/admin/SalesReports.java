// AI 辅助实现（Codex、ZCode）。销售统计：订单数量按创建时间统计，销售额按付款时间统计。
package cn.shiguang.shop.admin;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

import cn.shiguang.shop.order.OrderStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 销售统计报表。统计口径集中在本类，具体数值由 SQL 聚合得出。 */
@Service
public class SalesReports {
  /** 一份报表最多覆盖的天数（含首尾两天）。 */
  private static final long MAX_RANGE_DAYS = 365;

  /** 只指定结束日期、或未指定范围时，默认统计的天数。 */
  private static final int DEFAULT_RANGE_DAYS = 14;

  /** 计入销售额的订单状态，与 {@link OrderStatus#isPaid()} 的定义一致。 */
  private static final String PAID_ORDERS = "o.status IN ('PAID', 'SHIPPED', 'COMPLETED')";

  private final JdbcClient jdbc;

  public SalesReports(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 日期范围（含首尾两天）；两者都为空表示不限制时间。 */
  record Period(LocalDate from, LocalDate to) {}

  /** 一段可拼接的过滤条件及其命名参数。 */
  record Filter(String sql, Map<String, Object> values) {}

  // 聚合查询的原始结果。数值统一读成 BigDecimal，因为不同数据库对 COUNT、SUM 的返回类型不同。

  record CountRow(BigDecimal totalOrders, BigDecimal pendingPayment, BigDecimal pendingShipment) {}

  record TrendRow(LocalDate revenueDay, BigDecimal revenue, BigDecimal orders) {}

  record TopRow(long productId, String productName, BigDecimal units, BigDecimal revenue) {}

  record DistributionRow(String status, BigDecimal orderCount) {}

  public DashboardView stats(LocalDate from, LocalDate to, boolean includeSamples) {
    Period selected = period(from, to);
    // 订单数量按创建时间统计，避免当天创建、稍后才付款的订单在数量里漏掉。
    Filter created = filter("o.created_at", selected, includeSamples);
    // 销售额与畅销商品按付款时间统计，这才是收入实际发生的时刻。
    Filter paid = filter("o.paid_at", selected, includeSamples);
    CountRow counts =
        jdbc.sql(
                """
                SELECT COUNT(*) AS total_orders,
                       COALESCE(SUM(CASE WHEN o.status = 'PENDING_PAYMENT' THEN 1 ELSE 0 END), 0) AS pending_payment,
                       COALESCE(SUM(CASE WHEN o.status = 'PAID' THEN 1 ELSE 0 END), 0) AS pending_shipment
                FROM shop_order o
                WHERE 1 = 1
                """
                    + created.sql())
            .params(created.values())
            .query(CountRow.class)
            .single();
    BigDecimal revenue =
        jdbc.sql(
                "SELECT COALESCE(SUM(o.total_amount), 0) FROM shop_order o WHERE "
                    + PAID_ORDERS
                    + paid.sql())
            .params(paid.values())
            .query(BigDecimal.class)
            .single();
    // 未指定范围时，趋势图固定展示最近 14 天。
    Period trendPeriod =
        selected.from() == null
            ? new Period(LocalDate.now().minusDays(DEFAULT_RANGE_DAYS - 1), LocalDate.now())
            : selected;
    Filter trendFilter = filter("o.paid_at", trendPeriod, includeSamples);
    List<DashboardView.TrendPoint> trend =
        jdbc
            .sql(
                """
                SELECT CAST(o.paid_at AS DATE) AS revenue_day,
                       SUM(o.total_amount) AS revenue,
                       COUNT(*) AS orders
                FROM shop_order o
                """
                    + "WHERE "
                    + PAID_ORDERS
                    + trendFilter.sql()
                    + " GROUP BY CAST(o.paid_at AS DATE) ORDER BY revenue_day")
            .params(trendFilter.values())
            .query(TrendRow.class)
            .list()
            .stream()
            .map(
                row ->
                    new DashboardView.TrendPoint(
                        row.revenueDay(), row.revenue(), row.orders().longValue()))
            .toList();
    List<DashboardView.TopProduct> top =
        jdbc
            .sql(
                """
                SELECT i.product_id, i.product_name,
                       SUM(i.quantity) AS units,
                       SUM(i.quantity * i.unit_price) AS revenue
                FROM order_item i
                JOIN shop_order o ON o.id = i.order_id
                """
                    + "WHERE "
                    + PAID_ORDERS
                    + paid.sql()
                    + " GROUP BY i.product_id, i.product_name ORDER BY revenue DESC LIMIT 6")
            .params(paid.values())
            .query(TopRow.class)
            .list()
            .stream()
            .map(
                row ->
                    new DashboardView.TopProduct(
                        row.productId(), row.productName(), row.units().longValue(), row.revenue()))
            .toList();
    List<DashboardView.StatusCount> distribution =
        jdbc
            .sql(
                """
                SELECT o.status, COUNT(*) AS order_count
                FROM shop_order o
                WHERE 1 = 1
                """
                    + created.sql()
                    + " GROUP BY o.status")
            .params(created.values())
            .query(DistributionRow.class)
            .list()
            .stream()
            .map(
                row ->
                    new DashboardView.StatusCount(
                        OrderStatus.of(row.status()), row.orderCount().longValue()))
            .toList();
    long products =
        jdbc.sql("SELECT COUNT(*) FROM product WHERE active = TRUE").query(Long.class).single();
    long customers =
        jdbc.sql("SELECT COUNT(*) FROM app_user WHERE role = 'CUSTOMER'")
            .query(Long.class)
            .single();
    return new DashboardView(
        new DashboardView.Summary(
            counts.totalOrders().longValue(),
            counts.pendingPayment().longValue(),
            counts.pendingShipment().longValue(),
            revenue),
        products,
        customers,
        trend,
        top,
        distribution,
        new DashboardView.Range(
            trendPeriod.from().toString(), trendPeriod.to().toString(), includeSamples));
  }

  /** 把销售趋势导出为带 BOM 的 UTF-8 CSV，便于 Excel 直接打开中文内容。 */
  public byte[] csv(LocalDate from, LocalDate to, boolean includeSamples) {
    StringBuilder csv = new StringBuilder("\uFEFF日期,已付订单数,销售额（人民币演示值）\r\n");
    for (DashboardView.TrendPoint point : stats(from, to, includeSamples).trend()) {
      csv.append(point.day())
          .append(',')
          .append(point.orders())
          .append(',')
          .append(point.revenue().setScale(2, RoundingMode.HALF_UP).toPlainString())
          .append("\r\n");
    }
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  /** 规范化日期范围：只给了结束日期则取此前 14 天，只给了开始日期则统计到今天。 */
  private Period period(LocalDate from, LocalDate to) {
    if (from == null && to != null) from = to.minusDays(DEFAULT_RANGE_DAYS - 1);
    if (from != null && to == null) to = LocalDate.now();
    if (from != null && (from.isAfter(to) || ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS)) {
      throw new ResponseStatusException(BAD_REQUEST, "请选择前后顺序正确且不超过一年的日期范围");
    }
    return new Period(from, to);
  }

  /** 生成“时间列落在 [from, to+1天) 范围内”的条件；可选择排除预置演示订单。 */
  private Filter filter(String column, Period period, boolean includeSamples) {
    String sql = includeSamples ? "" : " AND o.sample = FALSE";
    Map<String, Object> values = new HashMap<>();
    if (period.from() != null) {
      sql += " AND " + column + " >= :from";
      values.put("from", period.from().atStartOfDay());
    }
    if (period.to() != null) {
      sql += " AND " + column + " < :until";
      values.put("until", period.to().plusDays(1).atStartOfDay());
    }
    return new Filter(sql, values);
  }
}
