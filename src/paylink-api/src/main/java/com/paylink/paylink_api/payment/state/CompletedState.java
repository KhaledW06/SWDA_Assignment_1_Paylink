package com.paylink.paylink_api.payment.state;

public class CompletedState extends AbstractPaymentState {
    @Override
    public PaymentStatus status() {
        return PaymentStatus.COMPLETED;
    }

    @Override
    public PaymentState refund() {
        return new RefundedState();
    }
}