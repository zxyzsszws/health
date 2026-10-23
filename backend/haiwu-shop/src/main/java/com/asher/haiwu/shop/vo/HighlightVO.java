package com.asher.haiwu.shop.vo;

import lombok.Data;

/** 卖点区块 {@code {title,body}}，源 {@code PRODUCT.highlights}。 */
@Data
public class HighlightVO {

    private String title;
    private String body;
}
