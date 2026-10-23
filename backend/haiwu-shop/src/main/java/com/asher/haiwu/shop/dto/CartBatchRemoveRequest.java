package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

/** 批量删除（API接口文档.md §4.2.5），清空选中用。 */
@Data
public class CartBatchRemoveRequest {

    @NotEmpty(message = "skuIds 不能为空")
    private List<Long> skuIds;
}
