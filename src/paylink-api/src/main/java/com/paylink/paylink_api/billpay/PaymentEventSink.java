package com.paylink.paylink_api.billpay;

import com.paylink.paylink_api.messaging.PaymentFinishedEvent;

/**
 * Observer hook: Payment Processing announces finished payments; Notifications and
 * Reconciliation subscribe through RabbitMQ. In tests a list collects the events.
 */
@FunctionalInterface
public interface PaymentEventSink {
    void publish(PaymentFinishedEvent event);
}
