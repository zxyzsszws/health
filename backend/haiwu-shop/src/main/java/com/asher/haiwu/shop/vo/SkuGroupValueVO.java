package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/**
 * 规格值。{@code name} 与 {@code ProductSkuVO.specPath} 里的段严格一一对应（格式 {@code 组名:值名}），
 * {@code stock}/{@code priceDelta} 仅作展示，权威值看 {@code skus[]}（API接口文档.md §4.2.3）。
 */
@Data
public class SkuGroupValueVO {

    private String name;
    private BigDecimal priceDelta;
    private Integer stock;
}
