package com.asher.haiwu.user.support;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis 幂等键（API接口文档.md §5.5 第 1 条）。
 *
 * <p>v1.5 没有积分流水表也没有幂等表，{@code points:change:{bizType}:{bizId}} 用
 * {@code SET NX EX 604800}（7 天）承载「同一笔业务只加/减一次」。命中已存在的键 →
 * 调用方返回当前余额且 {@code changed=false}，区分「重复投递」与「真实变动」。
 *
 * <p>Redis 不可用时**不放行写入**：拿不准幂等就拒绝（抛异常让调用方重试），重复扣分比
 * 一次 500 更糟；compose 里 Redis 开了 {@code --appendonly yes}，重启不丢键。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisIdempotency {

    public static final Duration WEEK = Duration.ofDays(7);
    public static final String POINTS_CHANGE_PREFIX = "points:change:";

    private final StringRedisTemplate redisTemplate;

    /**
     * 尝试占位。
     *
     * @param key   完整键，如 {@code points:change:order_deduct:HW2026...}
     * @param value 占位值（写当前结果摘要即可，仅作排障痕迹）
     * @param ttl   存活时间
     * @return {@code true} 首次占位成功（本次是真实变动）；{@code false} 键已存在（重复投递）
     */
    public boolean tryAcquire(String key, String value, Duration ttl) {
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, value, ttl);
        return Boolean.TRUE.equals(acquired);
    }

    /** 事务回滚时删掉占位键，让调用方可以安全重试。 */
    public void release(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception deleteFailed) {
            // 删不掉只影响重试方要等 TTL，不影响正确性：键在=不重复加减，方向是保守的
            log.warn("幂等键释放失败 key={}: {}", key, deleteFailed.getMessage());
        }
    }
}
