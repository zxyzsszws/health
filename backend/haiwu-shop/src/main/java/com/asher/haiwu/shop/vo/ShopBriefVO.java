package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/** 商详内嵌的店铺摘要（API接口文档.md §4.2.3 {@code shop} 块）。 */
@Data
public class ShopBriefVO {

    private Long id;
    private String displayName;
    private String shopType;
    private BigDecimal positiveRate;
    private Integer shipHours;
    private Integer followerCount;
}
