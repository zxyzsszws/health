package com.asher.haiwu.shop.vo;

import lombok.Data;

/**
 * 预览里的收货地址（API接口文档.md §4.2.6）。
 *
 * <p>{@code phone} 这里是**明文**——预览页是编辑回填场景，与 {@code GET /user/address} 同一口径
 * （§1.10 例外）；订单详情的收件人手机号则必须脱敏。
 */
@Data
public class AddressPreviewVO {

    private Long id;
    private String receiver;
    private String phone;
    private String regionFullName;
    private String detail;
    private String addressTag;
}
