package com.paylink.paylink_api.payment.state;

public class SentToBillerState extends AbstractPaymentState {
    @Override
    public PaymentStatus status() {
        return PaymentStatus.SENT_TO_BILLER;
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