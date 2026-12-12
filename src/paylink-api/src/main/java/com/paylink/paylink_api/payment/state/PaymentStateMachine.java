package com.paylink.paylink_api.payment.state;

public class PaymentStateMachine {

    private PaymentState state;

    public PaymentStateMachine() {
        this.state = new InitiatedState();
    }

    public PaymentStateMachine(PaymentStatus initialStatus) {
        this.state = PaymentStateFactory.fromStatus(initialStatus);
    }

    public PaymentStatus currentStatus() {
        return state.status();
    }

    public PaymentState currentState() {
        return state;
    }

    public PaymentStatus holdFunds() {
        state = state.holdFunds();
        return currentStatus();
    }

    public PaymentStatus reject() {
        state = state.reject();
        return currentStatus();
    }

    public PaymentStatus sendToBiller() {
        state = state.sendToBiller();
        return currentStatus();
    }

    public PaymentStatus complete() {
        state = state.complete();
        return currentStatus();
    }

    public PaymentStatus markFailed() {
        state = state.markFailed();
        return currentStatus();
    }

    public PaymentStatus markUnknown() {
        state = state.markUnknown();
        return currentStatus();
    }

    public PaymentStatus refund() {
        state = state.refund();
        return currentStatus();
    }
}