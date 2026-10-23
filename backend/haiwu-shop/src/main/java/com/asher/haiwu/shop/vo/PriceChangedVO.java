package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/**
 * 预览价格变动提示：{@code previousPrice} 来自购物车的 {@code addedPrice}，
 * {@code currentPrice} 是当前 SKU 价（§4.2.6 {@code priceChanged[]}）。
 */
@Data
public class PriceChangedVO {

    private Long skuId;
    private BigDecimal previousPrice;
    private BigDecimal currentPrice;
}
