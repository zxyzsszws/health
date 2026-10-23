package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 改数量（API接口文档.md §4.2.5），范围校验同 {@link CartAddRequest}。 */
@Data
public class CartQuantityRequest {

    @NotNull(message = "quantity 必填")
    @Min(value = 1, message = "数量需在 1–999 之间")
    private Integer quantity;
}
