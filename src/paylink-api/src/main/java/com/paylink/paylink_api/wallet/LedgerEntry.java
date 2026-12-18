package com.paylink.paylink_api.wallet;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable ledger line. availableDelta and heldDelta are signed changes;
 * a wallet's balances are the sums of these deltas (FR-5). Never updated, never deleted.
 */
public record LedgerEntry(
        UUID id,
        UUID walletId,
        LedgerEntryType type,
        BigDecimal availableDelta,
        BigDecimal heldDelta,
        String reference,
        String actor,
        String reason,
        Instant createdAt) {
}
