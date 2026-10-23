package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 模拟支付回调（API接口文档.md §4.2.12，仅 {@code haiwu.mock-pay.enabled=true} 时可用）。
 *
 * <p>只带订单号：金额、流水号、渠道都由服务端从 {@code PAYMENT} 读出来拼装，前端无从伪造——
 * 模拟支付不该成为「改金额」的入口。
 */
@Data
public class MockNotifyRequest {

    @NotNull(message = "orderId 必填")
    private Long orderId;
}
