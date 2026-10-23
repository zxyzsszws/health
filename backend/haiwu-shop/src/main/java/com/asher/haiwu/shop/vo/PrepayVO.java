package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 发起支付的结果（API接口文档.md §4.2.12）。
 *
 * <p>v1.5 只有 mock 渠道，{@code channel.mock=true}；{@code hint} 直接告诉联调者下一步调
 * {@code mock-notify}。真实渠道接入是 {@code 8215} 后期能力，届时 {@code channel} 换成渠道参数。
 */
@Data
public class PrepayVO {

    private String payNo;
    private Long orderId;
    private BigDecimal amount;
    private String payType;
    private String status;
    private LocalDateTime expireAt;
    private MockChannelVO channel;
}
