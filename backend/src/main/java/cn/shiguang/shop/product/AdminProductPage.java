// AI 辅助实现（Codex、ZCode）。后台商品分页结果。
package cn.shiguang.shop.product;

import java.util.List;

/** 一页后台商品数据：当前页的商品、符合条件的总数、页码与每页条数。 */
public record AdminProductPage(List<AdminProductView> items, long total, int page, int size) {}
