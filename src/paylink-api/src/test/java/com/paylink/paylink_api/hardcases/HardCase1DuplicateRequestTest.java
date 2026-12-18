package com.paylink.paylink_api.hardcases;

import static com.paylink.paylink_api.billpay.PaymentFixture.electricity;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.PaymentFixture;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/**
 * Hard case #1: the app sends the same payment twice because the network was slow.
 * Required: one payment, one charge; the second request returns the first result.
 */
class HardCase1DuplicateRequestTest {

    private final PaymentFixture f = new PaymentFixture();

    @Test
    void retryWithTheSameKeyReturnsTheFirstPaymentAndChargesOnce() {
        Account sara = f.customer("1000.00");

        BillPayment first = f.payments.pay(electricity(sara.getId(), "350.00"), "key-123");
        BillPayment second = f.payments.pay(electricity(sara.getId(), "350.00"), "key-123");

        assertSame(first, second);
        assertEquals(1, f.electroCo.payCalls.get());
        assertEquals(new BigDecimal("647.50"), f.balance(sara.getId()).available());
    }

    @Test
    void bothCopiesArrivingAtTheSameMomentStillChargeOnce() throws Exception {
        Account sara = f.customer("1000.00");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<BillPayment>> results = new ArrayList<>();
        Callable<BillPayment> call = () -> {
            start.await();
            return f.payments.pay(electricity(sara.getId(), "350.00"), "same-key");
        };
        for (int i = 0; i < 8; i++) {
            results.add(pool.submit(call));
        }
        start.countDown();

        BillPayment firstResult = results.get(0).get();
        for (Future<BillPayment> r : results) {
            assertSame(firstResult, r.get());
        }
        pool.shutdown();
        assertEquals(1, f.electroCo.payCalls.get());
        assertEquals(new BigDecimal("647.50"), f.balance(sara.getId()).available());
    }

    @Test
    void reusingAKeyForADifferentPaymentIsRefused() {
        Account sara = f.customer("1000.00");
        f.payments.pay(electricity(sara.getId(), "350.00"), "key-1");

        assertThrows(IllegalStateException.class, () -> f.payments.pay(electricity(sara.getId(), "100.00"), "key-1"));
        assertEquals(1, f.electroCo.payCalls.get());
    }
}
