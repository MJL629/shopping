// AI 辅助实现（ZCode）。
package cn.shiguang.shop;

/**
 * 把用户输入的关键字转换成 LIKE 的“包含”匹配模式。
 *
 * <p>关键字里的 % 和 _ 在 LIKE 中是通配符，直接拼接会让“%”匹配全部数据。这里把它们转义成字面量， 需要配合 SQL 中的 {@code ESCAPE '!'}
 * 使用；参数本身始终通过命名参数绑定，不会拼进 SQL。
 */
public final class LikePattern {
  private LikePattern() {}

  /** 生成匹配模式，例如“笔记本”变为“%笔记本%”，“50%”变为“%50!%%”。 */
  public static String contains(String keyword) {
    return "%" + keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
  }
}
