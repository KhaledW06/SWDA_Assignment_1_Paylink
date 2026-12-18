package com.paylink.paylink_api.funds;

import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import com.paylink.paylink_api.payment.Payment;
import com.paylink.paylink_api.payment.state.IllegalPaymentStateException;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.InsufficientFundsException;
import com.paylink.paylink_api.wallet.WalletService;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Connects the payment state machine to the wallet ledger for the two money steps of a payment:
 * <ul>
 *   <li>reserve: Initiated -> FundsHeld when the hold succeeds, Initiated -> Rejected otherwise (hard case #4);</li>
 *   <li>refundFailed: Failed -> Refunded, hold released to available, customer told why (hard case #3).</li>
 * </ul>
 * The payment reference used on the ledger is the payment id.
 */
public class PaymentFundsService {

    private static final Logger log = LoggerFactory.getLogger(PaymentFundsService.class);

    private final WalletService wallets;
    private final RefundNotifier notifier;
    private final Clock clock;

    public PaymentFundsService(WalletService wallets, RefundNotifier notifier, Clock clock) {
        this.wallets = wallets;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** Holds amount + fee. The wallet lock guarantees the balance check and the hold are one step. */
    public PaymentStatus reserve(Payment payment, UUID walletId, BigDecimal total, String actor) {
        try {
            wallets.hold(walletId, reference(payment), total, actor);
            payment.holdFunds();
        } catch (InsufficientFundsException e) {
            payment.reject();
        }
        return payment.getStatus();
    }

    /**
     * Only a Failed payment can be refunded (Unknown is never refunded automatically, brief 2.5).
     * The state machine enforces that: refund() on any other state throws.
     */
    public PaymentStatus refundFailed(Payment payment, UUID walletId, UUID customerId, String reason, String actor) {
        if (payment.getStatus() != PaymentStatus.FAILED) {
            throw new IllegalPaymentStateException(payment.getStatus(), PaymentStatus.REFUNDED);
        }
        BigDecimal released = wallets.releaseHold(walletId, reference(payment), actor, reason).availableDelta();
        payment.refund();
        PaymentFinishedEvent event = new PaymentFinishedEvent(payment.getId(), reference(payment), customerId,
                "REFUNDED", reason, released, clock.instant());
        try {
            notifier.notify(event);
        } catch (RuntimeException e) {
            // Notifications retry on their own side; the refund must stand (hard case #5 rule).
            log.warn("Refund notification for {} could not be queued: {}", payment.getId(), e.getMessage());
        }
        return payment.getStatus();
    }

    private static String reference(Payment payment) {
        return payment.getId().toString();
    }
}
