package com.paylink.paylink_api.wallet;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/**
 * A wallet owns an append-only list of ledger entries. There is no balance field:
 * availableBalance() and heldBalance() are sums over the ledger (FR-5).
 * All writes go through WalletService while holding this wallet's monitor.
 */
public class Wallet {

    private final UUID id;
    private final UUID ownerId;
    private final List<LedgerEntry> entries = new ArrayList<>();

    Wallet(UUID id, UUID ownerId) {
        this.id = id;
        this.ownerId = ownerId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public synchronized BigDecimal availableBalance() {
        return sum(LedgerEntry::availableDelta);
    }

    public synchronized BigDecimal heldBalance() {
        return sum(LedgerEntry::heldDelta);
    }

    public synchronized List<LedgerEntry> entries() {
        return List.copyOf(entries);
    }

    /** Held amount still open for one payment reference (HOLD minus RELEASE/CHARGE). */
    synchronized BigDecimal openHold(String reference) {
        return entries.stream()
                .filter(e -> reference.equals(e.reference()))
                .map(LedgerEntry::heldDelta)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    synchronized boolean hasEntry(String reference, LedgerEntryType type) {
        return entries.stream().anyMatch(e -> e.type() == type && reference.equals(e.reference()));
    }

    synchronized void append(LedgerEntry entry) {
        entries.add(entry);
    }

    private BigDecimal sum(Function<LedgerEntry, BigDecimal> field) {
        return entries.stream().map(field).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }
}
