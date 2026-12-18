package com.paylink.paylink_api.payment.state;

public class IllegalPaymentStateException extends   RuntimeException {
    private static final long serialVersionUID = 1L;

    public IllegalPaymentStateException(PaymentStatus current, PaymentStatus target) {
        super("Illegal payment state transition: " + current + " -> " + target);
    }
}