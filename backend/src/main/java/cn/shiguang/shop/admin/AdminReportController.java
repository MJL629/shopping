// AI 辅助实现（Codex、ZCode）。经营统计与报表导出接口；路径由 SecurityConfiguration 限定为仅管理员可访问。
package cn.shiguang.shop.admin;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 管理员的统计接口：经营概览与销售报表导出。 */
@RestController
@RequestMapping("/api/admin")
public class AdminReportController {
  /** CSV 文件带 UTF-8 BOM，Excel 打开时中文不会乱码。 */
  private static final MediaType CSV = MediaType.parseMediaType("text/csv;charset=UTF-8");

  private final SalesReports reports;

  public AdminReportController(SalesReports reports) {
    this.reports = reports;
  }

  /**
   * 经营概览。
   *
   * @param from 开始日期（可选），格式 yyyy-MM-dd
   * @param to 结束日期（可选）
   * @param includeSamples 是否包含预置的演示订单
   */
  @GetMapping("/stats")
  public DashboardView stats(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "true") boolean includeSamples) {
    return reports.stats(from, to, includeSamples);
  }

  /** 把销售趋势导出为 CSV 文件。 */
  @GetMapping("/reports/sales.csv")
  public ResponseEntity<byte[]> salesCsv(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "true") boolean includeSamples) {
    return ResponseEntity.ok()
        .header("Content-Disposition", "attachment; filename=shiguang-sales.csv")
        .contentType(CSV)
        .body(reports.csv(from, to, includeSamples));
  }
}
