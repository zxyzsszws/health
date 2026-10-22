package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 积分与成长值余额（API接口文档.md §5.3）。{@code changed=false} 表示命中幂等键、本次未改动——
 * 调用方据此区分「重复投递」与「真实变动」。
 */
@Data
public class PointBalanceVO {

    private Long userId;
    private Integer points;
    private Integer growthValue;
    private Boolean changed;
}