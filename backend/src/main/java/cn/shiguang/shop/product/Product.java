// AI 辅助实现（Codex、ZCode）。返回给前台的商品信息。
package cn.shiguang.shop.product;

import java.math.BigDecimal;

/**
 * 前台展示的商品。
 *
 * @param tagline 一句话卖点
 * @param brand 品牌；未收录时为 null
 * @param sourceType 商品资料的来源类型：ORIGINAL（本站原创）、OPEN_LIBRARY（开放书目）或 MERCHANT_CATALOG（商家目录）
 * @param originalName 来源书目上的原名
 * @param galleryJson 商品图列表，JSON 数组字符串，由前端解析
 * @param specificationsJson 规格参数，同样是 JSON 字符串
 * @param sourcePrice 来源书目上的标价，仅供对照，不参与本站售价计算
 * @param sourceObservedAt 记录来源标价的日期
 * @param merchantName 商家名称
 */
public record Product(
    long id,
    String name,
    String category,
    BigDecimal price,
    int stock,
    String imageUrl,
    String tagline,
    String description,
    String brand,
    String sourceType,
    String sourceUrl,
    String originalName,
    String galleryJson,
    String specificationsJson,
    BigDecimal sourcePrice,
    String sourceCurrency,
    String sourceObservedAt,
    String merchantName) {}
