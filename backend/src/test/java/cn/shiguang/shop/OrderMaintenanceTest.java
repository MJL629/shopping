// AI 辅助测试（ZCode）。验证定时任务：一轮处理会取消所有超时订单，单个订单失败不影响其余订单。
package cn.shiguang.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;

import cn.shiguang.shop.cart.CartService;
import cn.shiguang.shop.order.OrderMaintenance;
import cn.shiguang.shop.order.OrderService;
import cn.shiguang.shop.order.OrderStatus;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:maintenance;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000",
      "shop.demo.seed-orders=false"
    })
@Transactional
class OrderMaintenanceTest {
  @Autowired JdbcClient jdbc;
  @Autowired CartService cart;
  @Autowired OrderMaintenance maintenance;
  // spy 仍然执行真实逻辑，但可以让指定的调用抛出异常，用来模拟单个订单处理失败。
  @MockitoSpyBean OrderService orders;

  long user;

  @BeforeEach
  void createCustomer() {
    user = ShopTestSupport.newUser(jdbc);
  }

  /** 下单并把下单时间改到 31 分钟前，使其超过 30 分钟的付款时限。 */
  private long expiredOrder() {
    long id = checkout();
    jdbc.sql("UPDATE shop_order SET created_at = :created WHERE id = :id")
        .param("created", LocalDateTime.now().minusMinutes(31))
        .param("id", id)
        .update();
    return id;
  }

  private long checkout() {
    cart.add(user, 1, 1);
    return orders
        .checkout(
            user,
            UUID.randomUUID().toString(),
            new OrderService.Address("测试顾客", "timeout@example.test", "13800000000", "校园测试地址第一教学楼"))
        .id();
  }

  private OrderStatus status(long order) {
    return OrderStatus.of(
        jdbc.sql("SELECT status FROM shop_order WHERE id = :id")
            .param("id", order)
            .query(String.class)
            .single());
  }

  @Test
  void oneRunCancelsEveryExpiredOrderAndLeavesTheOthersAlone() {
    long first = expiredOrder();
    long second = expiredOrder();
    long fresh = checkout();
    maintenance.expire();
    assertThat(status(first)).isEqualTo(OrderStatus.CANCELLED);
    assertThat(status(second)).isEqualTo(OrderStatus.CANCELLED);
    // 未超时的订单保持待付款。
    assertThat(status(fresh)).isEqualTo(OrderStatus.PENDING_PAYMENT);
  }

  @Test
  void aFailingOrderDoesNotStopTheOthers() {
    long broken = expiredOrder();
    long healthy = expiredOrder();
    doThrow(new IllegalStateException("模拟处理失败")).when(orders).expire(broken);

    assertThatCode(maintenance::expire).doesNotThrowAnyException();

    // 处理失败的订单保持原状，下一轮会再次尝试；同一轮里的其他订单照常取消。
    assertThat(status(broken)).isEqualTo(OrderStatus.PENDING_PAYMENT);
    assertThat(status(healthy)).isEqualTo(OrderStatus.CANCELLED);
  }
}
