package com.asher.haiwu.shop.vo;

import lombok.Data;

/**
 * 按体质选品，源 {@code PRODUCT.matching_json}。
 * {@code constitution} 取值受九体质常量约束，{@code score} 是 int（0–100），**不是 decimal**。
 */
@Data
public class ConstitutionMatchVO {

    private String constitution;
    private String line;
    private Integer score;
}
