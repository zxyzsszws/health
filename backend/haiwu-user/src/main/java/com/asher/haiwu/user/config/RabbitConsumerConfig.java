package com.asher.haiwu.user.config;

import com.asher.haiwu.common.mq.PointsMessageChannel;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * P5 · 积分消息的消费侧拓扑（后端完整路线 §P5「积分发放异步化」）。
 *
 * <p>交换机/队列名与 DLX 参数全部取 {@link PointsMessageChannel}，**两个服务共用一份常量**，
 * 这是 user 侧也重复声明一遍而不会漂移的原因：声明是幂等的，只有参数不一致才会让 channel 关掉。
 * shop 起在前的时候这里等价于空操作；user 起在前则队列先存在，shop 的声明同样幂等。
 *
 * <p>消费确认走 {@code MANUAL}（见 application.yml 的 listener 配置）+ 业务唯一键幂等，
 * 与路线 §P5 的口径一致：ack 只在「落账成功」之后发生，落账抛异常就 nack 重投，
 * 重复投由 user 侧 {@code points:change:{bizType}:{bizId}} 幂等键吃掉。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "haiwu.mq", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RabbitConsumerConfig {

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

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
}
