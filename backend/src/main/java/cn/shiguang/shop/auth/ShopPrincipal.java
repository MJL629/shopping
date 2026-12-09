// AI 辅助实现（Codex、ZCode）。保存在 Session 中的登录身份。
package cn.shiguang.shop.auth;

import java.io.Serializable;

/**
 * 当前登录的用户。控制器通过 @AuthenticationPrincipal 取得它，再按用户编号读写该用户自己的数据。
 *
 * @param role ADMIN 或 CUSTOMER；同时以“ROLE_角色名”的形式作为访问权限
 */
public record ShopPrincipal(long id, String username, String role) implements Serializable {}
