package com.paylink.paylink_api.payment.state;

public class FundsHeldState extends AbstractPaymentState {
    @Override
    public PaymentStatus status() {
        return PaymentStatus.FUNDS_HELD;
    }

    @Override
    public PaymentState sendToBiller() {
        return new SentToBillerState();
    }

    @Override
    public PaymentState reject() {
        return new RejectedState();
    }

    @Override
    public PaymentState refund() {
        return new RefundedState();
    }
}