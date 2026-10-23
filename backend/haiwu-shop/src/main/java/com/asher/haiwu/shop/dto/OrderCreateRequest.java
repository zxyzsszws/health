package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 下单（API接口文档.md §4.2.7）：在预览参数之上增加幂等键、金额校验与发票字段。
 *
 * <p>{@code clientToken} 是前端 UUID（36 字符），服务端 Redis {@code SETNX} 占位 10 分钟；
 * 重复提交返回**首次结果**而不是报错（§1.11）。{@code expectedPayAmount} 与重算结果不符即
 * {@code 2009}，{@code data} 带最新 preview。
 *
 * <p>发票字段的「company 必须两填」是跨字段规则，注解做不到，在 appservice 判 {@code 2107}。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrderCreateRequest extends OrderPreviewRequest {

    @NotBlank(message = "clientToken 必填")
    @Size(min = 36, max = 36, message = "clientToken 需为 36 位 UUID")
    private String clientToken;

    @NotBlank(message = "expectedPayAmount 必填")
    private String expectedPayAmount;

    @Size(max = 60, message = "备注最多 60 字")
    private String remark;

    @Pattern(regexp = "personal|company", message = "发票抬头类型非法")
    private String invoiceTitleType;

    @Size(max = 128, message = "发票抬头最多 128 字")
    private String invoiceTitle;

    @Size(max = 32, message = "税号最多 32 字")
    private String invoiceTaxNo;
}
