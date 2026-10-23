package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import lombok.Data;

/** 配送选项（API接口文档.md §4.2.6），v1.5 由 {@code SYS_CONFIG} 常量推导，无 {@code DELIVERY_OPTION} 表。 */
@Data
public class DeliveryOptionVO {

    private String type;
    private String label;
    private BigDecimal extraFee;
    private String note;
}
