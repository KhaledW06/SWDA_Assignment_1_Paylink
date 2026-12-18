package com.paylink.paylink_api.hardcases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.audit.AuditLog;
import com.paylink.paylink_api.funds.PaymentFundsService;
import com.paylink.paylink_api.payment.Payment;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.WalletBalance;
import com.paylink.paylink_api.wallet.WalletService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/**
 * Hard case #4 (brief 2.7): two payments from the same wallet arrive at the same moment
 * and the balance covers only one. Required: one succeeds, the other is Rejected, and the
 * balance never goes negative. Threads are released together by a latch to force the race.
 */
class HardCase4ConcurrentPaymentsTest {

    private static final BigDecimal TOTAL = new BigDecimal("352.50");

    private final Clock clock = Clock.systemUTC();

    private PaymentStatus[] raceTwoPayments(WalletService wallets, PaymentFundsService funds, UUID walletId)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<PaymentStatus>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Payment payment = new Payment(UUID.randomUUID(), TOTAL);
                results.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return funds.reserve(payment, walletId, TOTAL, "payment-service");
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            go.countDown();
            return new PaymentStatus[] {results.get(0).get(5, TimeUnit.SECONDS), results.get(1).get(5, TimeUnit.SECONDS)};
        } finally {
            pool.shutdownNow();
        }
    }

    @RepeatedTest(50)
    void oneSucceedsOneIsRejectedAndBalanceNeverGoesNegative() throws Exception {
        WalletService wallets = new WalletService(new AuditLog(clock), clock, ZoneId.of("Africa/Cairo"));
        PaymentFundsService funds = new PaymentFundsService(wallets, event -> { }, clock);
        UUID walletId = wallets.openWallet(UUID.randomUUID()).getId();
        wallets.topUp(walletId, new BigDecimal("400.00"), "CARD", "customer"); // covers one payment only

        PaymentStatus[] statuses = raceTwoPayments(wallets, funds, walletId);

        long held = List.of(statuses).stream().filter(s -> s == PaymentStatus.FUNDS_HELD).count();
        long rejected = List.of(statuses).stream().filter(s -> s == PaymentStatus.REJECTED).count();
        assertEquals(1, held, "exactly one payment holds funds");
        assertEquals(1, rejected, "the other payment is Rejected");

        WalletBalance balance = wallets.balance(walletId);
        assertTrue(balance.available().signum() >= 0, "available never negative: " + balance.available());
        assertEquals(new BigDecimal("47.50"), balance.available());
        assertEquals(new BigDecimal("352.50"), balance.held());
    }

    @Test
    void manyConcurrentPaymentsNeverOverdrawTheWallet() throws Exception {
        WalletService wallets = new WalletService(new AuditLog(clock), clock, ZoneId.of("Africa/Cairo"));
        PaymentFundsService funds = new PaymentFundsService(wallets, event -> { }, clock);
        UUID walletId = wallets.openWallet(UUID.randomUUID()).getId();
        wallets.topUp(walletId, new BigDecimal("1000.00"), "CARD", "customer"); // room for exactly 2

        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<PaymentStatus>> results = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                Payment payment = new Payment(UUID.randomUUID(), TOTAL);
                results.add(pool.submit(() -> {
                    go.await();
                    return funds.reserve(payment, walletId, TOTAL, "payment-service");
                }));
            }
            go.countDown();
            int succeeded = 0;
            for (Future<PaymentStatus> result : results) {
                if (result.get(5, TimeUnit.SECONDS) == PaymentStatus.FUNDS_HELD) {
                    succeeded++;
                }
            }
            assertEquals(2, succeeded);
        } finally {
            pool.shutdownNow();
        }

        WalletBalance balance = wallets.balance(walletId);
        assertEquals(new BigDecimal("295.00"), balance.available());
        assertEquals(new BigDecimal("705.00"), balance.held());
    }
}
