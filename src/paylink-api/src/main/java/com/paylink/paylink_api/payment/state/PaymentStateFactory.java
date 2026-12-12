package com.paylink.paylink_api.payment.state;

public final class PaymentStateFactory {

    private PaymentStateFactory() {
    }

    public static PaymentState fromStatus(PaymentStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("PaymentStatus must not be null");
        }
        return switch (status) {
            case INITIATED -> new InitiatedState();
            case FUNDS_HELD -> new FundsHeldState();
            case REJECTED -> new RejectedState();
            case SENT_TO_BILLER -> new SentToBillerState();
            case COMPLETED -> new CompletedState();
            case FAILED -> new FailedState();
            case UNKNOWN -> new UnknownState();
            case REFUNDED -> new RefundedState();
        };
    }
}