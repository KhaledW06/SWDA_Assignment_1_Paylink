package com.paylink.paylink_api.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "paylink.events";
    public static final String NOTIFICATIONS_QUEUE = "notifications.queue";
    public static final String RECONCILIATION_QUEUE = "reconciliation.queue";

    @Bean
    TopicExchange paylinkExchange() {
        return new TopicExchange(EXCHANGE);
    }

    @Bean
    Queue notificationsQueue() {
        return QueueBuilder.durable(NOTIFICATIONS_QUEUE).build();
    }

    @Bean
    Queue reconciliationQueue() {
        return QueueBuilder.durable(RECONCILIATION_QUEUE).build();
    }

    // every routing key that starts with "payment." goes to both queues
    @Bean
    Binding notificationsBinding() {
        return BindingBuilder.bind(notificationsQueue()).to(paylinkExchange()).with("payment.*");
    }

    @Bean
    Binding reconciliationBinding() {
        return BindingBuilder.bind(reconciliationQueue()).to(paylinkExchange()).with("payment.*");
    }

    // send messages as JSON instead of Java serialization
    @Bean
    MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
