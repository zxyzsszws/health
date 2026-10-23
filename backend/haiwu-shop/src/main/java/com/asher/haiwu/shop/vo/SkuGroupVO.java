package com.asher.haiwu.shop.vo;

import java.util.List;
import lombok.Data;

/** 规格目录组，源 {@code PRODUCT.spec_groups_json}，只供渲染（API接口文档.md §4.2.3）。 */
@Data
public class SkuGroupVO {

    private String name;
    private String hint;
    private List<SkuGroupValueVO> values;
}
