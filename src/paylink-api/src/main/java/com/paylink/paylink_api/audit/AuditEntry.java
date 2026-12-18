package com.paylink.paylink_api.audit;

import java.math.BigDecimal;
import java.time.Instant;

/** One audit record: who did what to which object, when, and why (FR-25). amount is null for non-money actions. */
public record AuditEntry(
        String actor,
        String action,
        String targetType,
        String targetId,
        BigDecimal amount,
        String reason,
        Instant at) {
}
