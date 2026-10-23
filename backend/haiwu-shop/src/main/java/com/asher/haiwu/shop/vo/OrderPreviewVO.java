package com.asher.haiwu.shop.vo;

import java.math.BigDecimal;
import java.util.List;
import lombok.Data;

/**
 * 结算预览（API接口文档.md §4.2.6）★ 金额唯一权威。
 *
 * <p>预览**不锁库存、不写库**，纯计算；有效期靠下单时的重算比对（{@code 2009}）。
 * {@code payAmount} 只按有效行计算，失效行在 {@code invalid[]} 里逐行标注。
 */
@Data
public class OrderPreviewVO {

    private AddressPreviewVO address;
    private List<PreviewItemVO> items;
    private BigDecimal goodsAmount;
    private BigDecimal discountAmount;
    private PointDeductVO pointDeduct;
    private BigDecimal freightAmount;
    private BigDecimal payAmount;
    private Boolean freeShipping;
    private BigDecimal thresholdGap;
    private List<DeliveryOptionVO> deliveryOptions;
    /**
     * 可选配送时段（§4.2.6 补充）。取值即 {@code ShopConfigSupport.DELIVERY_SLOTS}——
     * 下单时 {@code deliverySlot} 按同一份白名单校验，前端必须回传这里下发的值。
     *
     * <p>P2 新增：在此之前三个时段写死在 {@code Checkout.vue}，等于前后端各维护一份白名单，
     * 任一侧改了另一个就 400。让服务端下发后，白名单只有一处定义。
     */
    private List<String> deliverySlots;
    private List<Object> coupons;
    private Boolean invoiceEnabled;
    private Integer payDeadlineMinutes;
    private List<PriceChangedVO> priceChanged;
    private List<InvalidItemVO> invalid;
}
