package com.asher.haiwu.shop.vo;

import lombok.Data;

/** 规格参数项 {@code {label,value}}，源 {@code PRODUCT.attributes}。 */
@Data
public class LabelValueVO {

    private String label;
    private String value;
}
