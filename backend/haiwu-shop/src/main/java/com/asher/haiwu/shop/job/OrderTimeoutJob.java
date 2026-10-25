package com.asher.haiwu.shop.job;

import com.asher.haiwu.shop.appservice.OrderAppService;
import com.asher.haiwu.shop.mapper.OrderMainMapper;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 超时关单（API接口文档.md §5.6：每分钟一次）。
 *
 * <p><b>P5 之后的定位：补偿兜底，不是主路径。</b>路线 §P5 把主路径改成 TTL + 死信交换机
 * （{@code OrderDelaySupport} 投递 → {@code OrderCloseConsumer} 执行），本任务负责扫
 * {@code pending_pay} 且 {@code pay_deadline_at} 已过期的记录。为什么不删掉它：MQ 没有事务消息，
 * 「建单提交」与「消息进 broker」之间有漏发窗口，broker 不可用、消息落进 DLQ 等情况下，
 * 只有这条扫描能保证一张过期单不会永远开着占库存。
 *
 * <p>兜底直接关单而不再「重投一条延迟消息」：延迟队列的 TTL 是**队列级固定**的 31 分钟
 * （官方镜像不带 delayed_message_exchange 插件，同一队列只能同一个 TTL），重投等于把关单再推后
 * 31 分钟，一个本该分钟级收敛的兜底会变成小时级，失去兜底的意义。两条路径最终都落到
 * {@code closeByTimeout} 的同一把 CAS，重复执行只是影响 0 行。
 *
 * <p>扫描与关闭是两件事：{@link OrderMainMapper#findTimeoutIds} 只取 id（走
 * {@code idx_status_deadline}），关闭逐单走 {@link OrderAppService#closeByTimeout} 的 CAS +
 * 库存回补 + 积分回补。**不能用一条批量 UPDATE 关单**——那样库存回补只能靠再查一遍，
 * 中间插入的支付回调会与回补互相踩。
 *
 * <p>{@code fixedDelay} 而不是 {@code fixedRate}：一轮扫描耗时不定，{@code fixedRate} 会在
 * 慢轮次上叠出并发执行。{@code initialDelay} 留 30 秒，避免应用刚起、连接池与 Redis 还没热
 * 就冲进第一批订单。
 *
 * <p>单轮上限 200 单：一次扫太多会长时间占用连接池，剩下的下一分钟继续。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutJob {

    private static final int BATCH_SIZE = 200;
    private static final long INTERVAL_MS = 60_000L;
    private static final long INITIAL_DELAY_MS = 30_000L;

    private final OrderMainMapper orderMainMapper;
    private final OrderAppService orderAppService;

    @Scheduled(fixedDelay = INTERVAL_MS, initialDelay = INITIAL_DELAY_MS)
    public void closeTimeoutOrders() {
        List<Long> ids = orderMainMapper.findTimeoutIds(LocalDateTime.now(), BATCH_SIZE);
        if (ids.isEmpty()) {
            return;
        }
        int closed = 0;
        for (Long id : ids) {
            try {
                if (orderAppService.closeByTimeout(id)) {
                    closed++;
                }
            } catch (RuntimeException e) {
                // 单条失败不影响同批其他订单；下一分钟会重新扫到它
                log.error("超时关单失败 orderId={} err={}", id, e.toString());
            }
        }
        log.info("超时关单扫描完成 命中={} 关闭={}", ids.size(), closed);
    }
}
