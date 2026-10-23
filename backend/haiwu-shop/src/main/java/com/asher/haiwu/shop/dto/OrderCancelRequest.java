package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** 取消订单（API接口文档.md §4.2.11）：{@code reasonCode} 前端自定义码，{@code reasonText} 落 {@code cancel_reason}。 */
@Data
public class OrderCancelRequest {

    @Size(max = 32, message = "取消原因码最多 32 字")
    private String reasonCode;

    @Size(max = 255, message = "取消原因最多 255 字")
    private String reasonText;
}
