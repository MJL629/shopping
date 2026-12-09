// AI 辅助实现（Codex、ZCode）。发货邮件的发送：从发件箱取任务，经 SMTP 发出，失败则延迟重试。
package cn.shiguang.shop.mail;

import cn.shiguang.shop.ShopProperties;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 邮件发送任务。
 *
 * <p>发货时只把邮件任务写进 mail_outbox（发件箱）表，由本类在事务之外取出并发送。这样应用重启不会丢邮件， 发送失败也能重试；发送结果会写回表中，管理员可以在后台看到。
 */
@Component
public class MailDispatcher {
  /** 同一封邮件最多尝试发送的次数。 */
  private static final int MAX_ATTEMPTS = 3;

  /** 每轮最多处理的邮件数。 */
  private static final int BATCH_SIZE = 10;

  /** 任务被认领后超过这个时长仍未结束，视为处理它的进程已经崩溃。 */
  private static final Duration STALE_AFTER = Duration.ofMinutes(5);

  private static final Logger log = LoggerFactory.getLogger(MailDispatcher.class);

  private final JdbcClient jdbc;
  private final JavaMailSender mail;
  private final ShopProperties.Mail settings;

  /** 发件箱里的一条待发送任务。 */
  public record Job(long id, String recipient, String subject, String body, int attempts) {}

  public MailDispatcher(JdbcClient jdbc, JavaMailSender mail, ShopProperties properties) {
    this.jdbc = jdbc;
    this.mail = mail;
    this.settings = properties.mail();
  }

  @Scheduled(
      fixedDelayString = "${shop.mail.poll-interval}",
      initialDelayString = "${shop.mail.initial-delay}")
  public void dispatch() {
    releaseStaleJobs();
    for (Job job : dueJobs()) {
      if (claim(job) != 1) continue;
      deliver(job);
    }
  }

  /** 把长时间停留在“发送中”的任务放回队列：处理它的进程可能已经崩溃。 */
  private void releaseStaleJobs() {
    jdbc.sql(
            """
            UPDATE mail_outbox
            SET status = 'FAILED', locked_at = NULL, next_attempt_at = CURRENT_TIMESTAMP
            WHERE status = 'SENDING' AND locked_at < :cutoff
            """)
        .param("cutoff", LocalDateTime.now().minus(STALE_AFTER))
        .update();
  }

  /** 取出到期的待发送或发送失败（且未超过次数上限）的邮件。 */
  private List<Job> dueJobs() {
    return jdbc.sql(
            """
            SELECT id, recipient, subject, body, attempts
            FROM mail_outbox
            WHERE status IN ('PENDING', 'FAILED')
              AND attempts < :maxAttempts
              AND next_attempt_at <= CURRENT_TIMESTAMP
            ORDER BY id
            LIMIT :batchSize
            """)
        .param("maxAttempts", MAX_ATTEMPTS)
        .param("batchSize", BATCH_SIZE)
        .query(Job.class)
        .list();
  }

  /**
   * 认领一条任务：把状态改为“发送中”并把尝试次数加一。
   *
   * <p>条件更新保证同一条任务在同一时刻只被一个线程处理。
   */
  private int claim(Job job) {
    return jdbc.sql(
            """
            UPDATE mail_outbox
            SET status = 'SENDING', attempts = attempts + 1, locked_at = CURRENT_TIMESTAMP
            WHERE id = :id AND status IN ('PENDING', 'FAILED') AND attempts < :maxAttempts
            """)
        .param("id", job.id())
        .param("maxAttempts", MAX_ATTEMPTS)
        .update();
  }

  /** 发送邮件并记录结果。SMTP 调用在数据库事务之外进行，失败不会影响已提交的发货状态。 */
  private void deliver(Job job) {
    try {
      SimpleMailMessage message = new SimpleMailMessage();
      message.setFrom(settings.from());
      message.setTo(job.recipient());
      message.setSubject(job.subject());
      message.setText(job.body());
      mail.send(message);
      // LOCAL_CAPTURE 模式下邮件只到达本机测试邮箱，因此记录为 CAPTURED，而不是 SENT。
      String status = "LOCAL_CAPTURE".equals(settings.mode()) ? "CAPTURED" : "SENT";
      jdbc.sql(
              """
              UPDATE mail_outbox
              SET status = :status, sent_at = CURRENT_TIMESTAMP, last_error = NULL, locked_at = NULL
              WHERE id = :id
              """)
          .param("status", status)
          .param("id", job.id())
          .update();
      // 日志里只记录任务编号，不记录收件人邮箱。
      log.info("发货邮件 {} 已发出，状态 {}", job.id(), status);
    } catch (Exception error) {
      // 失败后按 30 秒、60 秒、120 秒……逐次加长等待时间再重试。
      jdbc.sql(
              """
              UPDATE mail_outbox
              SET status = 'FAILED', last_error = :error, locked_at = NULL, next_attempt_at = :next
              WHERE id = :id
              """)
          .param("error", "SMTP delivery failed (" + error.getClass().getSimpleName() + ")")
          .param("next", LocalDateTime.now().plusSeconds(30L << Math.min(job.attempts(), 5)))
          .param("id", job.id())
          .update();
      log.warn("发货邮件 {} 第 {} 次发送失败，已安排重试：{}", job.id(), job.attempts() + 1, error.toString());
    }
  }
}
