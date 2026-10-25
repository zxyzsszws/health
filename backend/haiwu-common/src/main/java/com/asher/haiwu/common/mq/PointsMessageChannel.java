package com.asher.haiwu.common.mq;

/**
 * P5 · 跨服务的消息与幂等键约定（后端完整路线 §P5 / API接口文档.md §5.5）。
 *
 * <p>放在 {@code haiwu-common} 而不是 shop 或 user 自己包里，理由只有一个：
 * 交换机名与积分幂等键**两边都要用**，写两份就会漂移。shop 的补偿扫描要判断
 * 「这条发放消息 user 侧到底消费了没有」，靠的就是查 user 自己写的那把键（见
 * {@link #pointsChangeKey}），字符串差一个冒号就会永远判成未消费。
 *
 * <p>队列/交换机名同时被 {@code RabbitConfig}（声明方，shop）与 {@code PointsChangeConsumer}
 * （消费方，user）引用，命名口径是 {@code haiwu.<域>.<用途>}。
 */
public final class PointsMessageChannel {

    /** 积分变动交换机（正数为发放、负数为回补，载荷就是 {@code PointsChangeRequest}）。 */
    public static final String POINTS_EXCHANGE = "haiwu.points.exchange";
    /** 积分变动队列；消费方 haiwu-user。 */
    public static final String POINTS_QUEUE = "haiwu.points.change.queue";
    public static final String POINTS_ROUTING_KEY = "points.change";
    /** 毒消息死信：反序列化失败或重试无望时落这里，等人工处理，不阻塞正常消息。 */
    public static final String POINTS_DLX = "haiwu.points.dlx";
    public static final String POINTS_DLQ = "haiwu.points.change.queue.dlq";

    /**
     * user 侧积分幂等键前缀，与 {@code RedisIdempotency.POINTS_CHANGE_PREFIX} 同一个值。
     *
     * <p>键形状：{@code points:change:{bizType}:{bizId}}（API接口文档.md §5.5）。
     */
    public static final String POINTS_CHANGE_KEY_PREFIX = "points:change:";

    /**
     * shop 侧「已发放、尚未确认消费」的挂账标记前缀。
     *
     * <p>键形状：{@code points:pending:{bizType}:{bizId}}。RabbitMQ 没有事务消息，
     * 「建单事务提交」与「消息进 broker」之间存在漏发窗口（技术方案 §四），这个键就是窗口的证据：
     * 发布前后各写一次，补偿扫描据此重投，消费成功后由 user 删掉。
     */
    public static final String POINTS_PENDING_KEY_PREFIX = "points:pending:";

    /** 挂账标记的存活时间：远大于消费重试需要，又不至于无界堆积。 */
    public static final long PENDING_TTL_SECONDS = 7 * 24 * 3600L;

    /** user 侧积分幂等键。 */
    public static String pointsChangeKey(String bizType, String bizId) {
        return POINTS_CHANGE_KEY_PREFIX + bizType + ":" + bizId;
    }

    /** shop 侧挂账标记键。 */
    public static String pointsPendingKey(String bizType, String bizId) {
        return POINTS_PENDING_KEY_PREFIX + bizType + ":" + bizId;
    }

    private PointsMessageChannel() {
    }
}
