package com.paylink.paylink_api.payment.state;

public class RefundedState extends AbstractPaymentState {
    @Override
    public PaymentStatus status() {
        return PaymentStatus.REFUNDED;
    }
}