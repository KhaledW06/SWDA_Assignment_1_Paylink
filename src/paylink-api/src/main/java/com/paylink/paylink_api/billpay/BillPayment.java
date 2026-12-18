package com.paylink.paylink_api.billpay;

import com.paylink.paylink_api.payment.Payment;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A bill payment: the team's Payment (State pattern) plus what orchestration needs around it.
 * The reference sent to the biller and written on the ledger is the payment id.
 * All changes go through BillPaymentService while holding this object's lock.
 */
public class BillPayment {

    private final Payment payment;
    private final UUID customerId;
    private final UUID agentId;
    private final UUID walletId;
    private final String billerCode;
    private final String serviceCode;
    private final String accountNumber;
    private final BigDecimal fee;
    private final BigDecimal total;
    private final List<StateChange> history = new ArrayList<>();
    private String reason;
    private int retryAttempts;

    BillPayment(Payment payment, UUID customerId, UUID agentId, UUID walletId, String billerCode,
                String serviceCode, String accountNumber, BigDecimal fee, BigDecimal total) {
        this.payment = payment;
        this.customerId = customerId;
        this.agentId = agentId;
        this.walletId = walletId;
        this.billerCode = billerCode;
        this.serviceCode = serviceCode;
        this.accountNumber = accountNumber;
        this.fee = fee;
        this.total = total;
    }

    public UUID id() {
        return payment.getId();
    }

    public String reference() {
        return payment.getId().toString();
    }

    public PaymentStatus status() {
        return payment.getStatus();
    }

    Payment payment() {
        return payment;
    }

    public UUID customerId() {
        return customerId;
    }

    public UUID agentId() {
        return agentId;
    }

    public UUID walletId() {
        return walletId;
    }

    public String billerCode() {
        return billerCode;
    }

    public String serviceCode() {
        return serviceCode;
    }

    public String accountNumber() {
        return accountNumber;
    }

    public BigDecimal amount() {
        return payment.getAmount();
    }

    public BigDecimal fee() {
        return fee;
    }

    public BigDecimal total() {
        return total;
    }

    public synchronized String reason() {
        return reason;
    }

    synchronized void reason(String reason) {
        this.reason = reason;
    }

    public synchronized int retryAttempts() {
        return retryAttempts;
    }

    synchronized int nextRetryAttempt() {
        return ++retryAttempts;
    }

    public synchronized List<StateChange> history() {
        return List.copyOf(history);
    }

    synchronized void record(Instant at, String note) {
        history.add(new StateChange(status(), at, note));
    }

    /** What the app shows the customer for the current state (hard case #2: "being processed"). */
    public String customerMessage() {
        return switch (status()) {
            case COMPLETED -> "Payment successful.";
            case REJECTED -> "Payment rejected: " + reason();
            case REFUNDED -> "Payment failed (" + reason() + "). " + total + " EGP is back in your wallet.";
            case FAILED -> "Payment failed: " + reason();
            case UNKNOWN, SENT_TO_BILLER -> "Your payment is being processed. The money stays reserved until the biller answers.";
            default -> "Payment in progress.";
        };
    }
}
