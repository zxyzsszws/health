package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 档案存在性（API接口文档.md §5.4 #2）。ai 建 {@code TONGUE_RECORD} 时用它把 {@code userId}
 * 换成 {@code health_profile_id}——该列 NOT NULL，而 ai 库与 health 库跨 schema，只能经此解析。
 *
 * <p>只返回**有档案**的用户；无档案的 userId 不出现在列表里（调用方据此判空，不要靠 {@code null} 元素）。
 */
@Data
public class ProfileExistenceVO {

    private Long userId;
    private Long profileId;
    /** {@code active}/{@code merged}/{@code archived}；非 active 时 ai 侧仍可建档，只是方案不生效 */
    private String status;
}
