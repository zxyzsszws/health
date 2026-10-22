package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 积分变动请求（API接口文档.md §5.3 #1）。{@code points} 正数发放、负数扣减。
 *
 * <p>幂等键：Redis {@code points:change:{bizType}:{bizId}}，{@code SET NX EX 604800}（7 天，§5.5）。
 * 命中已存在的键 → 返回当前余额且 {@code changed=false}，不重复加减。
 *
 * <p>P5 换轨时本对象的字段形状即 MQ 消息体形状，契约不变（§5.5 第 3 条）。
 */
@Data
public class PointsChangeRequest {

    private Long userId;
    /** 正数发放、负数扣减 */
    private Integer points;
    /** 白名单 order_deduct / order_refund / order_reward / admin_adjust */
    private String bizType;
    /** 业务唯一键，下单场景为 orderNo */
    private String bizId;
    private String remark;
}