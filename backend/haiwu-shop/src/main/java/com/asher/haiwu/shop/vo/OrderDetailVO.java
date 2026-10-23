package com.asher.haiwu.shop.vo;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 订单详情（API接口文档.md §4.2.10）：卡片公共块 + 收货/项/时间轴/物流/支付/发票/取消等块。
 *
 * <p>{@code receiver.phone} **必须脱敏**（{@code 138****6620}），脱敏在服务端做，不靠前端遮蔽
 * （§1.10）。{@code parentOrderNo} v1.5 恒 null（一单一店）。
 *
 * <p>{@code items} 在这里重新声明为 {@link OrderDetailItemVO}：父类没有 {@code items} 字段，
 * 因此不存在字段覆盖（原因见 {@link OrderCardVO} 注释）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OrderDetailVO extends OrderCardVO {

    private ReceiverVO receiver;
    private List<OrderDetailItemVO> items;
    private List<TimelineNodeVO> timeline;
    private ExpressVO express;
    private PaymentInfoVO payment;
    private InvoiceVO invoice;
    private String cancelType;
    private String cancelReason;
    private String deliveryType;
    private String deliverySlot;
    private String remark;
    private Integer usedPoints;
    private String parentOrderNo;
    private LocalDateTime paidAt;
    private LocalDateTime shippedAt;
    private LocalDateTime receivedAt;
    private LocalDateTime completedAt;
    private LocalDateTime closedAt;
}
