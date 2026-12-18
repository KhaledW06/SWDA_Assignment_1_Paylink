package com.paylink.paylink_api.billpay;

import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hands finished-payment events to a background thread, so a slow or unreachable broker never
 * holds up the payment request (Observer side of brief 2.7, hard case #5). The queue is bounded:
 * when it is full the event is dropped and counted, and the payment still completes. A
 * transactional outbox (ADR 0002) would remove that loss; it is listed as the next step.
 */
public class AsyncPaymentEventSink implements PaymentEventSink {

    private static final Logger log = LoggerFactory.getLogger(AsyncPaymentEventSink.class);

    private final PaymentEventSink delegate;
    private final ThreadPoolExecutor executor;
    private final AtomicLong dropped = new AtomicLong();

    public AsyncPaymentEventSink(PaymentEventSink delegate, int queueCapacity) {
        this.delegate = delegate;
        this.executor = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity), runnable -> {
                    Thread thread = new Thread(runnable, "payment-events");
                    thread.setDaemon(true);
                    return thread;
                });
    }

    @Override
    public void publish(PaymentFinishedEvent event) {
        try {
            executor.execute(() -> send(event));
        } catch (RejectedExecutionException e) {
            dropped.incrementAndGet();
            log.warn("Event queue full, dropped {} for {}", event.state(), event.reference());
        }
    }

    private void send(PaymentFinishedEvent event) {
        try {
            delegate.publish(event);
        } catch (RuntimeException e) {
            log.warn("Could not publish {} for {}: {}", event.state(), event.reference(), e.getMessage());
        }
    }

    /** Events dropped because the queue was full. */
    public long dropped() {
        return dropped.get();
    }

    /** Sends what is already queued (up to 10 s), then stops. */
    public void shutdown() {
        executor.shutdown();
        try {
            executor.awaitTermination(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
