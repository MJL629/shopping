// AI 辅助实现（Codex、ZCode）。后台商品列表使用的数据结构。
package cn.shiguang.shop.product;

import java.math.BigDecimal;

/**
 * 后台商品列表中的一行。
 *
 * @param active 是否在售；下架只是停止展示，记录本身保留
 */
public record AdminProductView(
    long id,
    String name,
    String category,
    BigDecimal price,
    int stock,
    String imageUrl,
    String tagline,
    String description,
    boolean active,
    String brand,
    String sourceType,
    String sourceUrl) {}
