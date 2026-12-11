package com.paylink.paylink_api.payment.state;

public class RejectedState extends AbstractPaymentState {
    @Override
    public PaymentStatus status() {
        return PaymentStatus.REJECTED;
    }
}