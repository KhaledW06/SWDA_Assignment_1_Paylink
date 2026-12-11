package com.paylink.paylink_api.payment.state;

public enum PaymentStatus {
    INITIATED,
    FUNDS_HELD,
    REJECTED,
    SENT_TO_BILLER,
    COMPLETED,
    FAILED,
    UNKNOWN,
    REFUNDED
}

