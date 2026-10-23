package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.Data;

/**
 * 结算预览（API接口文档.md §4.2.6）。
 *
 * <p>{@code source=cart} 结算所有勾选行；{@code source=direct} 用 {@code skuId}+{@code quantity}
 * （{@code skuIds} 是套组场景，v1.5 未开通，传了也只按 {@code skuId} 走）。
 *
 * <p>注解只挡格式；{@code deliveryType}/{@code deliverySlot} 白名单、{@code usedPoints} 门槛、
 * 库存与下架判定全部在 appservice，因为它们的依据是常量与实时库存（§1.7 要求接口层自带白名单）。
 */
@Data
public class OrderPreviewRequest {

    /** {@code cart} / {@code direct} */
    @NotBlank(message = "source 必填")
    private String source;

    private Long skuId;

    @Min(value = 1, message = "数量需在 1–999 之间")
    private Integer quantity;

    private List<Long> skuIds;

    private Long addressId;

    private String deliveryType;

    private String deliverySlot;

    private Integer usedPoints;
}
