package com.asher.haiwu.shop.support;

import com.asher.haiwu.client.UserClient;
import com.asher.haiwu.client.dto.PointsChangeRequest;
import com.asher.haiwu.common.mq.PointsMessageChannel;
import com.asher.haiwu.shop.config.RabbitConfig;
import com.asher.haiwu.web.filter.TraceIdFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * P5 · 积分消息发布（后端完整路线 §P5「积分发放异步化」）。
 *
 * <p>只发**非核心链路**的两类：{@code order_reward}（确认收货发放）与 {@code order_refund}
 * （取消/超时回补）。{@code order_deduct} 不发——下单扣积分在 Seata 全局事务里，必须同步 Feign
 * 才能当分支参与方（路线 §P5 把「下单→扣库存→支付→积分」整体纳入全局事务）。
 *
 * <p><b>漏发窗口</b>（技术方案 §四：RabbitMQ 没有事务消息，「写业务」与「发消息」不原子）。
 * 用一对 Redis 键把它变成可检测的：
 * <ol>
 *   <li>发送前写挂账标记 {@code points:pending:{bizType}:{bizId}}，值就是消息体 JSON；</li>
 *   <li>发送（publisher confirm 只保证到 broker，不保证落库）；</li>
 *   <li>消费方落账成功后删标记；</li>
 *   <li>{@code PointsCompensationJob} 扫标记：user 侧幂等键 {@code points:change:{bizType}:{bizId}}
 *       已存在 = 其实已消费（只是标记没删成），补删；不存在 = 用标记里的**原消息体**重投。</li>
 * </ol>
 * 重投用存的原文而不是回查订单：回查会引入「订单后来被改、补偿按新值发」的错账。
 *
 * <p>MQ 关掉（{@code haiwu.mq.enabled=false}）时 {@link RabbitConfig} 整体不装配，
 * 这里退回同步 Feign，调用方不需要知道开关状态——与 {@code MediaService} 处理
 * {@code haiwu.media.enabled} 同一手法。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PointsMessagePublisher {

    /** 与 user 侧白名单一致的「可异步」范围，写死在这里，防止将来把扣分丢进 MQ。 */
    private static final Set<String> ASYNC_BIZ_TYPES = Set.of("order_reward", "order_refund");

    private final ObjectProvider<RabbitTemplate> rabbitTemplateProvider;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final UserClient userClient;

    /**
     * 发一条积分变动消息；失败不抛，由补偿兜底。
     *
     * @return {@code true} 已交给 broker（或已退回同步 Feign 且调用成功）；{@code false} 留给补偿扫描
     */
    public boolean publish(PointsChangeRequest request) {
        if (!asyncable(request)) {
            return false;
        }
        String payload = write(request);
        if (payload == null) {
            return false;
        }
        String pendingKey = PointsMessageChannel.pointsPendingKey(request.getBizType(), request.getBizId());
        mark(pendingKey, payload);

        RabbitTemplate template = rabbitTemplateProvider.getIfAvailable();
        if (template == null) {
            return syncFallback(request, pendingKey);
        }
        try {
            template.send(PointsMessageChannel.POINTS_EXCHANGE, PointsMessageChannel.POINTS_ROUTING_KEY,
                message(payload));
            log.info("积分消息已投递 bizType={} bizId={} points={}",
                request.getBizType(), request.getBizId(), request.getPoints());
            return true;
        } catch (Exception e) {
            log.error("积分消息投递失败，等待补偿重投 bizType={} bizId={} err={}",
                request.getBizType(), request.getBizId(), e.toString());
            return false;
        }
    }

    /**
     * 扫挂账标记（补偿任务用）。
     *
     * <p>用 SCAN 不用 KEYS：KEYS 是 O(整个 keyspace) 且阻塞 Redis，而挂账键基数等于订单量，
     * 不能拿它去赌一次生产抖动。
     */
    public List<String> scanPendingKeys(int limit) {
        List<String> keys = new ArrayList<>();
        ScanOptions options = ScanOptions.scanOptions()
            .match(PointsMessageChannel.POINTS_PENDING_KEY_PREFIX + "*")
            .count(200)
            .build();
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext() && keys.size() < limit) {
                keys.add(cursor.next());
            }
        } catch (Exception e) {
            log.error("扫描积分挂账标记失败，本轮补偿跳过 err={}", e.toString());
        }
        return keys;
    }

    public String readPending(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    public void clearPending(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("清挂账标记失败，下轮重判 key={} err={}", key, e.toString());
        }
    }

    /**
     * user 侧幂等键在不在。在 = 这条发放已落账（重复投递会命中 {@code changed=false}）。
     *
     * <p>两侧读同一个 Redis 实例，键名口径取自 {@link PointsMessageChannel}，不是这里自己拼的。
     */
    public boolean userSideAlreadyApplied(String bizType, String bizId) {
        try {
            return Boolean.TRUE.equals(
                redisTemplate.hasKey(PointsMessageChannel.pointsChangeKey(bizType, bizId)));
        } catch (Exception e) {
            log.warn("查 user 侧幂等键失败，本轮不判定 bizType={} bizId={} err={}",
                bizType, bizId, e.toString());
            return false;
        }
    }

    /** 重投（补偿任务用）：按标记里存的原消息体投。 */
    public boolean republish(String pendingKey, String payload) {
        PointsChangeRequest request = read(payload);
        if (request == null) {
            clearPending(pendingKey);
            return false;
        }
        RabbitTemplate template = rabbitTemplateProvider.getIfAvailable();
        if (template == null) {
            return syncFallback(request, pendingKey);
        }
        try {
            template.send(PointsMessageChannel.POINTS_EXCHANGE, PointsMessageChannel.POINTS_ROUTING_KEY,
                message(payload));
            log.info("积分消息补偿重投完成 key={}", pendingKey);
            return true;
        } catch (Exception e) {
            log.error("积分消息重投失败，下一轮继续 key={} err={}", pendingKey, e.toString());
            return false;
        }
    }

    private boolean syncFallback(PointsChangeRequest request, String pendingKey) {
        try {
            userClient.changePoints(request);
            clearPending(pendingKey);
            log.info("MQ 未启用，积分同步发放完成 bizType={} bizId={}", request.getBizType(), request.getBizId());
            return true;
        } catch (RuntimeException e) {
            log.error("积分同步发放失败，等待补偿 bizType={} bizId={} err={}",
                request.getBizType(), request.getBizId(), e.toString());
            return false;
        }
    }

    /**
     * 包一条持久化的 JSON 文本消息。
     *
     * <p>积分消息丢了要等补偿扫描（分钟级）才补，队列必须能扛 broker 重启，所以显式
     * {@code PERSISTENT}——不依赖 {@code RabbitTemplate} 的默认值。载荷是**我们自己序列化的
     * JSON 文本**而不是对象，理由见 {@code RabbitConfig}：默认 {@code Jackson2JsonMessageConverter}
     * 的 {@code __TypeId__} 还原只信任 JDK 包，业务 DTO 会变成 {@code LinkedHashMap}。
     *
     * <p>{@code X-Trace-Id} 头把本次请求的链路号带过去：MQ 切断了 HTTP 调用链，Brave 不会自动
     * 续上，而排障最需要「这条积分是哪次下单发的」。消费端读进 MDC（见 user 侧
     * {@code PointsChangeConsumer}）。
     */
    private static Message message(String payload) {
        return MessageBuilder
            .withBody(payload.getBytes(StandardCharsets.UTF_8))
            .setContentType(MessageProperties.CONTENT_TYPE_JSON)
            .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
            .setHeader(TraceIdFilter.TRACE_ID_HEADER, MDC.get(TraceIdFilter.TRACE_ID))
            .build();
    }

    private static boolean asyncable(PointsChangeRequest request) {
        if (request == null || request.getUserId() == null || request.getPoints() == null
            || request.getPoints() == 0 || !ASYNC_BIZ_TYPES.contains(request.getBizType())) {
            log.error("积分消息不满足异步口径，拒绝发送 bizType={} bizId={}",
                request == null ? null : request.getBizType(),
                request == null ? null : request.getBizId());
            return false;
        }
        return true;
    }

    private void mark(String pendingKey, String payload) {
        try {
            redisTemplate.opsForValue().set(pendingKey, payload,
                Duration.ofSeconds(PointsMessageChannel.PENDING_TTL_SECONDS));
        } catch (Exception e) {
            log.error("积分挂账标记写入失败，本次发放失去补偿保护 key={} err={}", pendingKey, e.toString());
        }
    }

    private String write(PointsChangeRequest request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (Exception e) {
            log.error("积分消息序列化失败 bizType={} bizId={} err={}",
                request.getBizType(), request.getBizId(), e.toString());
            return null;
        }
    }

    private PointsChangeRequest read(String payload) {
        try {
            return objectMapper.readValue(payload, PointsChangeRequest.class);
        } catch (Exception e) {
            log.error("积分挂账标记内容不可解析，跳过重投 err={}", e.toString());
            return null;
        }
    }
}
