package com.paylink.paylink_api.payment.state;

public class UnknownState extends AbstractPaymentState {
    @Override
    public PaymentStatus status() {
        return PaymentStatus.UNKNOWN;
    }

    @Override
    public PaymentState complete() {
        return new CompletedState();
    }

    @Override
    public PaymentState markFailed() {
        return new FailedState();
    }

    @Override
    public PaymentState markUnknown() {
        return new UnknownState();
    }
}