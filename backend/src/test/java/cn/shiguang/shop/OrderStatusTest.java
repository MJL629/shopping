// AI 辅助测试（ZCode）。订单状态机的流转规则，不依赖数据库。
package cn.shiguang.shop;

import static cn.shiguang.shop.order.OrderStatus.*;
import static org.assertj.core.api.Assertions.*;

import cn.shiguang.shop.order.OrderStatus;
import org.junit.jupiter.api.Test;

class OrderStatusTest {
  @Test
  void onlyTheDocumentedTransitionsAreAllowed() {
    assertThat(PENDING_PAYMENT.canMoveTo(PAID)).isTrue();
    assertThat(PENDING_PAYMENT.canMoveTo(CANCELLED)).isTrue();
    assertThat(PAID.canMoveTo(SHIPPED)).isTrue();
    assertThat(SHIPPED.canMoveTo(COMPLETED)).isTrue();
    // 不能跳步，也不能回退；已付款的订单不能直接取消。
    for (OrderStatus target : OrderStatus.values()) {
      assertThat(PENDING_PAYMENT.canMoveTo(target))
          .isEqualTo(target == PAID || target == CANCELLED);
      assertThat(PAID.canMoveTo(target)).isEqualTo(target == SHIPPED);
      assertThat(SHIPPED.canMoveTo(target)).isEqualTo(target == COMPLETED);
      assertThat(CANCELLED.canMoveTo(target)).isFalse();
      assertThat(COMPLETED.canMoveTo(target)).isFalse();
    }
  }

  @Test
  void revenueOnlyCountsPaidShippedAndCompletedOrders() {
    for (OrderStatus status : OrderStatus.values()) {
      boolean paid = status == PAID || status == SHIPPED || status == COMPLETED;
      assertThat(status.isPaid()).isEqualTo(paid);
    }
  }

  @Test
  void statusNamesRoundTripAndUnknownNamesAreRejected() {
    for (OrderStatus status : OrderStatus.values()) {
      assertThat(OrderStatus.of(status.name())).isSameAs(status);
    }
    assertThatThrownBy(() -> OrderStatus.of("PAYED")).isInstanceOf(IllegalStateException.class);
  }
}
