package com.paylink.paylink_api.hardcases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.audit.AuditLog;
import com.paylink.paylink_api.funds.PaymentFundsService;
import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import com.paylink.paylink_api.payment.Payment;
import com.paylink.paylink_api.payment.state.IllegalPaymentStateException;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.LedgerEntryType;
import com.paylink.paylink_api.wallet.WalletBalance;
import com.paylink.paylink_api.wallet.WalletService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Hard case #3 (brief 2.7): AquaCo refuses with an error code.
 * Required: payment becomes Failed, hold is released, customer gets an SMS with a clear reason.
 *
 * The AquaCo adapter belongs to the Biller Integration module; here its refusal is the
 * input (error code + message) and this test checks what the money side does with it.
 */
class HardCase3BillerRefusalRefundTest {

    private static final BigDecimal TOTAL = new BigDecimal("122.50"); // 120.00 water bill + 2.50 fee

    private final Clock clock = Clock.systemUTC();
    private final WalletService wallets = new WalletService(new AuditLog(clock), clock, ZoneId.of("Africa/Cairo"));
    private final List<PaymentFinishedEvent> notifications = new ArrayList<>();
    private final PaymentFundsService funds = new PaymentFundsService(wallets, notifications::add, clock);

    private final UUID customerId = UUID.randomUUID();
    private UUID walletId;

    @BeforeEach
    void setUp() {
        walletId = wallets.openWallet(customerId).getId();
        wallets.topUp(walletId, new BigDecimal("500.00"), "CARD", "customer");
    }

    /** Simulates what the AquaCo mock answers when told to refuse: a SOAP fault with a code. */
    private record AquaCoFault(String code, String message) {
        String customerReason() {
            return "AquaCo refused the payment (" + code + "): " + message;
        }
    }

    private Payment paymentSentToAquaCo() {
        Payment payment = new Payment(UUID.randomUUID(), TOTAL);
        assertEquals(PaymentStatus.FUNDS_HELD, funds.reserve(payment, walletId, TOTAL, "payment-service"));
        payment.sendToBiller();
        return payment;
    }

    @Test
    void aquaCoRefusalEndsRefundedWithMoneyBackAndAClearSms() {
        Payment payment = paymentSentToAquaCo();
        assertEquals(new BigDecimal("122.50"), wallets.balance(walletId).held());

        AquaCoFault fault = new AquaCoFault("AQ-422", "Amount is above the bill amount");
        payment.markFailed();
        assertEquals(PaymentStatus.FAILED, payment.getStatus());

        PaymentStatus finalStatus = funds.refundFailed(payment, walletId, customerId,
                fault.customerReason(), "payment-service");

        // SentToBiller -> Failed -> Refunded
        assertEquals(PaymentStatus.REFUNDED, finalStatus);

        // Hold released: all 500.00 available again, nothing held
        WalletBalance balance = wallets.balance(walletId);
        assertEquals(new BigDecimal("500.00"), balance.available());
        assertEquals(new BigDecimal("0.00"), balance.held());

        // The release is a ledger entry, not an overwrite
        assertTrue(wallets.history(walletId).stream()
                .anyMatch(e -> e.type() == LedgerEntryType.RELEASE && e.reference().equals(payment.getId().toString())));

        // Customer notification queued with the clear reason
        assertEquals(1, notifications.size());
        PaymentFinishedEvent sms = notifications.get(0);
        assertEquals("REFUNDED", sms.state());
        assertEquals(customerId, sms.userId());
        assertEquals(new BigDecimal("122.50"), sms.amount());
        assertTrue(sms.reason().contains("AQ-422"), sms.reason());
        assertTrue(sms.reason().contains("above the bill amount"), sms.reason());
    }

    @Test
    void refundStandsEvenIfTheNotificationCannotBeQueued() {
        PaymentFundsService brokenSms = new PaymentFundsService(wallets, event -> {
            throw new IllegalStateException("broker down");
        }, clock);
        Payment payment = new Payment(UUID.randomUUID(), TOTAL);
        brokenSms.reserve(payment, walletId, TOTAL, "payment-service");
        payment.sendToBiller();
        payment.markFailed();

        assertEquals(PaymentStatus.REFUNDED,
                brokenSms.refundFailed(payment, walletId, customerId, "AquaCo refused", "payment-service"));
        assertEquals(new BigDecimal("500.00"), wallets.balance(walletId).available());
    }

    @Test
    void unknownPaymentIsNeverRefundedAutomatically() {
        Payment payment = paymentSentToAquaCo();
        payment.markUnknown();

        assertThrows(IllegalPaymentStateException.class,
                () -> funds.refundFailed(payment, walletId, customerId, "timeout", "payment-service"));
        assertEquals(new BigDecimal("122.50"), wallets.balance(walletId).held());
        assertTrue(notifications.isEmpty());
    }

    @Test
    void refundCannotRunTwice() {
        Payment payment = paymentSentToAquaCo();
        payment.markFailed();
        funds.refundFailed(payment, walletId, customerId, "AquaCo refused", "payment-service");

        assertThrows(IllegalPaymentStateException.class,
                () -> funds.refundFailed(payment, walletId, customerId, "again", "payment-service"));
        assertEquals(new BigDecimal("500.00"), wallets.balance(walletId).available());
    }
}
