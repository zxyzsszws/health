package com.asher.haiwu.client.dto;

import lombok.Data;

/**
 * 个人中心的订单计数（API接口文档.md §5.4 #6，`user → shop` 只读链路）。
 *
 * <p>字段与对外 §4.2.9 的 {@code OrderStatusCountVO} **不同名也不同集**：这里按契约 §5.4 的
 * `OrderCountVO` 口径，用 `total` 而非 `all`、且**不含 `closed`**——个人中心只关心「有几单待办」，
 * 已关闭的单不计入任何 tab 角标。两者不要互相复用，语义不同。
 *
 * <p>四项状态计数是 int（§1.4：计数类字段必须用 int，避免被 `Long` 序列化器转成字符串）。
 */
@Data
public class OrderCountVO {

    /** 全部订单数（对外的 `all`） */
    private Integer total;
    private Integer pendingPay;
    private Integer pendingShip;
    private Integer pendingRecv;
    private Integer completed;
}