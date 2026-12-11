package com.paylink.paylink_api.payment.state;

public class InitiatedState extends AbstractPaymentState {
    @Override
    public PaymentStatus status() {
        return PaymentStatus.INITIATED;
    }

    @Override
    public PaymentState holdFunds() {
        return new FundsHeldState();
    }

    @Override
    public PaymentState reject() {
        return new RejectedState();
    }
}