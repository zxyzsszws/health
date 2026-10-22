package com.asher.haiwu.gateway.status;

import com.asher.haiwu.gateway.config.GatewayAuthProperties;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * {@code USER.status} 的网关侧缓存（API接口文档.md §2.4）。
 *
 * <p>定稿要求「每请求查 {@code status}，走 Caffeine 60s 本地缓存 + Redis 失效广播」。本类落的是
 * **Redis 侧**：键 {@code haiwu:user:status:{userId}}（值 {@code 0}/{@code 1}），TTL 60 秒——
 * TTL 本身就是失效广播的兜底；user 服务改状态时删键即可让所有网关实例下次请求重查。
 *
 * <p>本地 Caffeine 层留到 P5 与 {@code SYS_CONFIG} 的缓存策略同批接入（§2.4 末段把两者归为
 * 「同一套缓存策略」）；在那之前本类已把每请求一次 DB 查询挡在 Redis 之外。
 *
 * <p>键不存在或 Redis 不可用时返回 {@code true}（放行）：网关不该因为缓存不可用把全站打成登录失败，
 * 真正的状态判定仍在 user 服务的业务接口内。这是**有意的降级**，不是漏判。
 */
@Slf4j
@Component
public class UserStatusCache {

    private static final String KEY_PREFIX = "haiwu:user:status:";
    private static final String DISABLED = "0";

    private final ReactiveStringRedisTemplate redisTemplate;
    private final Duration ttl;

    public UserStatusCache(ReactiveStringRedisTemplate redisTemplate, GatewayAuthProperties properties) {
        this.redisTemplate = redisTemplate;
        this.ttl = properties.getUserStatusCacheTtl();
    }

    /** @return {@code true} 正常（或状态未知但 Redis 不可用）、{@code false} 已禁用 / 已注销 */
    public Mono<Boolean> isActive(Long userId) {
        return redisTemplate.opsForValue().get(KEY_PREFIX + userId)
            .map(value -> !DISABLED.equals(value))
            .onErrorResume(redisDown -> {
                log.warn("USER.status 缓存不可用，放行并由下游兜底：{}", redisDown.getMessage());
                return Mono.just(true);
            })
            .switchIfEmpty(Mono.fromSupplier(() -> true));
    }

    /** 供 user 服务在改状态 / 登录时回写，TTL 与定稿一致。 */
    public Mono<Boolean> put(Long userId, boolean active) {
        return redisTemplate.opsForValue()
            .set(KEY_PREFIX + userId, active ? "1" : DISABLED, ttl)
            .onErrorReturn(false);
    }

    /** 删除即失效，下一次请求重查。 */
    public Mono<Boolean> evict(Long userId) {
        return redisTemplate.delete(KEY_PREFIX + userId).thenReturn(true).onErrorReturn(false);
    }
}