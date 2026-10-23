package com.asher.haiwu.shop.support;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 订单号 / 支付流水号生成（API接口文档.md §1.7 / §1.4 第 3 条）。
 *
 * <p>格式 {@code HW + yyyyMMddHHmm + 6 位序列}，共 20 字符（{@code varchar(32)} 有余量）。
 * 序列号取 Redis {@code INCR}：**不能只靠时间保证唯一**，同一分钟内并发下单必须有单调递增的段。
 * 键按分钟分桶并带 2 分钟 TTL，过期的桶自然回收，不需要清理任务。
 *
 * <p>序列超出 6 位（同一分钟 100 万单）时取模回绕，此时 {@code uk_order_no} 会拦住重复并报
 * 唯一键冲突——宁可失败也不能发重号，所以不做静默截断。
 */
@Component
@RequiredArgsConstructor
public class OrderNoGenerator {

    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final String ORDER_SEQ_PREFIX = "shop:order:no:seq:";
    private static final String PAY_SEQ_PREFIX = "shop:pay:no:seq:";
    private static final String ORDER_PREFIX = "HW";
    private static final String PAY_PREFIX = "PAY";
    private static final int SEQUENCE_MOD = 1_000_000;
    private static final Duration BUCKET_TTL = Duration.ofMinutes(2);

    private final StringRedisTemplate redisTemplate;

    /** 订单号：{@code HW202610150912000123} */
    public String nextOrderNo() {
        String minute = LocalDateTime.now().format(MINUTE);
        return ORDER_PREFIX + minute + sequence(ORDER_SEQ_PREFIX + minute);
    }

    /** 支付流水号：{@code PAY202610150912000456}，与订单号同规则，前缀不同便于人工识别。 */
    public String nextPayNo() {
        String minute = LocalDateTime.now().format(MINUTE);
        return PAY_PREFIX + minute + sequence(PAY_SEQ_PREFIX + minute);
    }

    private String sequence(String key) {
        Long value = redisTemplate.opsForValue().increment(key);
        if (value == null) {
            throw new IllegalStateException("Redis INCR 返回 null，订单号无法生成 key=" + key);
        }
        // 首次自增才设 TTL：每个请求都 expire 会不断续命，桶就永远不回收了
        if (value == 1L) {
            redisTemplate.expire(key, BUCKET_TTL);
        }
        return String.format("%06d", value % SEQUENCE_MOD);
    }
}
