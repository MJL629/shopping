// AI 辅助实现（Codex、ZCode）。商品列表的分页返回结构。
package cn.shiguang.shop.product;

import java.util.List;

/**
 * 一页商品列表。
 *
 * @param total 符合条件的商品总数，用于计算页数
 */
public record ProductPage(List<Product> items, long total, int page, int size) {}
