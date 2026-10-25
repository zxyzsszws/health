package com.asher.haiwu.user.mq;

import com.asher.haiwu.client.dto.PointBalanceVO;
import com.asher.haiwu.client.dto.PointsChangeRequest;
import com.asher.haiwu.common.exception.BizException;
import com.asher.haiwu.common.mq.PointsMessageChannel;
import com.asher.haiwu.user.appservice.InternalAppService;
import com.asher.haiwu.web.filter.TraceIdFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * P5 · 积分消息消费者（后端完整路线 §P5「积分发放异步化」；退出标准「MQ 重复投递不重复加积分」）。
 *
 * <p>三条硬口径：
 * <ol>
 *   <li><b>幂等靠既有 Redis 键，不新建幂等表</b>：落账走 {@link InternalAppService#changePoints}，
 *       它自己占 {@code points:change:{bizType}:{bizId}}，重复投递命中后 {@code changed=false}
 *       且不重复加减。路线 §P5「积分流水按 {@code order_id} 唯一」指的就是这把键
 *       （接口文档 §5.5 规则 #3：v1.5 没有 {@code POINT_RECORD} 表，唯一性在键不在 DB）。</li>
 *   <li><b>手动 ack</b>（{@code spring.rabbitmq.listener.simple.acknowledge-mode=manual}）。
 *       业务类失败（余额不足、用户不存在、bizType 非法）重投一万次也不会变成功，
 *       所以 {@link BizException} 直接进 DLQ（{@code requeue=false}）；
 *       只有基础设施抖动（Redis/DB）才 {@code requeue=true} 重投。</li>
 *   <li><b>落账成功后清 shop 侧挂账标记</b>：{@code points:pending:*} 由 shop 写、这里删。
 *       删失败不影响正确性——补偿扫描查幂等键命中就补删。</li>
 * </ol>
 *
 * <p>载荷是**发布方自己序列化的 JSON 文本**，这里用 {@link ObjectMapper} 显式解析。
 * 不装 {@code Jackson2JsonMessageConverter}：它靠 {@code __TypeId__} 头还原类，默认只信任
 * JDK 包，跨服务传业务 DTO 会退化成 {@code LinkedHashMap} 绑不上参数（见 shop 侧
 * {@code RabbitConfig} 的同一条注释）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "haiwu.mq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PointsChangeConsumer {

    private final InternalAppService internalAppService;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<StringRedisTemplate> redisProvider;

    @RabbitListener(queues = PointsMessageChannel.POINTS_QUEUE)
    public void onPointsChange(Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String payload = new String(message.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        PointsChangeRequest request;
        try {
            request = objectMapper.readValue(payload, PointsChangeRequest.class);
        } catch (Exception undecodable) {
            // 消息体本身坏掉：重投也解不开，直接进 DLQ
            log.error("积分消息不可解析，转 DLQ payload={} err={}", payload, undecodable.toString());
            channel.basicNack(deliveryTag, false, false);
            return;
        }
        if (request == null || request.getUserId() == null || request.getPoints() == null
            || request.getPoints() == 0 || request.getBizType() == null || request.getBizId() == null) {
            log.error("积分消息缺必填字段，转 DLQ payload={}", payload);
            channel.basicNack(deliveryTag, false, false);
            return;
        }
        applyPublisherTraceId(message);
        try {
            PointBalanceVO balance = internalAppService.changePoints(request);
            log.info("积分消息消费完成 userId={} points={} bizType={} bizId={} changed={} balance={}",
                request.getUserId(), request.getPoints(), request.getBizType(), request.getBizId(),
                balance.getChanged(), balance.getPoints());
            clearPendingMarker(request);
            channel.basicAck(deliveryTag, false);
        } catch (BizException business) {
            log.error("积分消息业务拒绝，转 DLQ bizType={} bizId={} code={} msg={}",
                request.getBizType(), request.getBizId(), business.getCode(), business.getMessage());
            channel.basicNack(deliveryTag, false, false);
        } catch (Exception infrastructure) {
            log.error("积分消息消费异常，等待重投 bizType={} bizId={} err={}",
                request.getBizType(), request.getBizId(), infrastructure.toString());
            channel.basicNack(deliveryTag, false, true);
        } finally {
            MDC.remove(TraceIdFilter.TRACE_ID);
        }
    }

    /**
     * 把发布方的链路号接进本次消费的日志上下文。
     *
     * <p>MQ 切断了 HTTP 调用链，Brave 不会自动续上（跨 broker 没有 span 上下文传播），
     * 而排障最需要的正是「这条积分是哪次下单发的」。所以发布侧把 traceId 放消息头
     * {@code X-Trace-Id}（见 shop 侧 {@code PointsMessagePublisher}），这里读进 MDC，
     * 与 HTTP 请求用同一个键名、同一套日志格式。取不到就不写，日志里少一列而非报错。
     */
    private void applyPublisherTraceId(Message message) {
        Object traceId = message.getMessageProperties().getHeader(TraceIdFilter.TRACE_ID_HEADER);
        if (traceId instanceof String value && !value.isBlank()) {
            MDC.put(TraceIdFilter.TRACE_ID, value);
        }
    }

    private void clearPendingMarker(PointsChangeRequest request) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.delete(PointsMessageChannel.pointsPendingKey(request.getBizType(), request.getBizId()));
        } catch (Exception e) {
            log.warn("清 shop 侧挂账标记失败，补偿扫描会补删 bizType={} bizId={} err={}",
                request.getBizType(), request.getBizId(), e.toString());
        }
    }
}
