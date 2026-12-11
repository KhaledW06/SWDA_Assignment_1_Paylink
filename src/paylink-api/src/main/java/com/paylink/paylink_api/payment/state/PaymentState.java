package com.paylink.paylink_api.payment.state;

public interface PaymentState {
    PaymentStatus status();

    PaymentState holdFunds();
    PaymentState reject();
    PaymentState sendToBiller();
    PaymentState complete();
    PaymentState markFailed();
    PaymentState markUnknown();
    PaymentState refund();
}
