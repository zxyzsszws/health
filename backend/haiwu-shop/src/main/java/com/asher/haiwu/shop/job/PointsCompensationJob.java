package com.asher.haiwu.shop.job;

import com.asher.haiwu.common.mq.PointsMessageChannel;
import com.asher.haiwu.shop.support.PointsMessagePublisher;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * P5 · 积分消息补偿扫描（技术方案 §四：RabbitMQ 没有事务消息，漏发窗口由补偿兜底）。
 *
 * <p>「写业务」与「发消息」不原子，所以 {@code PointsMessagePublisher} 发送前先写挂账标记
 * {@code points:pending:{bizType}:{bizId}}，值就是消息体原文。本任务扫这些标记：
 * <ol>
 *   <li>user 侧幂等键 {@code points:change:{bizType}:{bizId}} 已存在 → 说明这条其实已落账，
 *       只是标记没删成（删标记时 Redis 抖动）→ 补删，不重投；</li>
 *   <li>幂等键不存在 → 按标记里的**原消息体**重投。回查订单会把「订单后来被改」的新值当成
 *       应发数，那是错账，所以只用存下来的原文。</li>
 * </ol>
 *
 * <p>为什么扫 Redis 而不是扫数据库：v1.5 没有幂等表（路线 §P5 明确「不新增幂等表」），
 * {@code POINT_RECORD} 也不存在。挂账标记的键基数等于「近 7 天有积分变动的订单数」，
 * SCAN 一轮很轻，而扫 {@code ORDER_MAIN} 要新增一条「积分已发放」的状态位，那是契约变更。
 *
 * <p>{@code fixedDelay} 不用 {@code fixedRate}：一轮时长不定，{@code fixedRate} 会在慢轮次上
 * 叠出并发执行，两个线程对同一个标记各投一次，虽然幂等键能兜住正确性，但会把 broker 打成
 * 重复消息的噪声源。
 *
 * <p>标记的 TTL 是 7 天（{@code PointsMessageChannel.PENDING_TTL_SECONDS}），比「补偿成功」
 * 需要的窗口长得多：本任务每 2 分钟一轮，broker 长时间不可用也能撑到恢复，不会静默丢发放。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "haiwu.mq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PointsCompensationJob {

    /**
     * 单轮上限。一轮 500 条已经远高于本地量级；留上限是因为重投是逐条 send，
     * 一次扫太多会把这一轮拖长到超过 broker 心跳，反而制造连接抖动。
     */
    private static final int BATCH_SIZE = 500;

    private final PointsMessagePublisher publisher;

    @Scheduled(initialDelayString = "PT45S", fixedDelayString = "PT2M")
    public void compensate() {
        List<String> keys = publisher.scanPendingKeys(BATCH_SIZE);
        if (keys.isEmpty()) {
            return;
        }
        int reapplied = 0;
        int republished = 0;
        int failed = 0;
        for (String key : keys) {
            String payload = publisher.readPending(key);
            if (payload == null) {
                // 读到键却取不到值：刚被消费方删掉，或 Redis 主从切换。下一轮重判即可。
                continue;
            }
            String[] biz = bizOf(key);
            if (biz.length == 2 && publisher.userSideAlreadyApplied(biz[0], biz[1])) {
                publisher.clearPending(key);
                reapplied++;
                continue;
            }
            if (publisher.republish(key, payload)) {
                republished++;
            } else {
                failed++;
            }
        }
        log.info("积分消息补偿扫描完成 scanned={} alreadyApplied={} republished={} pending={}",
            keys.size(), reapplied, republished, failed);
    }

    /**
     * 从键里取 bizType/bizId。键形状 {@code points:pending:{bizType}:{bizId}}，
     * 剥掉前缀后按**第一个**冒号切——bizId 是订单号，取值域里没有冒号，所以切一次就够。
     */
    private static String[] bizOf(String key) {
        String prefix = PointsMessageChannel.POINTS_PENDING_KEY_PREFIX;
        if (!key.startsWith(prefix)) {
            return new String[0];
        }
        String rest = key.substring(prefix.length());
        int sep = rest.indexOf(':');
        if (sep <= 0 || sep == rest.length() - 1) {
            return new String[0];
        }
        return new String[] {rest.substring(0, sep), rest.substring(sep + 1)};
    }
}
