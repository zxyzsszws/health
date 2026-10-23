package com.asher.haiwu.shop.vo;

import lombok.Data;

/** 预览失效行：{@code reason ∈ {off_sale, out_of_stock}}（API接口文档.md §4.2.6）。 */
@Data
public class InvalidItemVO {

    private Long skuId;
    private String reason;
}
