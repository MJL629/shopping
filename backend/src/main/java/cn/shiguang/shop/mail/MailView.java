// AI 辅助实现（Codex、ZCode）。后台邮件列表中的一行。
package cn.shiguang.shop.mail;

import java.time.LocalDateTime;

/**
 * 发货邮件的发送记录。
 *
 * @param status PENDING（待发送）、SENDING（发送中）、SENT（已通过 SMTP 发出）、CAPTURED（已到达本地测试邮箱）、FAILED（发送失败）
 * @param attempts 已尝试发送的次数
 * @param lastError 最近一次失败的原因
 */
public record MailView(
    long id,
    long orderId,
    String orderNumber,
    String recipient,
    String subject,
    String body,
    String status,
    int attempts,
    LocalDateTime createdAt,
    LocalDateTime sentAt,
    String lastError) {}
