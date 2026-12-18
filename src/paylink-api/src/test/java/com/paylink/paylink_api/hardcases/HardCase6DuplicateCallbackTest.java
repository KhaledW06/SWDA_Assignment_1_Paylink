package com.paylink.paylink_api.hardcases;

import static com.paylink.paylink_api.billpay.PaymentFixture.topUp;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.BillPaymentService.CallbackOutcome;
import com.paylink.paylink_api.billpay.PaymentFixture;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.LedgerEntryType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/**
 * Hard case #6: TopUpNet calls the callback twice with "success".
 * Required: payment completes once; the second callback is ignored and logged.
 */
class HardCase6DuplicateCallbackTest {

    private final PaymentFixture f = new PaymentFixture();

    private BillPayment acceptedTopUp(Account sara) {
        f.topUpNet.payAnswers.add(BillerResult.pending());
        BillPayment p = f.payments.pay(topUp(sara.getId(), "100.00"), null);
        assertEquals(PaymentStatus.SENT_TO_BILLER, p.status());
        return p;
    }

    private long charges(Account sara) {
        return f.wallets.history(f.wallets.walletOf(sara.getId()).getId()).stream()
                .filter(e -> e.type() == LedgerEntryType.CHARGE).count();
    }

    @Test
    void secondSuccessCallbackIsIgnoredAndLogged() {
        Account sara = f.customer("500.00");
        BillPayment p = acceptedTopUp(sara);

        assertEquals(CallbackOutcome.APPLIED, f.payments.onCallback(p.reference(), true, null));
        assertEquals(CallbackOutcome.DUPLICATE_IGNORED, f.payments.onCallback(p.reference(), true, null));

        assertEquals(PaymentStatus.COMPLETED, p.status());
        assertEquals(1, charges(sara));
        assertEquals(1, f.eventsFor(p.id()).size(), "one SMS, not two");
        // 100.00 + 1.5% fee (1.50) = 101.50 charged once
        assertEquals(new BigDecimal("398.50"), f.balance(sara.getId()).available());
        assertTrue(p.history().stream().anyMatch(h -> h.note().contains("Duplicate callback")));
    }

    @Test
    void twoCallbacksAtTheSameMomentCompleteOnce() throws Exception {
        Account sara = f.customer("500.00");
        BillPayment p = acceptedTopUp(sara);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<CallbackOutcome>> outcomes = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            outcomes.add(pool.submit(() -> {
                start.await();
                return f.payments.onCallback(p.reference(), true, null);
            }));
        }
        start.countDown();

        List<CallbackOutcome> results = new ArrayList<>();
        for (Future<CallbackOutcome> o : outcomes) {
            results.add(o.get());
        }
        pool.shutdown();
        assertTrue(results.contains(CallbackOutcome.APPLIED));
        assertTrue(results.contains(CallbackOutcome.DUPLICATE_IGNORED));
        assertEquals(1, charges(sara));
    }

    @Test
    void lateFailedCallbackAfterSuccessCannotRefund() {
        Account sara = f.customer("500.00");
        BillPayment p = acceptedTopUp(sara);
        f.payments.onCallback(p.reference(), true, null);

        assertEquals(CallbackOutcome.DUPLICATE_IGNORED, f.payments.onCallback(p.reference(), false, "failed"));

        assertEquals(PaymentStatus.COMPLETED, p.status());
        assertEquals(new BigDecimal("398.50"), f.balance(sara.getId()).available());
    }
}
