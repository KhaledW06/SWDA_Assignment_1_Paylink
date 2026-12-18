package com.paylink.paylink_api.funds;

import com.paylink.paylink_api.messaging.PaymentFinishedEvent;

/**
 * Port to the Notifications module. The default adapter publishes to RabbitMQ;
 * tests plug in a recorder. Notification failures must never undo a refund.
 */
@FunctionalInterface
public interface RefundNotifier {

    void notify(PaymentFinishedEvent event);
}
