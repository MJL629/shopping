// AI 辅助实现（Codex、ZCode）。后台商品目录管理接口；路径由 SecurityConfiguration 限定为仅管理员可访问。
package cn.shiguang.shop.admin;

import cn.shiguang.shop.product.AdminProductPage;
import cn.shiguang.shop.product.ProductRequest;
import cn.shiguang.shop.product.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** 管理员的商品目录接口：列表、新增、修改、下架与重新上架。 */
@RestController
@RequestMapping("/api/admin/products")
public class AdminProductController {
  private final ProductService products;

  public AdminProductController(ProductService products) {
    this.products = products;
  }

  /** 后台商品列表（含已下架商品），可按名称关键字检索并分页。 */
  @GetMapping
  public AdminProductPage list(
      @RequestParam(defaultValue = "") @Size(max = 100) String keyword,
      @RequestParam(defaultValue = "1") @Min(1) @Max(1000000) int page,
      @RequestParam(defaultValue = "12") @Min(1) @Max(100) int size) {
    return products.searchForAdmin(keyword, page, size);
  }

  /** 新增商品，返回新商品的编号。 */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> create(@Valid @RequestBody ProductRequest product) {
    return Map.of("id", products.create(product));
  }

  /** 修改商品资料。 */
  @PutMapping("/{id}")
  public Map<String, Boolean> update(
      @PathVariable long id, @Valid @RequestBody ProductRequest product) {
    products.update(id, product);
    return Map.of("saved", true);
  }

  /** 下架商品：停止展示，但保留记录与历史订单快照。 */
  @DeleteMapping("/{id}")
  public Map<String, Boolean> withdraw(@PathVariable long id) {
    products.withdraw(id);
    return Map.of("removed", true);
  }

  /** 把已下架的商品重新上架。 */
  @PostMapping("/{id}/restore")
  public Map<String, Boolean> restore(@PathVariable long id) {
    products.restore(id);
    return Map.of("restored", true);
  }
}
