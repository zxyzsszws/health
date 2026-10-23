package com.asher.haiwu.shop.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

/**
 * 登录后合并本地车（API接口文档.md §4.2.5）。
 *
 * <p>冲突按数量相加；合并结果受 50 行上限约束，超限返回 {@code 2006} 且**不写入任何行**——
 * 不做部分合并，避免用户误以为已同步。
 */
@Data
public class CartMergeRequest {

    @NotEmpty(message = "items 不能为空")
    @Valid
    private List<Item> items;

    @Data
    public static class Item {

        @NotNull(message = "skuId 必填")
        private Long skuId;

        @NotNull(message = "quantity 必填")
        @Min(value = 1, message = "数量需在 1–999 之间")
        private Integer quantity;
    }
}
