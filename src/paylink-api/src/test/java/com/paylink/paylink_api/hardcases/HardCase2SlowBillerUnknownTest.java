package com.paylink.paylink_api.hardcases;

import static com.paylink.paylink_api.billpay.PaymentFixture.electricity;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.PaymentFixture;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.WalletBalance;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Hard case #2: ElectroCo takes 12 seconds to answer (our timeout is 10 s; the adapter turns
 * that into TIMEOUT, see BillerAdaptersTest#slowBillerBecomesTimeoutNotAnException).
 * Required: payment becomes Unknown, customer is told it is being processed, money stays held.
 */
class HardCase2SlowBillerUnknownTest {

    private final PaymentFixture f = new PaymentFixture();

    private BillPayment timedOutPayment(Account sara) {
        f.electroCo.payAnswers.add(BillerResult.timeout());
        return f.payments.pay(electricity(sara.getId(), "350.00"), null);
    }

    @Test
    void timeoutLeavesThePaymentUnknownWithMoneyHeld() {
        Account sara = f.customer("1000.00");

        BillPayment p = timedOutPayment(sara);

        assertEquals(PaymentStatus.UNKNOWN, p.status());
        assertTrue(p.customerMessage().contains("being processed"));
        WalletBalance balance = f.balance(sara.getId());
        assertEquals(new BigDecimal("647.50"), balance.available());
        assertEquals(new BigDecimal("352.50"), balance.held());
        assertTrue(f.eventsFor(p.id()).isEmpty(), "no refund and no completion message yet");
    }

    @Test
    void reQueriedAfterOneFiveAndFifteenMinutesThenWaitsForReconciliation() {
        Account sara = f.customer("1000.00");
        BillPayment p = timedOutPayment(sara);

        f.clock.advance(Duration.ofSeconds(59));
        assertEquals(0, f.retries.runDue(f.clock.instant()), "nothing before 1 minute");
        f.clock.advance(Duration.ofSeconds(1));
        assertEquals(1, f.retries.runDue(f.clock.instant()));
        f.clock.advance(Duration.ofMinutes(5));
        assertEquals(1, f.retries.runDue(f.clock.instant()));
        f.clock.advance(Duration.ofMinutes(15));
        assertEquals(1, f.retries.runDue(f.clock.instant()));
        f.clock.advance(Duration.ofHours(1));
        assertEquals(0, f.retries.runDue(f.clock.instant()), "only 3 re-queries");

        assertEquals(3, f.electroCo.statusCalls.get());
        assertEquals(PaymentStatus.UNKNOWN, p.status(), "never refunded automatically");
        assertEquals(new BigDecimal("352.50"), f.balance(sara.getId()).held());
        assertTrue(p.history().get(p.history().size() - 1).note().contains("waiting for reconciliation"));
    }

    @Test
    void reQueryThatFindsThePaymentCompletesIt() {
        Account sara = f.customer("1000.00");
        BillPayment p = timedOutPayment(sara);
        f.electroCo.statusAnswers.add(BillerResult.confirmed());

        f.clock.advance(Duration.ofMinutes(1));
        f.retries.runDue(f.clock.instant());

        assertEquals(PaymentStatus.COMPLETED, p.status());
        assertEquals(new BigDecimal("0.00"), f.balance(sara.getId()).held());
        assertEquals("COMPLETED", f.eventsFor(p.id()).get(0).state());
    }
}
