package com.asher.haiwu.shop.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** 修改备注（API接口文档.md §4.2.11）：≤60 字，超长 {@code 2109}（注解与 appservice 双挡）。 */
@Data
public class OrderRemarkRequest {

    @Size(max = 60, message = "备注最多 60 字")
    private String remark;
}
