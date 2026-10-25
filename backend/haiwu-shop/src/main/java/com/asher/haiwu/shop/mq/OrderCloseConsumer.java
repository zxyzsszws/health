package com.asher.haiwu.shop.mq;

import com.asher.haiwu.shop.appservice.OrderAppService;
import com.asher.haiwu.shop.config.RabbitConfig;
import com.rabbitmq.client.Channel;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * P5 · 延迟关单消费者（后端完整路线 §P5：订单超时关单改 TTL + 死信交换机）。
 *
 * <p>消息从 {@code haiwu.order.delay.queue.h31m} 到期后死信进 {@code haiwu.order.close.queue}，
 * 这里执行 {@link OrderAppService#closeByTimeout}。载荷是裸 {@code orderId} 文本，不做 JSON。
 *
 * <p><b为什么不校验 {@code pay_deadline_at}</b>：{@code closeByTimeout} 内部是
 * {@code UPDATE ... WHERE status='pending_pay'} 的 CAS，而 CAS 本身就是唯一判据。
 * 额外校验时间反而会引入「消息早到 → 不关单 → 这条消息被 ack 丢弃 → 只能等定时任务」的分歧。
 * 延迟队列的 TTL 已经留了 60 秒缓冲（见 {@link RabbitConfig#delayTtlSeconds}），
 * 保证「消息到期」恒晚于「订单过期」，所以不存在提前关单的可能。
 *
 * <p>返回值语义：{@code false}（订单已被支付/已取消/不存在）是**正常结果**，直接 ack——
 * 这张单不需要再关一次。只有抛异常（DB 抖动）才 nack 重投。重投也不会重复回补库存与积分：
 * 第二次进来 CAS 影响 0 行，直接返回 false。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "haiwu.mq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OrderCloseConsumer {

    private final OrderAppService orderAppService;

    @RabbitListener(queues = RabbitConfig.ORDER_CLOSE_QUEUE)
    public void onClose(Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String payload = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8).trim();
        long orderId;
        try {
            orderId = Long.parseLong(payload);
        } catch (NumberFormatException undecodable) {
            log.error("延迟关单消息不可解析，转 DLQ payload={}", payload);
            channel.basicNack(deliveryTag, false, false);
            return;
        }
        try {
            boolean closed = orderAppService.closeByTimeout(orderId);
            log.info("延迟关单消费完成 orderId={} closed={}", orderId, closed);
            channel.basicAck(deliveryTag, false);
        } catch (Exception infrastructure) {
            log.error("延迟关单消费异常，等待重投 orderId={} err={}", orderId, infrastructure.toString());
            channel.basicNack(deliveryTag, false, true);
        }
    }
}
