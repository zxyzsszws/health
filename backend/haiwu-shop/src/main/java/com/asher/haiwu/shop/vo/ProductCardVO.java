package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 商品卡片 VO（API接口文档.md §4.2.1），列表、推荐、店内商品、详情页共用。
 *
 * <p>{@code skuCode} 是**该商品最低价 SKU 的编码**（R12 前端本地素材映射 key），不是商品主键。
 * {@code tall} 不返回——那是前端瀑布流布局标记，DB 无此列。
 */
@Data
public class ProductCardVO {

    private Long id;
    /** 最低价 SKU 的主键——列表页「加入购物车」直接用它，省一次详情请求（§4.2.1） */
    private Long skuId;
    private String skuCode;
    private String name;
    private String subtitle;
    private String categoryName;
    private String brandName;
    private Long shopId;
    private BigDecimal price;
    private BigDecimal listPrice;
    private Integer stock;
    private Integer soldCount;
    private BigDecimal rating;
    private BigDecimal positiveRate;
    private Integer reviewCount;
    private List<String> tagNames;
    private Long mainImageFileId;
    private String mainImageUrl;
    private String imageAlt;
    private Boolean freeShipping;
    private Integer shipHours;
}
