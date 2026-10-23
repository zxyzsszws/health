package com.asher.haiwu.shop.support;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 金额计算（API接口文档.md §1.5）。购物车汇总与结算预览共用同一套公式，**服务端是唯一权威**。
 *
 * <p>恒等式：{@code payAmount = goodsAmount − discountAmount − pointDeductAmount + freightAmount}。
 * v1.5 {@code discountAmount} 恒 {@code 0.00}（无券表）。
 *
 * <p>尾差规则「分摊到最后一行」在 {@code OrderAppService} 里处理——那是唯一会拆分
 * {@code ORDER_ITEM} 的地方，本类只算整单。
 */
public final class AmountSupport {

    /** 金额统一 scale 2，与 {@code decimal(12,2)} 一致；四舍五入。 */
    public static final int SCALE = 2;

    private AmountSupport() {
    }

    /** {@code 0.00}，用于 {@code discountAmount} 等恒定值。 */
    public static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /** 规整为两位小数；null 视为 0。 */
    public static BigDecimal money(BigDecimal value) {
        return value == null ? zero() : value.setScale(SCALE, RoundingMode.HALF_UP);
    }

    /** {@code price × quantity}，规整两位。 */
    public static BigDecimal multiply(BigDecimal price, int quantity) {
        return money(money(price).multiply(BigDecimal.valueOf(quantity)));
    }

    /**
     * 运费：整单口径。
     *
     * <ul>
     *   <li>{@code goodsAmount − discountAmount ≥ 199} → 免运费；否则 {@code 8}。</li>
     *   <li>{@code deliveryType='morning'} 在上述基础上加收 {@code 12}。</li>
     *   <li>{@code pickup} 自提无运费，也不参与门槛判断（到店自提本来就不该收配送费）。</li>
     * </ul>
     *
     * <p>{@code PRODUCT.free_shipping=1} 的单品**不参与门槛计算**（§1.5，整单口径简化）。
     */
    public static BigDecimal freight(BigDecimal goodsAmount, BigDecimal discountAmount, String deliveryType) {
        if (ShopConfigSupport.DELIVERY_PICKUP.equals(deliveryType)) {
            return zero();
        }
        BigDecimal net = money(goodsAmount).subtract(money(discountAmount));
        BigDecimal base = net.compareTo(ShopConfigSupport.FREE_SHIPPING_THRESHOLD) >= 0
            ? zero()
            : ShopConfigSupport.BASE_FREIGHT_AMOUNT;
        if (ShopConfigSupport.DELIVERY_MORNING.equals(deliveryType)) {
            base = base.add(ShopConfigSupport.DELIVERY_MORNING_EXTRA_FEE);
        }
        return money(base);
    }

    /** 距包邮门槛还差多少；已达标返回 {@code 0.00}（前端「再买 ¥N 包邮」直接用）。 */
    public static BigDecimal thresholdGap(BigDecimal goodsAmount, BigDecimal discountAmount) {
        BigDecimal net = money(goodsAmount).subtract(money(discountAmount));
        BigDecimal gap = ShopConfigSupport.FREE_SHIPPING_THRESHOLD.subtract(net);
        return gap.signum() <= 0 ? zero() : money(gap);
    }

    /** 整单恒等式。 */
    public static BigDecimal payAmount(BigDecimal goodsAmount, BigDecimal discountAmount,
        BigDecimal pointDeductAmount, BigDecimal freightAmount) {
        return money(money(goodsAmount)
            .subtract(money(discountAmount))
            .subtract(money(pointDeductAmount))
            .add(money(freightAmount)));
    }

    /**
     * 积分抵扣金额：{@code usedPoints / pointsPerYuan}，上限 {@code 2.00}。
     *
     * <p>{@code usedPoints} 必须是 100 的整数倍（1 元 = 100 分），否则除不尽会产生分位以下的
     * 残值；这里按 {@code HALF_UP} 规整后仍然封顶，调用方负责拒绝非整倍数的入参。
     */
    public static BigDecimal pointDeductAmount(int usedPoints) {
        if (usedPoints <= 0) {
            return zero();
        }
        BigDecimal amount = BigDecimal.valueOf(usedPoints)
            .divide(BigDecimal.valueOf(ShopConfigSupport.POINTS_PER_YUAN), SCALE, RoundingMode.HALF_UP);
        return amount.compareTo(ShopConfigSupport.POINTS_DEDUCT_MAX_AMOUNT) > 0
            ? money(ShopConfigSupport.POINTS_DEDUCT_MAX_AMOUNT)
            : amount;
    }
}
