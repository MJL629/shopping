// AI 辅助实现（Codex、ZCode）。后台邮件接口；路径由 SecurityConfiguration 限定为仅管理员可访问。
package cn.shiguang.shop.admin;

import cn.shiguang.shop.mail.MailService;
import cn.shiguang.shop.mail.MailView;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** 管理员的邮件接口：查看发送记录、重试失败邮件。 */
@RestController
@RequestMapping("/api/admin/mail")
public class AdminMailController {
  private final MailService mail;

  public AdminMailController(MailService mail) {
    this.mail = mail;
  }

  /** 最近的发货邮件及其发送状态。 */
  @GetMapping
  public List<MailView> list() {
    return mail.list();
  }

  /** 把一封发送失败的邮件重新放入发送队列。 */
  @PostMapping("/{id}/retry")
  public Map<String, Boolean> retry(@PathVariable long id) {
    mail.retry(id);
    return Map.of("queued", true);
  }
}
