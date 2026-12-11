package com.paylink.paylink_api.payment.state;

public class FailedState extends AbstractPaymentState {
    @Override
    public PaymentStatus status() {
        return PaymentStatus.FAILED;
    }

    @Override
    public PaymentState refund() {
        return new RefundedState();
    }
}