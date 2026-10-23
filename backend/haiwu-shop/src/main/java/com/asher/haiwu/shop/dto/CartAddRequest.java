package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 加购（API接口文档.md §4.2.5）：{@code uk_user_sku} upsert，重复加购按数量累加。
 *
 * <p>数量上限依赖 SKU 实时库存（{@code 1–min(stock,999)}），注解只能挡非正数，真正的范围校验在
 * appservice（{@code 2008}）——库存是运行时数据，注解做不到。
 */
@Data
public class CartAddRequest {

    @NotNull(message = "skuId 必填")
    private Long skuId;

    @NotNull(message = "quantity 必填")
    @Min(value = 1, message = "数量需在 1–999 之间")
    private Integer quantity;
}
