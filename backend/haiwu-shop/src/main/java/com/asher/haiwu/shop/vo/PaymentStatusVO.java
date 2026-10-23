package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/** 支付状态轮询结果（API接口文档.md §4.2.12），{@code /order/success} 页用。 */
@Data
public class PaymentStatusVO {

    private String payNo;
    private String status;
    private LocalDateTime paidAt;
    private BigDecimal paidAmount;
    private String orderStatus;
}
