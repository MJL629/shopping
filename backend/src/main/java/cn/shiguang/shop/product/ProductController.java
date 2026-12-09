// AI 辅助实现（Codex、ZCode）。前台商品接口：浏览、搜索与分类。
package cn.shiguang.shop.product;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.*;

/** 前台商品接口，无需登录即可访问。 */
@RestController
@RequestMapping("/api")
public class ProductController {
  private final ProductService products;

  public ProductController(ProductService products) {
    this.products = products;
  }

  /**
   * 商品列表：按关键字、分类过滤，按白名单中的规则排序，并分页返回。
   *
   * @param sort 取值：featured（默认推荐）、price_asc、price_desc、newest
   */
  @GetMapping("/products")
  public ProductPage list(
      @RequestParam(defaultValue = "") @Size(max = 100) String keyword,
      @RequestParam(defaultValue = "") @Size(max = 40) String category,
      @RequestParam(defaultValue = "1") @Min(1) @Max(1000000) int page,
      @RequestParam(defaultValue = "9") @Min(1) @Max(50) int size,
      @RequestParam(defaultValue = "featured")
          @Pattern(regexp = "featured|price_asc|price_desc|newest")
          String sort) {
    return products.search(keyword.trim(), category.trim(), page, size, sort);
  }

  /** 商品详情；已下架的商品返回 404。 */
  @GetMapping("/products/{id}")
  public Product detail(@PathVariable @Min(1) long id) {
    return products.find(id);
  }

  /** 分类筛选项。 */
  @GetMapping("/categories")
  public List<String> categories() {
    return products.categories();
  }
}
