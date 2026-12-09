// AI 辅助实现（Codex、ZCode）。注册、登录、退出；接口不返回密码哈希。
package cn.shiguang.shop.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 认证接口：使用服务器端的 Session 保存登录状态，浏览器只持有会话 Cookie。
 *
 * <p>注册时写库的是 BCrypt 哈希而不是密码原文；登录成功后会更换会话编号，防止会话固定攻击。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
  /** BCrypt 只处理密码的前 72 个字节，超出的部分不参与校验。超过时直接拒绝， 并提示用户修改，避免出现“两段不同的密码都能登录”的情况。 */
  private static final int MAX_PASSWORD_BYTES = 72;

  /**
   * 账号不存在时用来比对的哈希。
   *
   * <p>无论账号是否存在都执行一次同样开销的密码比对，让“账号不存在”与“密码错误”的响应时间接近， 增加被用来枚举账号的难度。
   */
  private static final String DUMMY_HASH =
      "$2a$12$R9h/cIPz0gi.URNNX3kh2OPST9/PgBkqquzi.Ss7KIUgO2t0jWMUW";

  private static final Logger log = LoggerFactory.getLogger(AuthController.class);

  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final SecurityContextRepository contexts;

  public AuthController(
      UserRepository users, PasswordEncoder passwords, SecurityContextRepository contexts) {
    this.users = users;
    this.passwords = passwords;
    this.contexts = contexts;
  }

  /** 当前登录状态：未登录时 user 为 null；csrfToken 供后续写请求携带。 */
  public record SessionView(UserView user, String csrfToken) {}

  /** 注册时提交的资料。角色由服务端固定为顾客，不接受客户端指定。 */
  public record Register(
      @NotBlank(message = "请填写用户名")
          @Pattern(regexp = "[A-Za-z0-9_]{3,32}", message = "用户名须为3到32位字母、数字或下划线")
          String username,
      @NotBlank(message = "请填写昵称") @Size(max = 50, message = "昵称不能超过50个字") String displayName,
      @NotBlank(message = "请填写邮箱") @Email(message = "邮箱格式不正确") @Size(max = 254, message = "邮箱过长")
          String email,
      @NotBlank(message = "请填写密码") @Size(min = 8, max = 72, message = "密码长度须为8到72位")
          String password) {}

  public record Login(
      @NotBlank(message = "请填写用户名") @Size(max = 32, message = "用户名过长") String username,
      @NotBlank(message = "请填写密码") @Size(max = 72, message = "密码过长") String password) {}

  @GetMapping("/session")
  public SessionView session(Authentication authentication, CsrfToken csrf) {
    return new SessionView(
        authentication == null
            ? null
            : users.find(((ShopPrincipal) authentication.getPrincipal()).id()),
        csrf.getToken());
  }

  /** 注册成功后直接登录。 */
  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public UserView register(
      @Valid @RequestBody Register body, HttpServletRequest request, HttpServletResponse response) {
    if (passwordBytes(body.password()) > MAX_PASSWORD_BYTES) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码最多为72个UTF-8字节");
    }
    try {
      users.insert(
          body.username(),
          body.displayName().trim(),
          body.email(),
          passwords.encode(body.password()));
    } catch (DuplicateKeyException error) {
      // 用户名和邮箱都建有唯一索引：任一重复都会走到这里。
      throw new ResponseStatusException(HttpStatus.CONFLICT, "用户名或邮箱已被使用");
    }
    UserRepository.Credential user = users.credential(body.username());
    signIn(user, request, response);
    log.info("新用户注册并登录：{}（用户编号 {}）", user.username(), user.id());
    return users.find(user.id());
  }

  /** 登录失败统一返回“用户名或密码错误”，不透露账号是否存在。 */
  @PostMapping("/login")
  public UserView login(
      @Valid @RequestBody Login body, HttpServletRequest request, HttpServletResponse response) {
    if (passwordBytes(body.password()) > MAX_PASSWORD_BYTES) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码过长，请减少汉字或特殊字符数量");
    }
    UserRepository.Credential user = users.credential(body.username());
    // 账号不存在时也要做一次比对，见 DUMMY_HASH 的说明。
    String hash = user == null ? DUMMY_HASH : user.passwordHash();
    boolean valid = passwords.matches(body.password(), hash);
    if (user == null || !valid) {
      // 具体原因只写入服务端日志；返回给浏览器的原因不区分两种情况。
      log.warn("登录失败：{}，{}", body.username(), user == null ? "账号不存在" : "密码错误");
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
    }
    signIn(user, request, response);
    log.info("用户登录成功：{}（用户编号 {}）", user.username(), user.id());
    return users.find(user.id());
  }

  /** 把登录身份写入 Session，并写入 Spring Security 的安全上下文。 */
  private void signIn(
      UserRepository.Credential user, HttpServletRequest request, HttpServletResponse response) {
    request.getSession(true);
    // 更换会话编号：登录前拿到旧会话编号的人，不能借此冒用登录后的会话。
    request.changeSessionId();
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated(
            new ShopPrincipal(user.id(), user.username(), user.role()),
            null,
            List.of(new SimpleGrantedAuthority("ROLE_" + user.role()))));
    SecurityContextHolder.setContext(context);
    contexts.saveContext(context, request, response);
  }

  /** 一个汉字占 3 个 UTF-8 字节，所以按字节而不是按字符数限制长度。 */
  private static int passwordBytes(String password) {
    return password.getBytes(StandardCharsets.UTF_8).length;
  }
}
