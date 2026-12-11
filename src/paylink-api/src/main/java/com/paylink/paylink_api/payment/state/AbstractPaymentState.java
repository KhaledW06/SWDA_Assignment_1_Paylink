package com.paylink.paylink_api.payment.state;

public abstract class AbstractPaymentState implements PaymentState{
    protected IllegalPaymentStateException illegal(PaymentStatus target) {
        return new IllegalPaymentStateException(status(), target);
    }

    @Override
    public PaymentState holdFunds() {
        throw illegal(PaymentStatus.FUNDS_HELD);
    }

    @Override
    public PaymentState reject() {
        throw illegal(PaymentStatus.REJECTED);
    }

    @Override
    public PaymentState sendToBiller() {
        throw illegal(PaymentStatus.SENT_TO_BILLER);
    }

    @Override
    public PaymentState complete() {
        throw illegal(PaymentStatus.COMPLETED);
    }

    @Override
    public PaymentState markFailed() {
        throw illegal(PaymentStatus.FAILED);
    }

    @Override
    public PaymentState markUnknown() {
        throw illegal(PaymentStatus.UNKNOWN);
    }

    @Override
    public PaymentState refund() {
        throw illegal(PaymentStatus.REFUNDED);
    }
}
