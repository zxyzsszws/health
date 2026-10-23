package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;

/** 图文详情区块 {@code {title,paras[]}}，源 {@code PRODUCT.detail_blocks}。 */
@Data
public class DetailBlockVO {

    private String title;
    private List<String> paras;
}
