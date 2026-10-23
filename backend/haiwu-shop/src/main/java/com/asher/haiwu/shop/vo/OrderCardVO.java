package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 订单卡片公共块（API接口文档.md §4.2.8 / §4.2.10）。
 *
 * <p><b>为什么不在这里放 {@code items}</b>：列表项是 {@link OrderCardItemVO}，详情项是
 * {@link OrderDetailItemVO}（多 6 个快照列）。Java 不允许字段协变，硬把 {@code items} 放基类会让
 * Lombok 生成两个签名冲突的 {@code getItems()}，编译直接失败。所以基类只留公共标量，由
 * {@link OrderCardListVO} 与 {@link OrderDetailVO} 各自声明自己的 {@code items} 类型。
 *
 * <p>{@code actions} 由服务端按状态机算，前端不要再自己 {@code if status===} 猜。
 * {@code shopName} 取自 {@code SHOP.display_name}——{@code ORDER_MAIN} 没有店铺名快照列，
 * v1.5 只有一家店，按 {@code shop_id} 实时取名即可。
 */
@Data
public class OrderCardVO {

    private Long id;
    private String orderNo;
    private String status;
    private Long shopId;
    private String shopName;
    private Integer itemKinds;
    private Integer totalQuantity;
    private BigDecimal goodsAmount;
    private BigDecimal discountAmount;
    private BigDecimal pointDeductAmount;
    private BigDecimal freightAmount;
    private BigDecimal payAmount;
    private LocalDateTime createdAt;
    private LocalDateTime payDeadlineAt;
    private OrderActionsVO actions;
}
