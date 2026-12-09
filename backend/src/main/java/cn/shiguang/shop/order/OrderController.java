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

  /** 下单时填写的收件资料。约束注解上的中文说明会汇总到出错响应的 detail 中，直接展示给用户。 */
  public record Checkout(
      @NotBlank(message = "请填写收件人姓名") @Size(max = 50, message = "收件人姓名不能超过50个字")
          String recipientName,
      @NotBlank(message = "请填写收件邮箱")
          @Email(message = "收件邮箱格式不正确")
          @Size(max = 254, message = "收件邮箱过长")
          String recipientEmail,
      @NotBlank(message = "请填写联系电话")
          @Pattern(regexp = "[0-9+() -]{6,30}", message = "联系电话应为6到30位数字，可含空格与+ ( ) -")
          String recipientPhone,
      @NotBlank(message = "请填写收货地址") @Size(min = 5, max = 300, message = "收货地址应为5到300个字")
          String shippingAddress) {}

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
