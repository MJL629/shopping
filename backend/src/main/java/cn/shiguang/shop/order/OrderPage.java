// AI 辅助实现（Codex、ZCode）。订单分页结果。
package cn.shiguang.shop.order;

import java.util.List;

/** 一页订单数据：当前页的订单、符合条件的总数、页码与每页条数。 */
public record OrderPage(List<OrderView> items, long total, int page, int size) {}
