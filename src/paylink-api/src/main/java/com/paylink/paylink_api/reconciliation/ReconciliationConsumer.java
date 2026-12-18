package com.paylink.paylink_api.reconciliation;

import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import com.paylink.paylink_api.messaging.RabbitConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;

/** Event-driven side of Reconciliation: consumes payment.* events from its own queue. */
public class ReconciliationConsumer {

    private final EventJournal journal;

    public ReconciliationConsumer(EventJournal journal) {
        this.journal = journal;
    }

    @RabbitListener(queues = RabbitConfig.RECONCILIATION_QUEUE)
    public void onPaymentFinished(PaymentFinishedEvent event) {
        journal.record(event);
    }
}
