package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 发起支付（API接口文档.md §4.2.12）。
 *
 * <p>{@code installmentTerms} 只有 {@code huabei} 有意义（DB CHECK 0–24）；v1.5 mock 渠道不校验
 * 渠道真实性，只记录意图。
 */
@Data
public class PrepayRequest {

    @NotNull(message = "orderId 必填")
    private Long orderId;

    @NotNull(message = "payType 必填")
    @Pattern(regexp = "wechat|alipay|huabei|balance", message = "支付方式非法")
    private String payType;

    @Min(value = 0, message = "分期期数需在 0–24 之间")
    @Max(value = 24, message = "分期期数需在 0–24 之间")
    private Integer installmentTerms;
}
