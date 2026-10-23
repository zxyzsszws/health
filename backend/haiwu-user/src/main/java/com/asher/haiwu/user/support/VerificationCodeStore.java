package com.asher.haiwu.user.support;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * 验证码的 Redis 存储（API接口文档.md §2.5）。
 *
 * <p>v1.5 起验证码不再落 {@code VERIFICATION_CODE} 表，四类键各司其职：
 *
 * <ul>
 *   <li>{@code verify:code:{scene}:{target}} HASH {@code {hash, attempts, sentAt}}，TTL = 有效期。
 *       <b>只存摘要</b>，明文只在 {@code [DEV-CODE]} 日志里出现一次（§1.10）。</li>
 *   <li>{@code verify:cool:{scene}:{target}} STRING {@code "1"}，TTL = 重发间隔。存在即冷却中。</li>
 *   <li>{@code verify:send:{target}:{yyyyMMdd}} STRING 当日已发条数，TTL 到次日 00:00。</li>
 *   <li>{@code verify:ip:{ip}} ZSET 发送时刻，用于同 IP 滚动一小时窗（替代原来的
 *       {@code COUNT(*) WHERE send_ip=? AND created_at >= now-1h}）。</li>
 * </ul>
 *
 * <p><b>为什么整段逻辑都在 Lua 里</b>：校验必须「读 + 比对 + 计数 + 删除」原子完成，拆成多条命令会
 * 留出并发猜码窗口；发码的「查冷却 → 查 IP → 查日上限 → 占位 → 写码 → 计数」同理，拆开会出现在
 * 检查通过后重复写入的竞态。Redis 单线程执行脚本，天然串行。
 *
 * <p>键里带 target 明文（与 {@code points:change:*} 带业务号同一性质）：它不是凭据，只是「这个号码
 * 今天发过几次」的元数据。Redis 不对外暴露，也不被任何接口读出。
 */
@Slf4j
@Component
public class VerificationCodeStore {

    public static final String CODE_PREFIX = "verify:code:";
    public static final String COOL_PREFIX = "verify:cool:";
    public static final String SEND_PREFIX = "verify:send:";
    public static final String IP_PREFIX = "verify:ip:";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    /** 同 IP 的滚动窗口：与原来的「最近一小时」等价，不是整点窗。 */
    private static final long IP_WINDOW_MILLIS = Duration.ofHours(1).toMillis();
    /** ZSET 比窗口多留一分钟，避免最后一次发送的成员先于统计窗口过期。 */
    private static final int IP_KEY_TTL_SECONDS = 3600 + 60;

    /**
     * 发码闸门。返回值 {@code {status, retryAfterSeconds}}：
     * {@code 0} 放行、{@code 2} 冷却中、{@code 3} IP 超限、{@code 4} 日上限。
     *
     * <p>三条限制都在<b>写入之前</b>判定，被拒的请求不消耗任何配额——与原来「被拒就不落行」等价。
     */
    private static final String SEND_LUA = """
        local coolKey = KEYS[1]
        local dayKey = KEYS[2]
        local ipKey = KEYS[3]
        local codeKey = KEYS[4]
        local hash = ARGV[1]
        local ttl = tonumber(ARGV[2])
        local interval = tonumber(ARGV[3])
        local ipLimit = tonumber(ARGV[4])
        local ipWindowMs = tonumber(ARGV[5])
        local dayLimit = tonumber(ARGV[6])
        local dayTtl = tonumber(ARGV[7])
        local nowMs = tonumber(ARGV[8])
        local ipTtl = tonumber(ARGV[9])
        local member = ARGV[10]

        -- 1) 重发冷却：键在就是还没到间隔
        local coolTtl = redis.call('TTL', coolKey)
        if coolTtl >= 0 then
          return {2, math.max(coolTtl, 1)}
        end

        -- 2) 同 IP 滚动一小时窗：先剪掉窗口外的成员再数
        redis.call('ZREMRANGEBYSCORE', ipKey, '-inf', nowMs - ipWindowMs)
        if redis.call('ZCARD', ipKey) >= ipLimit then
          return {3, 3600}
        end

        -- 3) 每 target 每日上限
        local sentToday = tonumber(redis.call('GET', dayKey) or '0')
        if sentToday >= dayLimit then
          return {4, math.max(redis.call('TTL', dayKey), 1)}
        end

        -- 4) 全部通过：占冷却位 → 删旧码 → 写新码 → 计日数 → 记 IP
        redis.call('SET', coolKey, '1', 'EX', interval, 'NX')
        redis.call('DEL', codeKey)
        redis.call('HSET', codeKey, 'hash', hash, 'attempts', 0, 'sentAt', nowMs)
        redis.call('EXPIRE', codeKey, ttl)
        redis.call('INCR', dayKey)
        -- INCR 与 EXPIRE 必须同一脚本：分两条命令时若中途断连，计数键会永不过期，日上限变永久上限
        if redis.call('TTL', dayKey) < 0 then
          redis.call('EXPIRE', dayKey, math.max(dayTtl, 1))
        end
        redis.call('ZADD', ipKey, nowMs, member)
        redis.call('EXPIRE', ipKey, ipTtl)
        return {0, 0}
        """;

    /**
     * 校验：读 → 比对 → 计数 → 删除，一次原子完成。
     *
     * <p>返回 {@code OK} / {@code EXPIRED} / {@code MISMATCH} / {@code EXCEEDED}。语义与原 DB 方案逐条对齐：
     * 无码、已用（单次消费）、超次之后 → {@code EXPIRED}（{@code 1001}）；比对失败 → {@code MISMATCH}
     * （{@code 1002}）；跨过上限的那一次 → {@code EXCEEDED}（{@code 1003}），并随即删键。
     */
    private static final String VERIFY_LUA = """
        local key = KEYS[1]
        local presented = ARGV[1]
        local maxAttempts = tonumber(ARGV[2])

        local stored = redis.call('HGET', key, 'hash')
        if not stored then
          return 'EXPIRED'
        end
        local attempts = tonumber(redis.call('HGET', key, 'attempts') or '0')
        if attempts >= maxAttempts then
          redis.call('DEL', key)
          return 'EXPIRED'
        end
        if stored == presented then
          redis.call('DEL', key)
          return 'OK'
        end
        attempts = redis.call('HINCRBY', key, 'attempts', 1)
        if attempts >= maxAttempts then
          redis.call('DEL', key)
          return 'EXCEEDED'
        end
        return 'MISMATCH'
        """;

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static final DefaultRedisScript<List> SEND_SCRIPT =
        new DefaultRedisScript<>(SEND_LUA, List.class);
    private static final DefaultRedisScript<String> VERIFY_SCRIPT =
        new DefaultRedisScript<>(VERIFY_LUA, String.class);

    private final StringRedisTemplate redisTemplate;

    public VerificationCodeStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /** 发码结果。{@code retryAfterSeconds} 只在被拒时有意义。 */
    public record SendResult(SendStatus status, int retryAfterSeconds) {
        public boolean ok() {
            return status == SendStatus.OK;
        }
    }

    public enum SendStatus {
        /** 已写入，可以下发 */
        OK,
        /** 同 (target, scene) 冷却中 */
        COOLING,
        /** 同 IP 一小时窗内发送过多 */
        IP_LIMIT,
        /** 同 target 当日发送次数用尽 */
        DAY_LIMIT
    }

    public enum VerifyStatus {
        /** 比对通过，键已删除（单次消费） */
        OK,
        /** 无码 / 已用 / 已过期 / 已因超次作废 */
        EXPIRED,
        /** 比对失败，计数已 +1 且未达上限 */
        MISMATCH,
        /** 本次比对跨过上限，键已作废 */
        EXCEEDED
    }

    /**
     * 原子地判定限流并写入新码。
     *
     * @param codeHash 六位码的 SHA-256 hex，明文不经过这里
     */
    public SendResult send(String target, String scene, String ip, String codeHash,
                           Duration ttl, long intervalSeconds, int ipHourLimit, int dayLimit) {
        LocalDateTime now = LocalDateTime.now();
        long nowMs = System.currentTimeMillis();
        int dayTtl = secondsUntilNextMidnight(now);

        List<?> raw = redisTemplate.execute(SEND_SCRIPT,
            List.of(coolKey(scene, target), sendKey(target, now.toLocalDate()), ipKey(ip), codeKey(scene, target)),
            codeHash,
            String.valueOf(ttl.toSeconds()),
            String.valueOf(intervalSeconds),
            String.valueOf(ipHourLimit),
            String.valueOf(IP_WINDOW_MILLIS),
            String.valueOf(dayLimit),
            String.valueOf(dayTtl),
            String.valueOf(nowMs),
            String.valueOf(IP_KEY_TTL_SECONDS),
            nowMs + ":" + codeHash);
        if (raw == null || raw.size() < 2) {
            throw new IllegalStateException("验证码发送脚本返回异常");
        }
        long status = ((Number) raw.get(0)).longValue();
        int retryAfter = ((Number) raw.get(1)).intValue();
        return switch ((int) status) {
            case 0 -> new SendResult(SendStatus.OK, 0);
            case 2 -> new SendResult(SendStatus.COOLING, retryAfter);
            case 3 -> new SendResult(SendStatus.IP_LIMIT, retryAfter);
            case 4 -> new SendResult(SendStatus.DAY_LIMIT, retryAfter);
            default -> throw new IllegalStateException("验证码发送脚本返回未知状态：" + status);
        };
    }

    /** 原子校验并消费。 */
    public VerifyStatus verify(String target, String scene, String codeHash, int maxAttempts) {
        String result = redisTemplate.execute(VERIFY_SCRIPT,
            List.of(codeKey(scene, target)), codeHash, String.valueOf(maxAttempts));
        if (result == null) {
            // 脚本恒有返回值；null 只可能是连接层异常后的空响应，按「无码」处理，方向保守
            log.warn("验证码校验脚本无返回，按已失效处理 scene={} target={}", scene, mask(target));
            return VerifyStatus.EXPIRED;
        }
        return switch (result) {
            case "OK" -> VerifyStatus.OK;
            case "MISMATCH" -> VerifyStatus.MISMATCH;
            case "EXCEEDED" -> VerifyStatus.EXCEEDED;
            default -> VerifyStatus.EXPIRED;
        };
    }

    /** 距次日 00:00 的秒数。与 {@code LocalDateTime.now()} 同一时区口径，compose 里 TZ=Asia/Shanghai。 */
    private static int secondsUntilNextMidnight(LocalDateTime now) {
        LocalDateTime next = now.toLocalDate().plusDays(1).atStartOfDay();
        return (int) Math.max(1, Duration.between(now, next).getSeconds());
    }

    public static String codeKey(String scene, String target) {
        return CODE_PREFIX + scene + ":" + target;
    }

    public static String coolKey(String scene, String target) {
        return COOL_PREFIX + scene + ":" + target;
    }

    public static String sendKey(String target, LocalDate day) {
        return SEND_PREFIX + target + ":" + day.format(DAY);
    }

    public static String ipKey(String ip) {
        return IP_PREFIX + ip;
    }

    /** 日志里不回显完整号码。 */
    private static String mask(String target) {
        if (target == null || target.length() < 7) {
            return "***";
        }
        return target.substring(0, 3) + "****" + target.substring(target.length() - 4);
    }
}
