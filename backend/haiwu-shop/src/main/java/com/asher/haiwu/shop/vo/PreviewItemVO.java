package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/** 预览商品行。{@code subtotal = price × quantity}（原价小计，§1.5）。 */
@Data
public class PreviewItemVO {

    private Long skuId;
    private Long productId;
    private String name;
    private String specText;
    private BigDecimal price;
    private Integer quantity;
    private BigDecimal subtotal;
}
