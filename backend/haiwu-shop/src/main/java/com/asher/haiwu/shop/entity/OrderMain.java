package com.asher.haiwu.shop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 订单主表 — 表 ORDER_MAIN，schema haiwu_shop。
 */
@Data
@TableName("ORDER_MAIN")
public class OrderMain implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 订单主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 订单号，前缀 HW + 时间 + 6 位序列（§1.7，不能只靠时间保证唯一）
     */
    @TableField("order_no")
    private String orderNo;

    /**
     * 拆单父单号，多店铺拆单用
     */
    @TableField("parent_order_no")
    private String parentOrderNo;

    /**
     * 下单人
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 店铺（拆单后一单店铺一主单）
     */
    @TableField("shop_id")
    private Long shopId;

    /**
     * pending_pay/pending_ship/pending_recv/completed/closed（types/user.ts:1-6）
     */
    @TableField("status")
    private String status;

    /**
     * 商品总额（v1 total_amount 改名，语义明确）
     */
    @TableField("goods_amount")
    private BigDecimal goodsAmount;

    /**
     * 优惠合计；v1.5 无券与活动，本列恒为 0，升 v2 后变真实值
     */
    @TableField("discount_amount")
    private BigDecimal discountAmount;

    /**
     * 积分抵扣金额（Checkout.vue:119-122），v1.5 唯一真实优惠
     */
    @TableField("point_deduct_amount")
    private BigDecimal pointDeductAmount;

    /**
     * 使用积分数
     */
    @TableField("used_points")
    private Integer usedPoints;

    /**
     * 运费，由 SYS_CONFIG.free_shipping_threshold / base_freight_amount / delivery_morning_extra_fee 算出
     */
    @TableField("freight_amount")
    private BigDecimal freightAmount;

    /**
     * 应付金额 = goods_amount - discount_amount - point_deduct_amount + freight_amount
     */
    @TableField("pay_amount")
    private BigDecimal payAmount;

    /**
     * 已退金额；v1.5 无售后表，只由人工全额退款留痕
     */
    @TableField("refunded_amount")
    private BigDecimal refundedAmount;

    /**
     * express/morning/pickup（Checkout.vue:76-78）
     */
    @TableField("delivery_type")
    private String deliveryType;

    /**
     * 选定时段；v1.5 无 DELIVERY_OPTION 表，取值由服务层按常量校验
     */
    @TableField("delivery_slot")
    private String deliverySlot;

    /**
     * 收货人姓名快照
     */
    @TableField("receiver_name")
    private String receiverName;

    /**
     * 收货人电话快照
     */
    @TableField("receiver_phone")
    private String receiverPhone;

    /**
     * 地区文本快照（前端 addressSummary 的组成部分）
     */
    @TableField("receiver_region_text")
    private String receiverRegionText;

    /**
     * 详细地址快照
     */
    @TableField("receiver_detail")
    private String receiverDetail;

    /**
     * 来源地址 ID，逻辑引用 ADDRESS(id)（跨模块，仅溯源不参与展示）
     */
    @TableField("address_id")
    private Long addressId;

    /**
     * 买家备注，上限 60 字（Checkout.vue 校验），可改（OrderDetail.vue:50-63）
     */
    @TableField("remark")
    private String remark;

    /**
     * 订单节点整块 [{"nodeCode","nodeLabel","happenedAt","isDone","operatorType","sortOrder","remark"}]，代 ORDER_TIMELINE；nodeCode 取值沿用 v2 §1.8 十二值不得改动；同 nodeCode 幂等只更新不追加；前端 currentIdx 取 isDone=true 的最大 sortOrder；v2 拆表后此列删除
     */
    @TableField("timeline_json")
    private String timelineJson;

    /**
     * 物流公司，代 SHIPMENT.company；v1.5 一单一条发货信息
     */
    @TableField("express_company")
    private String expressCompany;

    /**
     * 运单号，代 SHIPMENT.express_no
     */
    @TableField("express_no")
    private String expressNo;

    /**
     * 物流状态 accepted/transporting/delivering/signed 等，前端可读文本，服务层校验
     */
    @TableField("express_state")
    private String expressState;

    /**
     * 预计送达时间可读文本，前端 express.eta
     */
    @TableField("express_eta")
    private String expressEta;

    /**
     * 物流轨迹整块 [{"time","label","city"}]，代 SHIPMENT_TRACE；v2 拆表后此列删除
     */
    @TableField("express_tracks_json")
    private String expressTracksJson;

    /**
     * 发票抬头类型 personal/company（Checkout.vue:82-83），代 INVOICE.title_type
     */
    @TableField("invoice_title_type")
    private String invoiceTitleType;

    /**
     * 发票抬头快照，代 INVOICE.title
     */
    @TableField("invoice_title")
    private String invoiceTitle;

    /**
     * 税号，代 INVOICE.tax_no；v1.5 只记录开票意图，不开票（返回 8201 类降级）
     */
    @TableField("invoice_tax_no")
    private String invoiceTaxNo;

    /**
     * 实际支付方式快照，冗余自 PAYMENT.pay_type
     */
    @TableField("pay_method")
    private String payMethod;

    /**
     * 支付截止时间，超时置 closed 并释放库存
     */
    @TableField("pay_deadline_at")
    private LocalDateTime payDeadlineAt;

    /**
     * 关闭原因类型 user/timeout/admin（UserOrders.vue:52-71）
     */
    @TableField("cancel_type")
    private String cancelType;

    /**
     * 关闭原因文本
     */
    @TableField("cancel_reason")
    private String cancelReason;

    /**
     * 下单时间（前端 createdAt）
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 支付时间
     */
    @TableField("paid_at")
    private LocalDateTime paidAt;

    /**
     * 发货时间
     */
    @TableField("shipped_at")
    private LocalDateTime shippedAt;

    /**
     * 确认收货时间
     */
    @TableField("received_at")
    private LocalDateTime receivedAt;

    /**
     * 交易完成时间
     */
    @TableField("completed_at")
    private LocalDateTime completedAt;

    /**
     * 关闭时间
     */
    @TableField("closed_at")
    private LocalDateTime closedAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

}
