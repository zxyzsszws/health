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
 * 支付记录表 — 表 PAYMENT，schema haiwu_shop。
 */
@Data
@TableName("PAYMENT")
public class Payment implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 所属订单，本期保留 1:1
     */
    @TableField("order_id")
    private Long orderId;

    /**
     * 支付流水号，服务端生成
     */
    @TableField("pay_no")
    private String payNo;

    /**
     * wechat/alipay/huabei/balance（v1 三值 + huabei，前端"花呗 3 期"）
     */
    @TableField("pay_type")
    private String payType;

    /**
     * 分期期数，0 表示不分期
     */
    @TableField("installment_terms")
    private Integer installmentTerms;

    /**
     * 应付金额
     */
    @TableField("amount")
    private BigDecimal amount;

    /**
     * 实付金额
     */
    @TableField("paid_amount")
    private BigDecimal paidAmount;

    /**
     * 累计已退
     */
    @TableField("refund_amount")
    private BigDecimal refundAmount;

    /**
     * pending/success/failed/closed/partially_refunded/refunded（§1.8）
     */
    @TableField("status")
    private String status;

    /**
     * 第三方流水号
     */
    @TableField("channel_trade_no")
    private String channelTradeNo;

    /**
     * 商户订单号，回调幂等键
     */
    @TableField("out_trade_no")
    private String outTradeNo;

    /**
     * 回调原文，仅排障用，整块读写不参与查询
     */
    @TableField("channel_payload")
    private String channelPayload;

    /**
     * 回调时间
     */
    @TableField("notify_at")
    private LocalDateTime notifyAt;

    /**
     * 支付失效时间
     */
    @TableField("expire_at")
    private LocalDateTime expireAt;

    /**
     * 支付成功时间
     */
    @TableField("paid_at")
    private LocalDateTime paidAt;

    /**
     * 全额退款时间
     */
    @TableField("refunded_at")
    private LocalDateTime refundedAt;

    /**
     * 创建时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

}
