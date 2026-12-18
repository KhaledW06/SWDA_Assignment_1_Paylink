package com.paylink.paylink_api.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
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

    // Events travel as JSON. Without this bean Spring falls back to SimpleMessageConverter, which
    // refuses the PaymentFinishedEvent record, so no event would ever leave the API
    // (PaymentEventSerializationTest).
    @Bean
    MessageConverter jsonMessageConverter() {
        // only our own event classes may be created from a message
        return new JacksonJsonMessageConverter("com.paylink.paylink_api.messaging");
    }
}
