package com.paylink.paylink_api.payment;

import com.paylink.paylink_api.payment.state.PaymentStateMachine;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;

public class Payment {

    private final UUID id;
    private final BigDecimal amount;
    private final PaymentStateMachine stateMachine;

    public Payment(UUID id, BigDecimal amount) {
        this.id = id;
        this.amount = amount;
        this.stateMachine = new PaymentStateMachine();
    }

    public Payment(UUID id, BigDecimal amount, PaymentStatus status) {
        this.id = id;
        this.amount = amount;
        this.stateMachine = new PaymentStateMachine(status);
    }

    public UUID getId() {
        return id;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PaymentStatus getStatus() {
        return stateMachine.currentStatus();
    }

    public void holdFunds() {
        stateMachine.holdFunds();
    }

    public void reject() {
        stateMachine.reject();
    }

    public void sendToBiller() {
        stateMachine.sendToBiller();
    }

    public void complete() {
        stateMachine.complete();
    }

    public void markFailed() {
        stateMachine.markFailed();
    }

    public void markUnknown() {
        stateMachine.markUnknown();
    }

    public void refund() {
        stateMachine.refund();
    }
}