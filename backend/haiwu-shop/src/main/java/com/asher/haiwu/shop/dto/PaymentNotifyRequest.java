package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.Data;

/**
 * 支付渠道回调（API接口文档.md §4.2.12）。
 *
 * <p>v1.5 只有 mock 渠道、**不验签**（真实渠道验签是 {@code 8215} 后期能力），所以报文由本系统
 * 自己定义。真实渠道接入时本 DTO 换成渠道报文 + 验签适配层，**对外语义不变**：
 * 幂等键 {@code outTradeNo}、金额与 {@code PAYMENT.amount} 不符即拒绝且不改状态。
 *
 * <p>{@code status} 只接受 {@code success} / {@code failed}：v1.5 的 mock 回调只模拟终态，
 * 中间态（pending）由 prepay 直接落库，不存在回调里改。
 */
@Data
public class PaymentNotifyRequest {

    /** 商户订单号，即 {@code PAYMENT.out_trade_no}，回调幂等键（{@code uk_out_trade_no}） */
    @NotBlank(message = "outTradeNo 必填")
    private String outTradeNo;

    /** 第三方流水号 */
    private String channelTradeNo;

    /** 渠道回报金额，必须与 {@code PAYMENT.amount} 一致，否则 {@code 2105} 且不改状态 */
    @NotNull(message = "amount 必填")
    private BigDecimal amount;

    /** {@code success} / {@code failed} */
    @NotBlank(message = "status 必填")
    private String status;

    /** 渠道回调原文，仅排障用，落 {@code PAYMENT.channel_payload}，不外泄 */
    private String payload;
}
