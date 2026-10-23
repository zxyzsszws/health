package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/**
 * 订单详情项（API接口文档.md §4.2.10），在卡片行基础上补齐两个小计与快照 ID。
 *
 * <p>{@code subtotal = price × quantity}（原价小计），{@code payAmount = unitPrice × quantity −
 * discountAmount}（成交小计），语义不同不要混用（§1.5）。
 */
@Data
public class OrderDetailItemVO {

    private Long productId;
    private Long skuId;
    private String skuCode;
    private String name;
    private String specText;
    private Long categoryId;
    private BigDecimal price;
    private BigDecimal unitPrice;
    private Integer quantity;
    private BigDecimal subtotal;
    private BigDecimal discountAmount;
    private BigDecimal payAmount;
    private BigDecimal refundedAmount;
    private Long coverFileId;
    private String imageAlt;
}
