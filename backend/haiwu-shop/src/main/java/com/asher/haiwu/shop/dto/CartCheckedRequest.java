package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 勾选单行 / 全选（API接口文档.md §4.2.5）。服务端持久化 {@code CART_ITEM.checked}。 */
@Data
public class CartCheckedRequest {

    @NotNull(message = "checked 必填")
    private Boolean checked;
}
