package com.asher.haiwu.user.dto;

import lombok.Data;

/**
 * 地址新增/修改请求体（§4.1.4）。
 *
 * <p>校验注解只做「必填 + 超长」这种 400；§4.1.4 写侧表里的业务码（1303 收货人、1304 手机号、
 * 1305 详址、1306 区划层级）全部在 appservice 层判定，因为 1306 要查 REGION 表。
 * {@code POST} 与 {@code PUT /{id}} 共用本 DTO。
 */
@Data
public class AddressSaveRequest {

    /** 1–20 字（服务层 1303；DB 是 varchar(64)） */
    private String receiver;

    /** ^1[3-9]\d{9}$（服务层 1304） */
    private String phone;

    /** 最末级行政区，必须存在且 regionLevel ≥ 3（服务层 1306） */
    private Long regionId;

    /** 5–255 字（服务层 1305） */
    private String detail;

    /** 可选，≤12（超长 400） */
    private String postcode;

    /** 可选，≤16，自由文本 */
    private String addressTag;

    /** boolean（R5） */
    private Boolean isDefault;
}
