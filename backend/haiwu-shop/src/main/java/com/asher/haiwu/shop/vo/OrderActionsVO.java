package com.asher.haiwu.shop.vo;

import lombok.Data;

/**
 * 订单可用动作（API接口文档.md §4.2.8）：服务端按状态机算，前端只读。
 *
 * <p>{@code canRefund} **恒 false**——售后未开通（{@code 8201}）。
 */
@Data
public class OrderActionsVO {

    private Boolean canPay;
    private Boolean canCancel;
    private Boolean canConfirm;
    private Boolean canRemindShip;
    private Boolean canRefund;
}
