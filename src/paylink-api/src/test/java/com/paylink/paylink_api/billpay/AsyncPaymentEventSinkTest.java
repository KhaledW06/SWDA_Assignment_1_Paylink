package com.paylink.paylink_api.billpay;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Publishing a finished payment must never hold up the payment request: with RabbitMQ down,
 * every connection attempt took up to 2.5 s on the request thread (load test, 2026-12-18).
 */
class AsyncPaymentEventSinkTest {

    private AsyncPaymentEventSink sink;

    @AfterEach
    void stop() {
        sink.shutdown();
    }

    @Test
    void publishReturnsAtOnceEvenWhenTheBrokerHangs() throws Exception {
        CountDownLatch brokerRecovers = new CountDownLatch(1);
        List<PaymentFinishedEvent> delivered = new CopyOnWriteArrayList<>();
        sink = new AsyncPaymentEventSink(event -> {
            await(brokerRecovers);
            delivered.add(event);
        }, 100);

        long start = System.nanoTime();
        sink.publish(event("PL-1"));
        long tookMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        assertThat(tookMs).isLessThan(100);
        assertThat(delivered).isEmpty();

        brokerRecovers.countDown();
        sink.shutdown();
        assertThat(delivered).extracting(PaymentFinishedEvent::reference).containsExactly("PL-1");
    }

    @Test
    void aFailingPublishIsLoggedNotThrown() {
        sink = new AsyncPaymentEventSink(event -> {
            throw new IllegalStateException("broker down");
        }, 100);

        assertThatCode(() -> sink.publish(event("PL-2"))).doesNotThrowAnyException();
    }

    @Test
    void whenTheQueueIsFullTheEventIsDroppedAndThePaymentGoesOn() {
        CountDownLatch never = new CountDownLatch(1);
        sink = new AsyncPaymentEventSink(event -> await(never), 1);

        assertThatCode(() -> {
            for (int i = 0; i < 5; i++) {
                sink.publish(event("PL-" + i));
            }
        }).doesNotThrowAnyException();
        assertThat(sink.dropped()).isGreaterThanOrEqualTo(3);
        never.countDown();
    }

    private static PaymentFinishedEvent event(String reference) {
        return new PaymentFinishedEvent(UUID.randomUUID(), reference, UUID.randomUUID(), "COMPLETED", null,
                new BigDecimal("100.00"), Instant.parse("2026-12-18T10:00:00Z"));
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
