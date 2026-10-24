package com.asher.haiwu.health.support;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 健康域的两把幂等键（API接口文档.md §1.11 / §5.5）。
 *
 * <p>v1.5 没有幂等表，跨服务写的幂等键一律落 Redis（{@code SET NX EX}）。这里的两把：
 * <ul>
 *   <li>{@code health:constitution:analysis:{analysisId}} → {@code profileId}：体质回写的幂等键，
 *       同时承担「这个分析属于哪个档案」的归属校验（§5.4）。</li>
 *   <li>{@code health:care-plan:analysis:{analysisId}} → {@code planId}：方案生成的幂等键，
 *       与 {@code CARE_PLAN.source_analysis_id} 的库内查询互为兜底（Redis 被清空时仍能命中库）。</li>
 * </ul>
 *
 * <p>TTL 取 7 天，与 §5.5 的积分幂等键同口径：覆盖「重投递 + 人工重试」的窗口，又不至于让键永久堆积。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisIdempotency {

    public static final Duration DEFAULT_TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;

    public String get(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            // Redis 抖动不该让业务读写失败：读不到幂等键就当作「首次」，由库内唯一键兜底。
            log.warn("读取幂等键失败 key={} err={}", key, e.toString());
            return null;
        }
    }

    public boolean tryAcquire(String key, String value, Duration ttl) {
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, value, ttl);
        return Boolean.TRUE.equals(acquired);
    }

    public void put(String key, String value, Duration ttl) {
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
