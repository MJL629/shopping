// AI 辅助实现（Codex、ZCode）。商品业务：前台检索与后台目录管理。
package cn.shiguang.shop.product;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 商品业务层。前台只看到在售商品；后台的增删改在这里校验规则后交给 ProductRepository。 */
@Service
public class ProductService {
  /** 随应用保存的图片。 */
  private static final Pattern SITE_IMAGE = Pattern.compile("/images/[A-Za-z0-9_./-]+");

  /** 通过后台上传接口生成的文件名：UUID 加扩展名。 */
  private static final Pattern UPLOADED_IMAGE =
      Pattern.compile("/uploads/[a-f0-9-]{36}\\.(png|jpg)");

  private static final Logger log = LoggerFactory.getLogger(ProductService.class);

  private final ProductRepository products;

  public ProductService(ProductRepository products) {
    this.products = products;
  }

  public ProductPage search(String keyword, String category, int page, int size, String sort) {
    return products.search(keyword, category, page, size, sort);
  }

  /** 商品详情；已下架的商品对顾客等同于不存在。 */
  public Product find(long id) {
    return products.find(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "商品不存在或已下架"));
  }

  public List<String> categories() {
    return products.categories();
  }

  public AdminProductPage searchForAdmin(String keyword, int page, int size) {
    return products.searchForAdmin(keyword, page, size);
  }

  /** 新增商品，返回新商品的编号。 */
  public long create(ProductRequest product) {
    checkImage(product.imageUrl());
    long id = products.insert(product);
    log.info("新增商品 {}：{}", id, product.name());
    return id;
  }

  /** 修改商品资料。 */
  public void update(long id, ProductRequest product) {
    checkImage(product.imageUrl());
    if (products.update(id, product) == 0) throw missing();
    log.info("修改商品 {}：{}", id, product.name());
  }

  /** 下架商品。不直接删除记录：历史订单引用的商品编号和快照必须保留，之后也可以重新上架。 */
  public void withdraw(long id) {
    changeShelf(id, false);
  }

  /** 把已下架的商品重新上架。 */
  public void restore(long id) {
    changeShelf(id, true);
  }

  private void changeShelf(long id, boolean active) {
    if (products.setActive(id, active) == 0) throw missing();
    log.info("商品 {} {}", id, active ? "重新上架" : "下架");
  }

  /** 商品图片只能来自本站：内置图片或上传生成的文件，不允许引用任意外部地址。 */
  private void checkImage(String image) {
    if (!SITE_IMAGE.matcher(image).matches() && !UPLOADED_IMAGE.matcher(image).matches()) {
      throw new ResponseStatusException(BAD_REQUEST, "请上传图片，或选择本站已有商品图片");
    }
    if (image.contains("..")) throw new ResponseStatusException(BAD_REQUEST, "图片路径无效");
  }

  private ResponseStatusException missing() {
    return new ResponseStatusException(NOT_FOUND, "商品不存在");
  }
}
