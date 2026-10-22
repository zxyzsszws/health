package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 收货地址快照（API接口文档.md §5.3 #1）。订单落 {@code ORDER_MAIN.receiver_*} 不可变快照用。
 *
 * <p>{@code phone} 在内部接口返回**明文**（写快照用），对外接口仍脱敏（§1.10）。
 *
 * <p>{@code regionText} 取 {@code REGION.full_name}（空格分隔，如 {@code "浙江省 杭州市 西湖区"}），
 * 与 §3.2「地址快照 {@code receiver_region_text} 直接取它」一致。
 */
@Data
public class AddressSnapshotVO {

    private Long addressId;
    private String receiver;
    private String phone;
    private Long regionId;
    private String regionText;
    private String detail;
    private Boolean isDefault;
}