package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 店铺 VO（API接口文档.md §4.2.4）。{@code followerCount} 恒 0——v1.5 无 {@code USER_FOLLOW} 表。
 */
@Data
public class ShopVO {

    private Long id;
    private String shopNo;
    private String shopName;
    private String displayName;
    private String brandName;
    private String shopType;
    private String tagline;
    private String place;
    private Integer sinceYear;
    private Integer followerCount;
    private BigDecimal positiveRate;
    private Integer shipHours;
    private Long mainImageFileId;
    private List<LabelValueVO> qualifications;
    private List<String> notices;
    private String status;
}
