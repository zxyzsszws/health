package com.asher.haiwu.shop.vo;

import lombok.Data;

/** 订单收货人快照；{@code phone} 已脱敏（API接口文档.md §4.2.10 / §1.10）。 */
@Data
public class ReceiverVO {

    private String name;
    private String phone;
    private String regionText;
    private String detail;
}
