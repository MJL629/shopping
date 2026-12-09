// AI 辅助实现（Codex、ZCode）。管理员新增或修改商品时提交的资料。
package cn.shiguang.shop.product;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** 商品录入表单。imageUrl 只能是本站已有图片，或通过上传接口生成的路径。 */
public record ProductRequest(
    @NotBlank(message = "请填写商品名称") @Size(max = 100, message = "商品名称不能超过100个字") String name,
    @NotBlank(message = "请选择商品分类") @Size(max = 40, message = "分类名称不能超过40个字") String category,
    @NotNull(message = "请填写价格")
        @DecimalMin(value = "0.01", message = "价格最低为0.01元")
        @DecimalMax(value = "999999.99", message = "价格不能超过999999.99元")
        BigDecimal price,
    @Min(value = 0, message = "库存不能小于0") @Max(value = 1000000, message = "库存不能超过1000000") int stock,
    @NotBlank(message = "请选择商品图片") @Size(max = 255, message = "图片地址过长") String imageUrl,
    @NotNull(message = "请填写一句话卖点") @Size(max = 100, message = "卖点不能超过100个字") String tagline,
    @NotNull(message = "请填写商品描述") @Size(max = 2000, message = "描述不能超过2000个字") String description,
    boolean active) {}
