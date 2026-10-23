package com.asher.haiwu.shop.vo;

import lombok.Data;

/** 订单状态计数（API接口文档.md §4.2.9），订单页 tab 角标用。 */
@Data
public class OrderStatusCountVO {

    private Integer all;
    private Integer pendingPay;
    private Integer pendingShip;
    private Integer pendingRecv;
    private Integer completed;
    private Integer closed;
}
