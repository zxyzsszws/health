package com.asher.haiwu.shop.vo;

import lombok.Data;

/**
 * 评价印象词 {@code {name,count,sentiment}}，源 {@code PRODUCT.review_tags_json}。
 * 评价明细未开通（{@code 8208}），这里只有运营预置的聚合词（API接口文档.md §4.2.3）。
 */
@Data
public class ReviewTagVO {

    private String name;
    private Integer count;
    private String sentiment;
}
