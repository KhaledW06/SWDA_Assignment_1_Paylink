package com.paylink.paylink_api.wallet;

import java.math.BigDecimal;
import java.util.UUID;

/** Read model for FR-3: both balances, computed from the ledger. */
public record WalletBalance(UUID walletId, UUID ownerId, BigDecimal available, BigDecimal held) {
}
