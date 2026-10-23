package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/** 订单卡片里的商品行，全部来自 {@code ORDER_ITEM} 快照列（API接口文档.md §4.2.8）。 */
@Data
public class OrderCardItemVO {

    private Long skuId;
    private String name;
    private String specText;
    private BigDecimal unitPrice;
    private Integer quantity;
    private Long coverFileId;
    private String imageAlt;
}
