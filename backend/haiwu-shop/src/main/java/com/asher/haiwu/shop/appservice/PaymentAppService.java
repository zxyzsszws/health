package com.asher.haiwu.shop.appservice;

import com.asher.haiwu.common.api.ErrorCode;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.shop.config.HaiwuShopProperties;
import com.asher.haiwu.shop.dto.PaymentNotifyRequest;
import com.asher.haiwu.shop.dto.PrepayRequest;
import com.asher.haiwu.shop.entity.OrderMain;
import com.asher.haiwu.shop.entity.Payment;
import com.asher.haiwu.shop.mapper.OrderMainMapper;
import com.asher.haiwu.shop.mapper.PaymentMapper;
import com.asher.haiwu.shop.service.OrderMainService;
import com.asher.haiwu.shop.service.PaymentService;
import com.asher.haiwu.shop.support.ShopConfigSupport;
import com.asher.haiwu.shop.support.TimelineSupport;
import com.asher.haiwu.shop.vo.MockChannelVO;
import com.asher.haiwu.shop.vo.PaymentStatusVO;
import com.asher.haiwu.shop.vo.PrepayVO;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 支付用例（API接口文档.md §4.2.12）。
 *
 * <p>三条硬口径：
 * <ul>
 *   <li><b>回调幂等</b>：幂等键是 {@code PAYMENT.uk_out_trade_no}，重复投递命中已 {@code success}
 *       的记录时直接返回成功、不重复记账。金额与 {@code PAYMENT.amount} 不符一律 {@code 2105}，
 *       且**不改任何状态**——先比金额再谈幂等，否则金额被篡改的重放会被当成正常重复回调吞掉。</li>
 *   <li><b>先推订单、再落支付</b>：本地事务里先做 {@code pending_pay → pending_ship} 的 CAS，再置
 *       {@code PAYMENT.status='success'}。反过来的话，超时关单与回调并发时会出现「支付记成功、
 *       订单已关闭」的孤账，库存和积分也都已回补。</li>
 *   <li><b>订单已关闭的回调不静默吞掉</b>：{@code 2104} 返回给渠道并打 error 日志，钱需要人工退，
 *       不能返回成功让渠道以为账已对平。</li>
 * </ul>
 *
 * <p>v1.5 只有 mock 渠道、不验签（真实渠道与验签是 {@code 8215} 后期能力）。{@code mock-notify}
 * 由 {@code haiwu.mock-pay.enabled} 控制，生产环境必须置 {@code false}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentAppService {

    private static final String PAYMENT_PENDING = "pending";
    private static final String PAYMENT_SUCCESS = "success";
    private static final String PAYMENT_FAILED = "failed";
    private static final String ORDER_PENDING_PAY = "pending_pay";
    private static final String ORDER_PENDING_SHIP = "pending_ship";
    private static final String NOTIFY_SUCCESS = "success";
    private static final String NOTIFY_FAILED = "failed";
    private static final String MOCK_CHANNEL_PREFIX = "MOCK";

    private final PaymentService paymentService;
    private final OrderMainService orderMainService;
    private final PaymentMapper paymentMapper;
    private final OrderMainMapper orderMainMapper;
    private final OrderAppService orderAppService;
    private final TimelineSupport timelineSupport;
    private final TransactionTemplate transactionTemplate;
    private final HaiwuShopProperties properties;

    // ------------------------------------------------------------------
    // 发起支付
    // ------------------------------------------------------------------

    /**
     * 发起支付：把用户选的 {@code payType}/{@code installmentTerms} 落到 {@code PAYMENT} 上。
     *
     * <p>订单已过 {@code pay_deadline_at} 但超时任务还没扫到时不放行——否则用户能对一单
     * 即将被关闭的订单付款，紧接着就被关单回补库存。返回 {@code 2104} 让前端提示重新下单。
     */
    public PrepayVO prepay(Long userId, PrepayRequest request) {
        OrderMain order = orderAppService.requireOwnedOrder(userId, request.getOrderId());
        if (!ORDER_PENDING_PAY.equals(order.getStatus())) {
            throw new BizException(ErrorCode.ORDER_STATE_CONFLICT);
        }
        if (order.getPayDeadlineAt() != null && order.getPayDeadlineAt().isBefore(LocalDateTime.now())) {
            throw new BizException(ErrorCode.ORDER_CLOSED_BY_TIMEOUT);
        }
        if (!ShopConfigSupport.PAY_TYPES.contains(request.getPayType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "支付方式非法");
        }

        Payment payment = requirePayment(order.getId());
        if (!PAYMENT_PENDING.equals(payment.getStatus())) {
            throw new BizException(ErrorCode.ORDER_STATE_CONFLICT);
        }
        int terms = request.getInstallmentTerms() == null ? 0 : request.getInstallmentTerms();
        paymentService.update(Wrappers.<Payment>lambdaUpdate()
            .set(Payment::getPayType, request.getPayType())
            .set(Payment::getInstallmentTerms, terms)
            .eq(Payment::getId, payment.getId())
            .eq(Payment::getStatus, PAYMENT_PENDING));

        PrepayVO vo = new PrepayVO();
        vo.setPayNo(payment.getPayNo());
        vo.setOrderId(order.getId());
        vo.setAmount(payment.getAmount());
        vo.setPayType(request.getPayType());
        vo.setStatus(PAYMENT_PENDING);
        vo.setExpireAt(payment.getExpireAt());
        MockChannelVO channel = new MockChannelVO();
        channel.setMock(Boolean.TRUE);
        channel.setHint("调用 mock-notify 模拟支付成功");
        vo.setChannel(channel);
        return vo;
    }

    /** 支付状态轮询（{@code /order/success} 页）：支付记录不存在时返回 {@code data: null}。 */
    public PaymentStatusVO status(Long userId, Long orderId) {
        OrderMain order = orderAppService.requireOwnedOrder(userId, orderId);
        Payment payment = paymentMapper.selectByOrderId(order.getId());
        if (payment == null) {
            return null;
        }
        PaymentStatusVO vo = new PaymentStatusVO();
        vo.setPayNo(payment.getPayNo());
        vo.setStatus(payment.getStatus());
        vo.setPaidAt(payment.getPaidAt());
        vo.setPaidAmount(payment.getPaidAmount());
        vo.setOrderStatus(order.getStatus());
        return vo;
    }

    // ------------------------------------------------------------------
    // 渠道回调
    // ------------------------------------------------------------------

    /**
     * 渠道异步回调，免鉴权（网关白名单）。
     *
     * <p>金额校验在最前面：不符就 {@code 2105} 且立刻返回，连幂等分支都不进——否则「先成功过一次、
     * 之后被篡改金额的重放」会走「已 success 直接返回」的分支被静默接受。
     */
    public void notify(PaymentNotifyRequest request) {
        Payment payment = paymentMapper.selectByOutTradeNo(request.getOutTradeNo());
        if (payment == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "支付流水不存在");
        }
        if (!sameAmount(payment.getAmount(), request.getAmount())) {
            log.warn("支付回调金额不一致 outTradeNo={} expected={} actual={}",
                request.getOutTradeNo(), payment.getAmount(), request.getAmount());
            throw new BizException(ErrorCode.PAYMENT_REPEAT_CONFLICT);
        }
        if (!NOTIFY_SUCCESS.equals(request.getStatus()) && !NOTIFY_FAILED.equals(request.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 仅支持 success / failed");
        }
        if (NOTIFY_FAILED.equals(request.getStatus())) {
            markFailed(payment, request);
            return;
        }
        markSuccess(payment, request);
    }

    /**
     * mock 渠道回调：用订单自己的支付记录拼一条「成功」报文，等价于用户真的付了钱。
     *
     * <p>只走 {@link #notify} 的同一条路径，不另写一套状态推进——两条路径必须共用幂等与金额校验，
     * 否则 mock 联调通过而真实回调出错。
     */
    public void mockNotify(Long userId, Long orderId) {
        if (!properties.getMockPay().isEnabled()) {
            // 生产环境该接口等同不存在：文档写的是「仅 dev profile 存在」，所以给 404 而不是 403，
            // 免得暴露「这里有个开关」。
            throw new BizException(ErrorCode.NOT_FOUND, "接口不存在");
        }
        OrderMain order = orderAppService.requireOwnedOrder(userId, orderId);
        Payment payment = requirePayment(order.getId());
        PaymentNotifyRequest request = new PaymentNotifyRequest();
        request.setOutTradeNo(payment.getOutTradeNo());
        request.setChannelTradeNo(MOCK_CHANNEL_PREFIX + payment.getPayNo());
        request.setAmount(payment.getAmount());
        request.setStatus(NOTIFY_SUCCESS);
        request.setPayload("{\"mock\":true}");
        notify(request);
    }

    private void markSuccess(Payment payment, PaymentNotifyRequest request) {
        // 幂等命中：已成功且金额已校验一致，直接返回，不重复记账
        if (PAYMENT_SUCCESS.equals(payment.getStatus())) {
            log.info("支付回调重复投递，忽略 outTradeNo={}", payment.getOutTradeNo());
            return;
        }
        if (!PAYMENT_PENDING.equals(payment.getStatus())) {
            throw new BizException(ErrorCode.ORDER_STATE_CONFLICT, "支付记录已关闭，无法确认收款");
        }
        LocalDateTime now = LocalDateTime.now();
        transactionTemplate.executeWithoutResult(status -> {
            OrderMain order = orderMainService.getById(payment.getOrderId());
            if (order == null) {
                throw new BizException(ErrorCode.ORDER_NOT_FOUND);
            }
            if (orderMainMapper.markPaid(order.getId(), now, payment.getPayType()) == 0) {
                // 订单已不是 pending_pay：多半是超时关单抢先提交了。钱已到账，必须人工退。
                log.error("支付成功但订单状态已推进或已关闭，需人工退款 orderNo={} outTradeNo={} amount={}",
                    order.getOrderNo(), payment.getOutTradeNo(), request.getAmount());
                throw new BizException(ErrorCode.ORDER_CLOSED_BY_TIMEOUT);
            }
            if (paymentMapper.markSuccess(payment.getId(), now, request.getAmount(),
                request.getChannelTradeNo(), now, request.getPayload()) == 0) {
                // 同一事务里刚校验过 pending，走到这里说明被并发回调抢先，回滚订单推进
                throw new BizException(ErrorCode.ORDER_STATE_CONFLICT, "支付记录已被并发更新");
            }
            String timeline = timelineSupport.markDone(order.getTimelineJson(), TimelineSupport.PAY,
                TimelineSupport.OPERATOR_SYSTEM, null);
            orderMainService.update(Wrappers.<OrderMain>lambdaUpdate()
                .set(OrderMain::getTimelineJson, timeline)
                .eq(OrderMain::getId, order.getId()));
        });
        log.info("支付成功 orderNo={} outTradeNo={} amount={}",
            payment.getOrderId(), payment.getOutTradeNo(), request.getAmount());
    }

    /** 渠道回报失败：只落支付记录，订单停在 {@code pending_pay} 等用户换方式重试。 */
    private void markFailed(Payment payment, PaymentNotifyRequest request) {
        if (!PAYMENT_PENDING.equals(payment.getStatus())) {
            // 已成功 / 已关闭的终态不接受「失败」回调改写，避免渠道乱序报文把成功抹掉
            log.warn("忽略失败回调：支付记录已是终态 outTradeNo={} status={}",
                payment.getOutTradeNo(), payment.getStatus());
            return;
        }
        paymentMapper.markFailed(payment.getId(), request.getChannelTradeNo(),
            LocalDateTime.now(), request.getPayload());
    }

    private Payment requirePayment(Long orderId) {
        Payment payment = paymentMapper.selectByOrderId(orderId);
        if (payment == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "支付记录不存在");
        }
        return payment;
    }

    /** 金额比较用，避免 {@code 256.0} 与 {@code 256.00} 被判不等（{@link BigDecimal#compareTo}）。 */
    private static boolean sameAmount(BigDecimal left, BigDecimal right) {
        return left != null && right != null && left.compareTo(right) == 0;
    }
}
