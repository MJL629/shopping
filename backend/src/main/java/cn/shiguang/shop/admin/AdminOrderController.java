// AI 辅助实现（Codex、ZCode）。后台订单管理接口；路径由 SecurityConfiguration 限定为仅管理员可访问。
package cn.shiguang.shop.admin;

import cn.shiguang.shop.order.OrderPage;
import cn.shiguang.shop.order.OrderService;
import cn.shiguang.shop.order.OrderView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

/** 管理员的订单接口：查询全部订单并发货。 */
@RestController
@RequestMapping("/api/admin/orders")
public class AdminOrderController {
  private final OrderService orders;

  public AdminOrderController(OrderService orders) {
    this.orders = orders;
  }

  /** 发货时填写的物流单号。 */
  public record Shipping(
      @NotBlank(message = "请填写物流单号") @Size(max = 100, message = "物流单号不能超过100个字")
          String trackingNumber) {}

  /** 订单列表：可按状态过滤、按订单号关键字检索并分页。 */
  @GetMapping
  public OrderPage list(
      @RequestParam(defaultValue = "") @Size(max = 30) String status,
      @RequestParam(defaultValue = "") @Size(max = 80) String keyword,
      @RequestParam(defaultValue = "1") @Min(1) @Max(1000000) int page,
      @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
    return orders.list(0, true, status, page, size, keyword);
  }

  /** 发货：订单转为已发货，并生成一封发货确认邮件。 */
  @PostMapping("/{id}/ship")
  public OrderView ship(@PathVariable long id, @Valid @RequestBody Shipping body) {
    return orders.ship(id, body.trackingNumber().trim());
  }
}
