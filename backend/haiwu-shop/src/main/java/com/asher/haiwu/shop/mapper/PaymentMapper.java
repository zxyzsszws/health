package com.asher.haiwu.shop.mapper;

import com.asher.haiwu.shop.entity.Payment;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * PAYMENT 的数据访问接口。
 *
 * <p>回调幂等（§4.2.12）靠两条一起守：{@code uk_out_trade_no} 防重复投递，状态机 CAS 防并发。
 * 已 {@code success} 的记录**不再改写**——重复回调直接返回当前状态，不重复记账。
 */
@Mapper
public interface PaymentMapper extends BaseMapper<Payment> {

    @Select("SELECT * FROM PAYMENT WHERE order_id = #{orderId}")
    Payment selectByOrderId(@Param("orderId") Long orderId);

    /** 回调入口：{@code uk_out_trade_no} 是幂等键，按它反查比按订单号更贴近渠道报文。 */
    @Select("SELECT * FROM PAYMENT WHERE out_trade_no = #{outTradeNo}")
    Payment selectByOutTradeNo(@Param("outTradeNo") String outTradeNo);

    /**
     * 回调置成功：只从 {@code pending} 推进。
     *
     * <p>影响 0 行有两种可能——已被别的回调推进过（幂等命中），或记录被关单置为 {@code closed}。
     * 调用方需回查状态再决定返回成功还是拒绝，不能一律当失败。
     */
    @Update("""
        UPDATE PAYMENT
        SET status = 'success', paid_at = #{paidAt}, paid_amount = #{amount},
            channel_trade_no = #{channelTradeNo}, notify_at = #{notifyAt},
            channel_payload = #{payload}
        WHERE id = #{id} AND status = 'pending'
        """)
    int markSuccess(@Param("id") Long id, @Param("paidAt") LocalDateTime paidAt,
        @Param("amount") BigDecimal amount, @Param("channelTradeNo") String channelTradeNo,
        @Param("notifyAt") LocalDateTime notifyAt, @Param("payload") String payload);

    /** 渠道回报失败：只从 {@code pending} 推进，订单仍停在 {@code pending_pay} 等用户重试。 */
    @Update("""
        UPDATE PAYMENT
        SET status = 'failed', channel_trade_no = #{channelTradeNo}, notify_at = #{notifyAt},
            channel_payload = #{payload}
        WHERE id = #{id} AND status = 'pending'
        """)
    int markFailed(@Param("id") Long id, @Param("channelTradeNo") String channelTradeNo,
        @Param("notifyAt") LocalDateTime notifyAt, @Param("payload") String payload);

    /** 关单时把待支付记录置 {@code closed}；已成功的记录不动（退款走另一条路径）。 */
    @Update("UPDATE PAYMENT SET status = 'closed' WHERE order_id = #{orderId} AND status = 'pending'")
    int closePending(@Param("orderId") Long orderId);
}
