package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 订单详情里的支付块（API接口文档.md §4.2.10）。
 *
 * <p>{@code channelPayload} 物理上不存在于本 VO——排障原文不外泄（§1.10）。
 */
@Data
public class PaymentInfoVO {

    private String payNo;
    private String payType;
    private Integer installmentTerms;
    private String status;
    private BigDecimal amount;
    private BigDecimal paidAmount;
    private BigDecimal refundAmount;
    private String channelTradeNo;
    private LocalDateTime paidAt;
}
