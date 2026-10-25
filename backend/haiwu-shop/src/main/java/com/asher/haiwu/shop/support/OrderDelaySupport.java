package com.asher.haiwu.shop.support;

import com.asher.haiwu.shop.config.RabbitConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * P5 · 订单延迟关单投递（后端完整路线 §P5：TTL + 死信交换机）。
 *
 * <p>下单成功后往延迟队列投一条 {@code orderId}，30 分钟（+60s 缓冲）后死信进
 * {@code haiwu.order.close.queue}，由 {@code OrderCloseConsumer} 执行关单。
 * {@code OrderTimeoutJob} 退居补偿兜底：broker 抖动、消息进了 DLQ、或本功能整体关掉时，
 * 仍然靠它扫 {@code pending_pay} 且已过 {@code pay_deadline_at} 的记录把单关掉。
 *
 * <p>投递失败**只记日志不抛**：订单已经建好、库存已扣，此刻因为 MQ 抖动把下单结果报成失败
 * 是更大的错。真正的兜底不是 confirm 回调（confirm 只保证到 broker，技术方案 §四），
 * 而是定时任务，所以这条路径丢消息不影响最终一致性，只影响关单时效。
 *
 * <p>{@code ObjectProvider<RabbitTemplate>}：{@code haiwu.mq.enabled=false} 时
 * {@link RabbitConfig} 整个不装配，这里静默降级而不是启动失败——与 {@code MediaService}
 * 处理 {@code haiwu.media.enabled} 的方式一致。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderDelaySupport {

    private final ObjectProvider<RabbitTemplate> rabbitTemplateProvider;

    /** 投递一条延迟关单消息；MQ 未启用或 broker 异常都只告警。 */
    public void scheduleClose(Long orderId) {
        if (orderId == null) {
            return;
        }
        RabbitTemplate template = rabbitTemplateProvider.getIfAvailable();
        if (template == null) {
            log.info("MQ 未启用，订单超时关单退回定时任务 orderId={}", orderId);
            return;
        }
        try {
            template.convertAndSend(RabbitConfig.ORDER_DELAY_EXCHANGE,
                RabbitConfig.ORDER_DELAY_ROUTING_KEY, String.valueOf(orderId));
        } catch (Exception e) {
            log.error("延迟关单投递失败，交给定时任务兜底 orderId={} err={}", orderId, e.toString());
        }
    }
}
