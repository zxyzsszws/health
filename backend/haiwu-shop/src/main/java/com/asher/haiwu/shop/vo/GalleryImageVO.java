package com.asher.haiwu.shop.vo;

import lombok.Data;

/** 图集项，源 {@code PRODUCT.gallery_json}（API接口文档.md §4.2.3）。 */
@Data
public class GalleryImageVO {

    private Long fileId;
    private String url;
    private String alt;
    private String imageType;
    private Integer width;
    private Integer height;
    private Integer sortOrder;
}
