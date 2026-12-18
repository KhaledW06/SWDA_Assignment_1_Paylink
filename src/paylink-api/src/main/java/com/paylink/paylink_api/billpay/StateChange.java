package com.paylink.paylink_api.billpay;

import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.time.Instant;

/** One line of a payment's history, shown to support (FR-20). */
public record StateChange(PaymentStatus status, Instant at, String note) {
}
