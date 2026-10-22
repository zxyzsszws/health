package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 下单前置校验结果（API接口文档.md §5.3 #1 调用矩阵）。
 *
 * <p>{@code available = status == 1 && deleted_at IS NULL}；下单命中 {@code false} → shop 侧转 {@code 1102}。
 */
@Data
public class UserAvailabilityVO {

    private Long userId;
    private Boolean available;
    private Integer status;
    private Boolean deleted;
}