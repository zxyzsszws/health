package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 成长值发放请求（API接口文档.md §5.3 #1）。成长值只增不减，{@code growth} 必须 ≥ 0。
 *
 * <p>幂等键：Redis {@code growth:grant:{bizType}:{bizId}}，命中即返回 {@code changed=false}，
 * 调用方无需自己防重。
 *
 * <p>R15 已由产品确认（2026-10-23）：**1 元 = 1 成长值**，与积分的 1 元 = 100 分不同基数。
 * 唯一调用点是 shop 的确认收货（§4.2.13），`growth = floor(payAmount)`、`bizId = orderNo`。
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