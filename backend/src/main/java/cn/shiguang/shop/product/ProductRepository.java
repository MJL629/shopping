// AI 辅助实现（Codex、ZCode）。商品的数据库访问：所有商品 SQL 集中在这个类。
package cn.shiguang.shop.product;

import cn.shiguang.shop.LikePattern;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

/** 商品数据访问层。参数一律通过命名参数绑定，不把用户输入拼进 SQL。 */
@Repository
public class ProductRepository {
  private static final String COLUMNS =
      """
      id, name, category, price, stock, image_url, tagline, description, brand, source_type,
      source_url, original_name, gallery_json, specifications_json, source_price,
      source_currency, source_observed_at, merchant_name
      """;

  // ESCAPE '!' 让用户输入里的 % 和 _ 按字面匹配，关键字模式由 LikePattern 生成。
  private static final String FILTER =
      """
      FROM product
      WHERE active = TRUE
        AND (:category = '' OR category = :category)
        AND (:keyword = ''
             OR name LIKE :pattern ESCAPE '!'
             OR description LIKE :pattern ESCAPE '!'
             OR original_name LIKE :pattern ESCAPE '!'
             OR brand LIKE :pattern ESCAPE '!')
      """;

  /** 后台列表需要展示的列；与前台相比多了上下架状态，少了来源明细。 */
  private static final String ADMIN_COLUMNS =
      """
      id, name, category, price, stock, image_url, tagline, description, active, brand,
      source_type, source_url
      """;

  private static final String ADMIN_FILTER = " FROM product WHERE name LIKE :pattern ESCAPE '!'";

  private final JdbcClient jdbc;

  public ProductRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 前台商品搜索：只返回在售商品，按白名单中的规则排序并分页。 */
  public ProductPage search(String keyword, String category, int page, int size, String sort) {
    // 排序规则只可能是下面几种固定写法，不会接受用户提供的 SQL 片段。
    // 默认顺序：原创样例 → 商店目录 → 书目 → 其他，同类之间按编号排列。
    String ordering =
        switch (sort) {
          case "price_asc" -> "price ASC, id ASC";
          case "price_desc" -> "price DESC, id ASC";
          case "newest" -> "id DESC";
          default ->
              """
              CASE source_type
                   WHEN 'ORIGINAL' THEN 0
                   WHEN 'MERCHANT_CATALOG' THEN 1
                   WHEN 'OPEN_LIBRARY' THEN 2
                   ELSE 3
              END, id ASC
              """;
        };
    String pattern = LikePattern.contains(keyword);
    long total =
        bind(jdbc.sql("SELECT COUNT(*)" + FILTER), keyword, category, pattern)
            .query(Long.class)
            .single();
    List<Product> items =
        bind(
                jdbc.sql(
                    "SELECT "
                        + COLUMNS
                        + FILTER
                        + " ORDER BY "
                        + ordering
                        + " LIMIT :limit OFFSET :offset"),
                keyword,
                category,
                pattern)
            .param("limit", size)
            .param("offset", (long) (page - 1) * size)
            .query(Product.class)
            .list();
    return new ProductPage(items, total, page, size);
  }

  private JdbcClient.StatementSpec bind(
      JdbcClient.StatementSpec query, String keyword, String category, String pattern) {
    return query.param("keyword", keyword).param("category", category).param("pattern", pattern);
  }

  /** 按编号读取在售商品。 */
  public Optional<Product> find(long id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM product WHERE id = :id AND active = TRUE")
        .param("id", id)
        .query(Product.class)
        .optional();
  }

  /** 前台分类筛选项：在售商品中出现过的分类，按名称排序。 */
  public List<String> categories() {
    return jdbc.sql(
            """
            SELECT DISTINCT category FROM product
            WHERE active = TRUE
            ORDER BY category
            """)
        .query(String.class)
        .list();
  }

  /** 后台商品列表：包含已下架的商品，按名称关键字检索。 */
  public AdminProductPage searchForAdmin(String keyword, int page, int size) {
    String pattern = LikePattern.contains(keyword);
    long total =
        jdbc.sql("SELECT COUNT(*)" + ADMIN_FILTER)
            .param("pattern", pattern)
            .query(Long.class)
            .single();
    List<AdminProductView> items =
        jdbc.sql(
                "SELECT "
                    + ADMIN_COLUMNS
                    + ADMIN_FILTER
                    + " ORDER BY id DESC LIMIT :size OFFSET :offset")
            .param("pattern", pattern)
            .param("size", size)
            .param("offset", (long) (page - 1) * size)
            .query(AdminProductView.class)
            .list();
    return new AdminProductPage(items, total, page, size);
  }

  /** 插入一件新商品，返回数据库生成的编号。 */
  public long insert(ProductRequest product) {
    GeneratedKeyHolder keys = new GeneratedKeyHolder();
    jdbc.sql(
            """
            INSERT INTO product (name, category, price, stock, image_url, tagline, description, active)
            VALUES (:name, :category, :price, :stock, :image, :tagline, :description, :active)
            """)
        .param("name", product.name().trim())
        .param("category", product.category().trim())
        .param("price", product.price())
        .param("stock", product.stock())
        .param("image", product.imageUrl())
        .param("tagline", product.tagline())
        .param("description", product.description())
        .param("active", product.active())
        .update(keys);
    // MySQL 只返回自增主键一列；H2 等数据库会把带默认值的 created_at 一并返回，
    // 所以按键名查找 id，而不是假设结果里只有一列。
    Map<String, Object> row = keys.getKeyList().get(0);
    for (Map.Entry<String, Object> entry : row.entrySet()) {
      if ("id".equalsIgnoreCase(entry.getKey())) return ((Number) entry.getValue()).longValue();
    }
    return ((Number) row.values().iterator().next()).longValue();
  }

  /** 用提交的资料整体替换商品信息；返回受影响的行数（0 表示商品不存在）。 */
  public int update(long id, ProductRequest product) {
    return jdbc.sql(
            """
            UPDATE product
            SET name = :name, category = :category, price = :price, stock = :stock,
                image_url = :image, tagline = :tagline, description = :description,
                active = :active
            WHERE id = :id
            """)
        .param("id", id)
        .param("name", product.name().trim())
        .param("category", product.category().trim())
        .param("price", product.price())
        .param("stock", product.stock())
        .param("image", product.imageUrl())
        .param("tagline", product.tagline())
        .param("description", product.description())
        .param("active", product.active())
        .update();
  }

  /** 上架或下架：只改在售标记，商品记录和历史订单快照都保留。 */
  public int setActive(long id, boolean active) {
    return jdbc.sql("UPDATE product SET active = :active WHERE id = :id")
        .param("active", active)
        .param("id", id)
        .update();
  }
}
