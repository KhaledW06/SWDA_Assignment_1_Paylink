package com.paylink.paylink_api.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * The event must be converted by the RabbitTemplate the application really uses. Without a JSON
 * converter, Spring's default converter refuses the record, every publish fails, and Notifications
 * and Reconciliation never receive an event (the payment itself still completes, so no other
 * test notices).
 */
@SpringBootTest
class PaymentEventSerializationTest {

    @Autowired
    RabbitTemplate rabbitTemplate;

    @Test
    void finishedPaymentEventSurvivesTheTripThroughTheBroker() {
        PaymentFinishedEvent event = new PaymentFinishedEvent(UUID.randomUUID(), "PL-2026-000123",
                UUID.randomUUID(), "COMPLETED", null, new BigDecimal("352.50"),
                Instant.parse("2026-12-18T10:15:30Z"));

        Message message = rabbitTemplate.getMessageConverter().toMessage(event, new MessageProperties());
        Object back = rabbitTemplate.getMessageConverter().fromMessage(message);

        assertThat(message.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(back).isEqualTo(event);
    }
}
