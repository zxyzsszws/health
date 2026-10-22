package com.asher.haiwu.user.vo;

import lombok.Data;

/**
 * 地区字典节点（§3.2）。字段集定死为
 * {@code { id, parentId, name, shortName, fullName, code, regionLevel, sortOrder }}——
 * {@code path}（"/1/2/3/" 祖先链）**不外泄**，它是查询实现细节；需要链路时用
 * {@code /region/{id}/chain} 返回节点数组。
 */
@Data
public class RegionVO {

    private Long id;
    private Long parentId;
    private String name;
    private String shortName;
    /** 空格分隔的上级名称拼接 */
    private String fullName;
    /** 国家行政区划代码，string 原样返回（§1.4 要点 2） */
    private String code;
    /** 1 省 2 市 3 区县 4 街道 */
    private Integer regionLevel;
    private Integer sortOrder;
}
