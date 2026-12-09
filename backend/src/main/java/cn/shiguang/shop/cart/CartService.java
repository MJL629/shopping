// AI 辅助实现（Codex、ZCode）。购物袋：每位顾客一份，写入前锁定顾客记录，避免并发下数量错乱。
package cn.shiguang.shop.cart;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 购物袋业务。
 *
 * <p>所有写操作都先对当前顾客的记录加行锁（SELECT … FOR UPDATE），把同一顾客的并发修改排队执行： 两个请求同时“加 1 件”时，后到的请求会读到前一个提交后的数量。
 */
@Service
public class CartService {
  private final JdbcClient jdbc;

  public CartService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /**
   * 购物袋中的一行。
   *
   * @param stock 商品当前库存，供页面提示可购买的上限
   * @param active 商品是否仍在售
   */
  public record CartLine(
      long productId,
      String name,
      String imageUrl,
      BigDecimal price,
      int stock,
      int quantity,
      boolean active) {}

  /** 购物袋整体：明细、总金额（由服务端按商品单价计算）与总件数。 */
  public record CartView(List<CartLine> items, BigDecimal totalAmount, int quantity) {}

  /** 校验数量时需要用到的商品状态。 */
  record ProductState(int stock, boolean active) {}

  /** 读取购物袋；金额和件数都由数据库中的单价与数量计算。 */
  public CartView get(long userId) {
    List<CartLine> items =
        jdbc.sql(
                """
                SELECT p.id AS product_id, p.name, p.image_url, p.price, p.stock,
                       c.quantity, p.active
                FROM cart_item c
                JOIN product p ON p.id = c.product_id
                WHERE c.user_id = :user
                ORDER BY p.id
                """)
            .param("user", userId)
            .query(CartLine.class)
            .list();
    BigDecimal total =
        items.stream()
            .map(line -> line.price().multiply(BigDecimal.valueOf(line.quantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return new CartView(items, total, items.stream().mapToInt(CartLine::quantity).sum());
  }

  /** 锁住顾客记录，直到当前事务结束。下单（OrderService）扣库存前也会调用。 */
  public void lockUser(long userId) {
    jdbc.sql("SELECT id FROM app_user WHERE id = :id FOR UPDATE")
        .param("id", userId)
        .query(Long.class)
        .single();
  }

  /** 把商品加入购物袋；已在袋中的商品累加数量。 */
  @Transactional
  public CartView add(long userId, long productId, int quantity) {
    lockUser(userId);
    // 锁定之后再读取已有数量，累加值不会被并发请求覆盖。
    int previous =
        jdbc.sql("SELECT quantity FROM cart_item WHERE user_id = :user AND product_id = :product")
            .param("user", userId)
            .param("product", productId)
            .query(Integer.class)
            .optional()
            .orElse(0);
    return setLocked(userId, productId, previous + quantity);
  }

  /** 直接设置某件商品的数量。 */
  @Transactional
  public CartView set(long userId, long productId, int quantity) {
    lockUser(userId);
    return setLocked(userId, productId, quantity);
  }

  /** 调用方已经持有顾客行锁。 */
  private CartView setLocked(long userId, long productId, int quantity) {
    if (quantity < 1 || quantity > 99) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "每种商品限购1至99件");
    }
    ProductState product =
        jdbc.sql("SELECT stock, active FROM product WHERE id = :id")
            .param("id", productId)
            .query(ProductState.class)
            .optional()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "商品不存在"));
    if (!product.active() || product.stock() < quantity) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "商品已下架或库存不足，请调整数量");
    }
    int updated =
        jdbc.sql(
                """
                UPDATE cart_item
                SET quantity = :quantity
                WHERE user_id = :user AND product_id = :product
                """)
            .param("quantity", quantity)
            .param("user", userId)
            .param("product", productId)
            .update();
    if (updated == 0) {
      jdbc.sql(
              """
              INSERT INTO cart_item (user_id, product_id, quantity)
              VALUES (:user, :product, :quantity)
              """)
          .param("user", userId)
          .param("product", productId)
          .param("quantity", quantity)
          .update();
    }
    return get(userId);
  }

  /** 从购物袋移除一件商品；移除不存在的商品也不会报错。 */
  @Transactional
  public CartView remove(long userId, long productId) {
    lockUser(userId);
    jdbc.sql("DELETE FROM cart_item WHERE user_id = :user AND product_id = :product")
        .param("user", userId)
        .param("product", productId)
        .update();
    return get(userId);
  }
}
