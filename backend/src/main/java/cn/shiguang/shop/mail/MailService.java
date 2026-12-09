// AI 辅助实现（Codex、ZCode）。后台的邮件发送记录与失败重试。
package cn.shiguang.shop.mail;

import static org.springframework.http.HttpStatus.CONFLICT;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 邮件记录查询。真正的发送过程在 {@link MailDispatcher} 中完成。 */
@Service
public class MailService {
  /** 列表最多显示的邮件数量，按创建时间倒序。 */
  private static final int LIST_LIMIT = 100;

  private final JdbcClient jdbc;

  public MailService(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  /** 最近的邮件及其所属订单号。 */
  public List<MailView> list() {
    return jdbc.sql(
            """
            SELECT m.id, m.order_id, o.order_number, m.recipient, m.subject, m.body,
                   m.status, m.attempts, m.created_at, m.sent_at, m.last_error
            FROM mail_outbox m
            JOIN shop_order o ON o.id = m.order_id
            ORDER BY m.id DESC
            LIMIT :limit
            """)
        .param("limit", LIST_LIMIT)
        .query(MailView.class)
        .list();
  }

  /** 人工重试一封发送失败的邮件：状态回到待发送，已尝试次数清零。 */
  public void retry(long id) {
    int changed =
        jdbc.sql(
                """
                UPDATE mail_outbox
                SET status = 'PENDING', attempts = 0, last_error = NULL,
                    next_attempt_at = CURRENT_TIMESTAMP
                WHERE id = :id AND status = 'FAILED'
                """)
            .param("id", id)
            .update();
    if (changed != 1) throw new ResponseStatusException(CONFLICT, "仅失败的邮件可以重试");
  }
}
