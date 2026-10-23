package com.asher.haiwu.shop.vo;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/**
 * 商品分类树节点（API接口文档.md §3.3）。
 *
 * <p>两级：一级带 {@code children}，二级的 {@code children} 恒为 {@code null}（不返回空数组，
 * 前端按需判断）。层级只由 {@code parent_id} 决定，**接口不做 id 编号段校验**。
 */
@Data
public class CategoryNodeVO {

    private Long id;
    private String name;
    private String icon;
    private Integer level;
    private Boolean isHot;
    private Integer sortOrder;
    private Integer productCount;
    private List<CategoryNodeVO> children = new ArrayList<>();
}
