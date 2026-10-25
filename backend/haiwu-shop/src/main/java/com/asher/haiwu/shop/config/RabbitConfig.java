package com.asher.haiwu.shop.config;

import com.asher.haiwu.common.mq.PointsMessageChannel;
import com.asher.haiwu.shop.support.ShopConfigSupport;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * P5 · RabbitMQ 拓扑（后端完整路线 §P5 / 技术方案 §四）。
 *
 * <p>两条链路。{@code haiwu.mq.enabled=false} 时本类整体不装配，两个使用方
 * （{@code PointsMessagePublisher} / {@code OrderDelaySupport}）静默退回 P1 的同步 Feign 与
 * 纯定时任务，服务照常起——与 {@code MediaService} 处理 {@code haiwu.media.enabled} 同一手法。
 * <ol>
 *   <li><b>积分异步化</b>：{@code haiwu.points.exchange} → {@code haiwu.points.change.queue}，
 *       消费方 haiwu-user。载荷直接复用 {@code PointsChangeRequest}：接口文档 §5.5 规则 #3
 *       定的就是「{@code PointsChangeRequest} 的字段形状即 MQ 消息体形状」，不另造 DTO。
 *       交换机与队列由**本服务单向声明**，user 只消费不声明，避免两边参数漂移。</li>
 *   <li><b>订单超时关单</b>：延迟队列（TTL + DLX）→ {@code haiwu.order.close.queue}，消费方是本服务。
 *       官方镜像不带 {@code delayed_message_exchange} 插件，延迟只能走 TTL + 死信。</li>
 * </ol>
 *
 * <p><b>延迟队列名里编了 TTL</b>（{@code .h31m}）。RabbitMQ 不允许用不同参数重复声明已存在的
 * 队列（channel 直接关掉），把 TTL 编进名字之后，将来调 {@link ShopConfigSupport#ORDER_HOLD_MINUTES}
 * 只是换一个新队列，不会在启动时炸；老队列由人工清理。
 *
 * <p>两个业务队列都挂 DLX 到各自的 {@code .dlq}：没有 DLQ，反序列化失败的消息会因
 * 「消费端无法 ack」被无限重投，把 CPU 打满；有了 DLQ，毒消息落进 DLQ 等人工，其余消息不受影响。
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "haiwu.mq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitConfig {

    // ---------- 订单超时关单（shop 私有，不进 common） ----------
    public static final String ORDER_DELAY_EXCHANGE = "haiwu.order.delay.exchange";
    public static final String ORDER_DELAY_ROUTING_KEY = "order.close.delay";
    public static final String ORDER_CLOSE_EXCHANGE = "haiwu.order.close.exchange";
    public static final String ORDER_CLOSE_QUEUE = "haiwu.order.close.queue";
    public static final String ORDER_CLOSE_ROUTING_KEY = "order.close";
    public static final String ORDER_CLOSE_DLX = "haiwu.order.close.dlx";
    public static final String ORDER_CLOSE_DLQ = "haiwu.order.close.queue.dlq";

    /**
     * 延迟队列 TTL（秒）：订单 hold 时长 + 60 秒缓冲。
     *
     * <p>缓冲不是可选项。消费端用 {@code closeByTimeout} 的 CAS 关单，不校验
     * {@code pay_deadline_at}；若消息比 deadline 早一毫秒到期，就会把一张仍可支付的订单提前关掉。
     * 多给 60 秒保证「消息到期」恒晚于「订单过期」，用户窗口内永远能付。
     */
    public static int delayTtlSeconds() {
        return ShopConfigSupport.ORDER_HOLD_MINUTES * 60 + 60;
    }

    /** 队列名里编 TTL，理由见类注释。 */
    public static String orderDelayQueueName() {
        return "haiwu.order.delay.queue.h" + delayTtlSeconds() / 60 + "m";
    }

    /**
     * 不注册 {@code MessageConverter}，消息载荷是**我们自己序列化的 JSON 文本**。
     *
     * <p>原因：{@code Jackson2JsonMessageConverter} 靠 {@code __TypeId__} 头还原对象，而默认
     * {@code DefaultClassMapper} 只信任 {@code java.lang} / {@code java.util}（实测常量在
     * spring-amqp 的 {@code TRUSTED_PACKAGES} 里），业务 DTO 解不出来会退化成 {@code LinkedHashMap}，
     * 消费端参数直接绑不上；把业务包加进 trustedPackages 又是一个新的踩坑面。
     * 用默认的 {@code SimpleMessageConverter} + 两端各自显式 {@code ObjectMapper} 读写最直白，
     * 且与接口文档 §5.5 规则 #3「{@code PointsChangeRequest} 的字段形状即消息体形状」同一口径。
     *
     * <p>publisher confirm 只保证「消息到了 broker」，不保证业务落库（技术方案 §四）。
     *
     * <p>{@code mandatory=true} 让无处可投的路由键回报 {@code basic.return} 而不是静默丢弃。
     * 两类失败都只打日志、不重投：confirm 回调跑在 IO 线程上，在里面重投会把回调线程变成业务线程，
     * broker 抖动时自我放大；重投的活由 {@code PointsCompensationJob} 与超时关单兜底扫描干。
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMandatory(true);
        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                log.error("RabbitMQ publisher confirm 失败，等补偿重投 corr={} cause={}", correlationData, cause);
            }
        });
        template.setReturnsCallback(returned -> log.error(
            "RabbitMQ 消息无处可投（basic.return），等补偿重投 exchange={} rk={} reply={}",
            returned.getExchange(), returned.getRoutingKey(), returned.getReplyText()));
        return template;
    }

    // ---------- 积分链路 ----------

    @Bean
    public DirectExchange pointsExchange() {
        return new DirectExchange(PointsMessageChannel.POINTS_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange pointsDlx() {
        return new DirectExchange(PointsMessageChannel.POINTS_DLX, true, false);
    }

    @Bean
    public Queue pointsDlq() {
        return QueueBuilder.durable(PointsMessageChannel.POINTS_DLQ).build();
    }

    @Bean
    public Binding pointsDlqBinding() {
        return BindingBuilder.bind(pointsDlq()).to(pointsDlx())
            .with(PointsMessageChannel.POINTS_ROUTING_KEY);
    }

    @Bean
    public Queue pointsQueue() {
        return QueueBuilder.durable(PointsMessageChannel.POINTS_QUEUE)
            .deadLetterExchange(PointsMessageChannel.POINTS_DLX)
            .deadLetterRoutingKey(PointsMessageChannel.POINTS_ROUTING_KEY)
            .build();
    }

    @Bean
    public Binding pointsBinding() {
        return BindingBuilder.bind(pointsQueue()).to(pointsExchange())
            .with(PointsMessageChannel.POINTS_ROUTING_KEY);
    }

    // ---------- 超时关单链路 ----------

    @Bean
    public DirectExchange orderDelayExchange() {
        return new DirectExchange(ORDER_DELAY_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange orderCloseExchange() {
        return new DirectExchange(ORDER_CLOSE_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange orderCloseDlx() {
        return new DirectExchange(ORDER_CLOSE_DLX, true, false);
    }

    @Bean
    public Queue orderCloseDlq() {
        return QueueBuilder.durable(ORDER_CLOSE_DLQ).build();
    }

    @Bean
    public Binding orderCloseDlqBinding() {
        return BindingBuilder.bind(orderCloseDlq()).to(orderCloseDlx()).with(ORDER_CLOSE_ROUTING_KEY);
    }

    /** 到期即死信转发到 {@code order.close.exchange}；本队列没有消费者。 */
    @Bean
    public Queue orderDelayQueue() {
        return QueueBuilder.durable(orderDelayQueueName())
            .ttl(delayTtlSeconds() * 1000)
            .deadLetterExchange(ORDER_CLOSE_EXCHANGE)
            .deadLetterRoutingKey(ORDER_CLOSE_ROUTING_KEY)
            .build();
    }

    @Bean
    public Binding orderDelayBinding() {
        return BindingBuilder.bind(orderDelayQueue()).to(orderDelayExchange()).with(ORDER_DELAY_ROUTING_KEY);
    }

    @Bean
    public Queue orderCloseQueue() {
        return QueueBuilder.durable(ORDER_CLOSE_QUEUE)
            .deadLetterExchange(ORDER_CLOSE_DLX)
            .deadLetterRoutingKey(ORDER_CLOSE_ROUTING_KEY)
            .build();
    }

    @Bean
    public Binding orderCloseBinding() {
        return BindingBuilder.bind(orderCloseQueue()).to(orderCloseExchange()).with(ORDER_CLOSE_ROUTING_KEY);
    }
}
