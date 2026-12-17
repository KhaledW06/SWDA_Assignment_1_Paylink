package com.paylink.paylink_api.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentFinishedEvent(
        UUID paymentId,
        String reference,
        UUID userId,
        String state,        // COMPLETED, REJECTED or REFUNDED
        String reason,       // null when Completed
        BigDecimal amount,   // money is BigDecimal, never double
        Instant occurredAt
) {}
