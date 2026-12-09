// AI 辅助测试（ZCode）。通过 HTTP 验证后台邮件列表与失败重试（C05）。
package cn.shiguang.shop;

import static cn.shiguang.shop.ShopTestSupport.admin;
import static cn.shiguang.shop.ShopTestSupport.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cn.shiguang.shop.cart.CartService;
import cn.shiguang.shop.order.OrderService;
import cn.shiguang.shop.order.OrderView;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:adminmail;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "spring.datasource.username=sa",
      "spring.datasource.password=",
      "spring.datasource.driver-class-name=org.h2.Driver",
      "shop.mail.initial-delay=3600000"
    })
@AutoConfigureMockMvc
@Transactional
class AdminMailApiTest {
  @Autowired MockMvc mvc;
  @Autowired JdbcClient jdbc;
  @Autowired CartService cart;
  @Autowired OrderService orders;

  /** 一笔已发货订单对应的邮件任务。 */
  private record ShippedMail(long id, String orderNumber) {}

  /** 走一遍下单、付款、发货，返回生成的邮件任务（发送线程在测试中不运行）。 */
  private ShippedMail shippedMail() {
    long user = ShopTestSupport.newUser(jdbc);
    cart.add(user, 1, 1);
    OrderView order =
        orders.checkout(
            user,
            UUID.randomUUID().toString(),
            new OrderService.Address("测试顾客", "test@example.test", "13800000000", "校园测试地址第一教学楼"));
    orders.pay(user, order.id());
    orders.ship(order.id(), "DEMO-TEST-1");
    long mailId =
        jdbc.sql("SELECT id FROM mail_outbox WHERE order_id=:order")
            .param("order", order.id())
            .query(Long.class)
            .single();
    return new ShippedMail(mailId, order.orderNumber());
  }

  private String column(String column, long mail) {
    return jdbc.sql("SELECT " + column + " FROM mail_outbox WHERE id=:id")
        .param("id", mail)
        .query(String.class)
        .single();
  }

  @Test
  void shipmentMailIsListedAndOnlyFailedMailCanBeRetried() throws Exception {
    ShippedMail mail = shippedMail();
    mvc.perform(get("/api/admin/mail").with(authentication(admin())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].status").value("PENDING"))
        .andExpect(jsonPath("$[0].attempts").value(0))
        .andExpect(jsonPath("$[0].recipient").value("test@example.test"))
        .andExpect(jsonPath("$[0].orderNumber").value(mail.orderNumber()))
        .andExpect(jsonPath("$[0].subject").value(endsWith(mail.orderNumber())));
    // 尚未失败的邮件不能重试。
    mvc.perform(
            post("/api/admin/mail/" + mail.id() + "/retry")
                .with(csrf())
                .with(authentication(admin())))
        .andExpect(status().isConflict());
    assertThat(column("status", mail.id())).isEqualTo("PENDING");
    // 模拟三次发送都失败。
    jdbc.sql(
            "UPDATE mail_outbox SET status='FAILED', attempts=3,"
                + " last_error='SMTP delivery failed (MailSendException)' WHERE id=:id")
        .param("id", mail.id())
        .update();
    mvc.perform(get("/api/admin/mail").with(authentication(admin())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].status").value("FAILED"))
        .andExpect(jsonPath("$[0].attempts").value(3))
        .andExpect(jsonPath("$[0].lastError").value("SMTP delivery failed (MailSendException)"));
    // 重试后回到待发送，已尝试次数清零、失败原因清空。
    mvc.perform(
            post("/api/admin/mail/" + mail.id() + "/retry")
                .with(csrf())
                .with(authentication(admin())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.queued").value(true));
    assertThat(column("status", mail.id())).isEqualTo("PENDING");
    assertThat(
            jdbc.sql("SELECT attempts FROM mail_outbox WHERE id=:id")
                .param("id", mail.id())
                .query(Integer.class)
                .single())
        .isZero();
    assertThat(
            jdbc.sql("SELECT last_error FROM mail_outbox WHERE id=:id")
                .param("id", mail.id())
                .query(String.class)
                .optional())
        .isEmpty();
  }

  @Test
  void mailRecordsAreVisibleToAdministratorsOnly() throws Exception {
    mvc.perform(get("/api/admin/mail")).andExpect(status().isUnauthorized());
    long userId = ShopTestSupport.newUser(jdbc);
    mvc.perform(get("/api/admin/mail").with(authentication(customer(userId))))
        .andExpect(status().isForbidden());
    mvc.perform(post("/api/admin/mail/1/retry").with(csrf()).with(authentication(customer(userId))))
        .andExpect(status().isForbidden());
  }
}
