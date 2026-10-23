package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 购物车汇总（API接口文档.md §4.2.5）。金额公式与 §1.5 一致，只算 {@code checked=1} 的有效行。
 *
 * <p>{@code discountAmount} 恒 {@code "0.00"}、{@code applicableCoupons} 恒 {@code []}
 * （券能力未开通 {@code 8203}）。
 */
@Data
public class CartSummaryVO {

    private Integer count;
    private Integer selectedCount;
    private BigDecimal goodsAmount;
    private BigDecimal discountAmount;
    private BigDecimal pointDeductAmount;
    private BigDecimal freightAmount;
    private BigDecimal payAmount;
    private Boolean freeShipping;
    private BigDecimal thresholdGap;
    private Integer cartMaxLines;
    private Integer lowStockThreshold;
    private List<Object> applicableCoupons;
}
