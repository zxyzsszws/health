package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 成长值发放请求（API接口文档.md §5.3 #1）。成长值只增不减，{@code growth} 必须 ≥ 0。
 *
 * <p>幂等键：Redis {@code growth:grant:{bizType}:{bizId}}。
 *
 * <p>⚠ {@code bizType} 白名单当前只有 {@code order_receive}，且按 R15 裁决「1 元 = 1 点」的发放
 * 口径**需产品确认，确认前调用方不得调用本接口**。
 */
@Data
public class GrowthGrantRequest {

    private Long userId;
    /** 必须 ≥ 0 */
    private Integer growth;
    /** 白名单 order_receive */
    private String bizType;
    private String bizId;
}