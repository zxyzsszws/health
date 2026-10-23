package com.asher.haiwu.shop.support;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 幂等占位（API接口文档.md §1.11 / §5.5）。
 *
 * <p>下单用 {@code clientToken} 做键，{@code SET NX EX 10min} 占位；占位成功才继续往下走，
 * 命中已存在的键说明是重复提交。值里存订单号，命中时调用方据此回查首次结果。
 *
 * <p>失败时**必须释放**：占位成功但建单失败（库存不足、金额不符）却没释放键，用户重试同一
 * {@code clientToken} 会被判成「重复提交」却查不到订单，直接卡死。{@link #release} 因此吞异常
 * 只告警——Redis 抖动导致的残留键会在 10 分钟后自然过期。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisIdempotency {

    public static final Duration ORDER_CLIENT_TOKEN_TTL = Duration.ofMinutes(10);
    public static final String ORDER_CLIENT_TOKEN_PREFIX = "shop:order:client-token:";
    /** 积分回补标记（§5.6：{@code refunded} 不在时间轴十二值内，改用 Redis 键作判据，不加列） */
    public static final String POINTS_REFUND_PREFIX = "points:refund:";

    private final StringRedisTemplate redisTemplate;

    public boolean tryAcquire(String key, String value, Duration ttl) {
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, value, ttl);
        return Boolean.TRUE.equals(acquired);
    }

    public String get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    /**
     * 改写占位值（保持同一个键，不重置剩余 TTL 的语义由调用方决定）。
     *
     * <p>下单用它把「处理中」的占位值换成订单号：并发重复提交读到「处理中」只会收到 409，
     * 读到订单号才能回放首次结果。
     */
    public void replace(String key, String value, Duration ttl) {
        redisTemplate.opsForValue().set(key, value, ttl);
    }

    public void release(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("释放幂等键失败，将等待 TTL 自然过期 key={} err={}", key, e.toString());
        }
    }
}
