package com.paylink.paylink_api.fraud;

import com.paylink.paylink_api.accounts.VerificationLevel;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Input of the fraud checks. spentToday is supplied by the caller (from the ledger)
 * so this module does not read wallet data itself.
 */
public record FraudCheckRequest(
        UUID accountId,
        VerificationLevel level,
        BigDecimal amount,
        BigDecimal spentToday,
        Instant at) {
}
