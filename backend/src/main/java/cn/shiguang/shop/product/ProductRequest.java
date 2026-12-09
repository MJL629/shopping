// AI 辅助实现（Codex、ZCode）。管理员新增或修改商品时提交的资料。
package cn.shiguang.shop.product;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

/** 商品录入表单。imageUrl 只能是本站已有图片，或通过上传接口生成的路径。 */
public record ProductRequest(
    @NotBlank @Size(max = 100) String name,
    @NotBlank @Size(max = 40) String category,
    @NotNull @DecimalMin("0.01") @DecimalMax("999999.99") BigDecimal price,
    @Min(0) @Max(1000000) int stock,
    @NotBlank @Size(max = 255) String imageUrl,
    @NotNull @Size(max = 100) String tagline,
    @NotNull @Size(max = 2000) String description,
    boolean active) {}
