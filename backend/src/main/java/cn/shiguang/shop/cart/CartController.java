// AI 辅助实现（Codex、ZCode）。购物袋接口：购物袋属于当前登录的顾客，接口只接收商品编号与数量。
package cn.shiguang.shop.cart;

import cn.shiguang.shop.auth.ShopPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 顾客的购物袋接口；要求登录，权限由 SecurityConfiguration 统一控制。 */
@RestController
@RequestMapping("/api/cart")
public class CartController {
  private final CartService cart;

  public CartController(CartService cart) {
    this.cart = cart;
  }

  /** 加入购物袋时提交的内容。 */
  public record Add(
      @Min(value = 1, message = "商品编号不正确") long productId,
      @Min(value = 1, message = "商品数量至少为1件") @Max(value = 99, message = "每种商品最多购买99件")
          int quantity) {}

  /** 修改数量时提交的内容；没有单独的“移除”请求体，数量始终是 1 到 99。 */
  public record Quantity(
      @Min(value = 1, message = "商品数量至少为1件") @Max(value = 99, message = "每种商品最多购买99件")
          int quantity) {}

  @GetMapping
  public CartService.CartView get(@AuthenticationPrincipal ShopPrincipal user) {
    return cart.get(user.id());
  }

  @PostMapping
  public CartService.CartView add(
      @AuthenticationPrincipal ShopPrincipal user, @Valid @RequestBody Add body) {
    return cart.add(user.id(), body.productId(), body.quantity());
  }

  /** 修改某件商品的数量。 */
  @PutMapping("/{id}")
  public CartService.CartView set(
      @AuthenticationPrincipal ShopPrincipal user,
      @PathVariable long id,
      @Valid @RequestBody Quantity body) {
    return cart.set(user.id(), id, body.quantity());
  }

  /** 移除某件商品。 */
  @DeleteMapping("/{id}")
  public CartService.CartView remove(
      @AuthenticationPrincipal ShopPrincipal user, @PathVariable long id) {
    return cart.remove(user.id(), id);
  }
}
