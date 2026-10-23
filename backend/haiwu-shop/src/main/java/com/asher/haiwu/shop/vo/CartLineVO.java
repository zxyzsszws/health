package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/**
 * 购物车行（API接口文档.md §4.2.5）：{@code CART_ITEM} 只存 skuId/quantity/checked，
 * 其余字段实时取商品表。
 *
 * <p>{@code priceDropAmount = addedPrice − price}（正数表示降价），前端直接用它，不要再自己减。
 * {@code productStatus}/{@code skuStatus} 任一为 {@code off_sale} 时 {@code checked} 强制 false。
 */
@Data
public class CartLineVO {

    private Long skuId;
    private Long productId;
    private String skuCode;
    private String name;
    private String specText;
    private BigDecimal price;
    private BigDecimal addedPrice;
    private BigDecimal priceDropAmount;
    private Integer quantity;
    private Integer stock;
    private Boolean checked;
    private String productStatus;
    private String skuStatus;
    private Long mainImageFileId;
    private String imageAlt;
    private Boolean freeShipping;
}
