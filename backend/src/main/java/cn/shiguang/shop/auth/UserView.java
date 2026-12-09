// AI 辅助实现（Codex、ZCode）。返回给浏览器的账号公开信息；不含密码哈希。
package cn.shiguang.shop.auth;

/**
 * 账号的公开信息。
 *
 * @param role ADMIN（店长）或 CUSTOMER（顾客）
 */
public record UserView(long id, String username, String displayName, String email, String role) {}
