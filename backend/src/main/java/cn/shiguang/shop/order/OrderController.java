// AI 辅助实现（Codex、ZCode）。顾客侧订单接口。
package cn.shiguang.shop.order;

import cn.shiguang.shop.auth.ShopPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 顾客的订单接口。除查询接口外都要求登录，权限由 SecurityConfiguration 统一控制。 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {
  private final OrderService orders;

  public OrderController(OrderService orders) {
    this.orders = orders;
  }

  /** 下单时填写的收件资料。 */
  public record Checkout(
      @NotBlank @Size(max = 50) String recipientName,
      @NotBlank @Email @Size(max = 254) String recipientEmail,
      @NotBlank @Pattern(regexp = "[0-9+() -]{6,30}") String recipientPhone,
      @NotBlank @Size(min = 5, max = 300) String shippingAddress) {}

  /** 我的订单：可按状态过滤并分页。 */
  @GetMapping
  public OrderPage list(
      @AuthenticationPrincipal ShopPrincipal user,
      @RequestParam(defaultValue = "") @Size(max = 30) String status,
      @RequestParam(defaultValue = "1") @Min(1) @Max(1000000) int page,
      @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
    return orders.list(user.id(), false, status, page, size);
  }

  /**
   * 下单。Idempotency-Key 由前端生成，重试时保持不变：网络波动或重复点击不会生成两笔订单。
   *
   * <p>金额由服务端计算，请求体里没有金额字段。
   */
  @PostMapping
  public OrderView checkout(
      @AuthenticationPrincipal ShopPrincipal user,
      @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9-]{16,64}") String key,
      @Valid @RequestBody Checkout body) {
    return orders.checkout(
        user.id(),
        key,
        new OrderService.Address(
            body.recipientName().trim(),
            body.recipientEmail().trim(),
            body.recipientPhone().trim(),
            body.shippingAddress().trim()));
  }

  /** 订单详情。只能查看自己的订单。 */
  @GetMapping("/{id}")
  public OrderView detail(@AuthenticationPrincipal ShopPrincipal user, @PathVariable long id) {
    return orders.get(user.id(), id, false);
  }

  /** 演示付款：只更新订单状态并记录付款结果，不产生真实扣款。 */
  @PostMapping("/{id}/pay")
  public OrderView pay(@AuthenticationPrincipal ShopPrincipal user, @PathVariable long id) {
    return orders.pay(user.id(), id);
  }

  /** 取消待付款的订单，库存随之恢复。 */
  @PostMapping("/{id}/cancel")
  public OrderView cancel(@AuthenticationPrincipal ShopPrincipal user, @PathVariable long id) {
    return orders.cancel(user.id(), id);
  }

  /** 确认收货。 */
  @PostMapping("/{id}/complete")
  public OrderView complete(@AuthenticationPrincipal ShopPrincipal user, @PathVariable long id) {
    return orders.complete(user.id(), id);
  }
}
