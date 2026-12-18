package com.paylink.paylink_api.wallet;

import com.paylink.paylink_api.audit.AuditLog;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Public entry point of the wallet half of Accounts and Wallet.
 * Every money movement: (1) takes the wallet lock, (2) checks the rule,
 * (3) appends one immutable ledger entry, (4) writes an audit record (FR-25).
 * The lock makes "check balance then hold" atomic, so two payments racing on
 * the same wallet can never push the available balance below zero (hard case #4).
 */
public class WalletService {

    private static final String AUDIT_TARGET = "WALLET";

    private final Map<UUID, Wallet> walletsById = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> walletIdByOwner = new ConcurrentHashMap<>();
    private final AuditLog auditLog;
    private final Clock clock;
    private final ZoneId businessZone;

    public WalletService(AuditLog auditLog, Clock clock, ZoneId businessZone) {
        this.auditLog = auditLog;
        this.clock = clock;
        this.businessZone = businessZone;
    }

    public Wallet openWallet(UUID ownerId) {
        UUID walletId = walletIdByOwner.computeIfAbsent(ownerId, owner -> {
            Wallet wallet = new Wallet(UUID.randomUUID(), owner);
            walletsById.put(wallet.getId(), wallet);
            return wallet.getId();
        });
        return walletsById.get(walletId);
    }

    public Wallet get(UUID walletId) {
        Wallet wallet = walletsById.get(walletId);
        if (wallet == null) {
            throw new NoSuchElementException("Wallet not found: " + walletId);
        }
        return wallet;
    }

    public Wallet walletOf(UUID ownerId) {
        UUID walletId = walletIdByOwner.get(ownerId);
        if (walletId == null) {
            throw new NoSuchElementException("No wallet for account: " + ownerId);
        }
        return get(walletId);
    }

    public WalletBalance balance(UUID walletId) {
        Wallet wallet = get(walletId);
        synchronized (wallet) {
            return new WalletBalance(wallet.getId(), wallet.getOwnerId(),
                    wallet.availableBalance(), wallet.heldBalance());
        }
    }

    public List<LedgerEntry> history(UUID walletId) {
        return get(walletId).entries();
    }

    /** FR-4: simulated card or agent cash top-up. */
    public LedgerEntry topUp(UUID walletId, BigDecimal amount, String source, String actor) {
        BigDecimal value = positive(amount);
        Wallet wallet = get(walletId);
        synchronized (wallet) {
            return move(wallet, LedgerEntryType.TOP_UP, value, BigDecimal.ZERO,
                    null, actor, "Top-up via " + source);
        }
    }

    /**
     * FR-12: moves amount from available to held for one payment reference.
     * Calling it again with the same reference returns the existing hold (no double hold).
     */
    public LedgerEntry hold(UUID walletId, String reference, BigDecimal amount, String actor) {
        BigDecimal value = positive(amount);
        requireReference(reference);
        Wallet wallet = get(walletId);
        synchronized (wallet) {
            if (wallet.hasEntry(reference, LedgerEntryType.HOLD)) {
                return wallet.entries().stream()
                        .filter(e -> e.type() == LedgerEntryType.HOLD && reference.equals(e.reference()))
                        .findFirst()
                        .orElseThrow();
            }
            BigDecimal available = wallet.availableBalance();
            if (available.compareTo(value) < 0) {
                throw new InsufficientFundsException(value, available);
            }
            return move(wallet, LedgerEntryType.HOLD, value.negate(), value,
                    reference, actor, "Hold for payment " + reference);
        }
    }

    /** FR-12: a failed payment's hold goes back to available (Failed -> Refunded). */
    public LedgerEntry releaseHold(UUID walletId, String reference, String actor, String reason) {
        requireReference(reference);
        Wallet wallet = get(walletId);
        synchronized (wallet) {
            BigDecimal open = requireOpenHold(wallet, reference);
            return move(wallet, LedgerEntryType.RELEASE, open, open.negate(), reference, actor, reason);
        }
    }

    /** Biller confirmed: the held money leaves the wallet for good. */
    public LedgerEntry captureHold(UUID walletId, String reference, String actor) {
        requireReference(reference);
        Wallet wallet = get(walletId);
        synchronized (wallet) {
            BigDecimal open = requireOpenHold(wallet, reference);
            return move(wallet, LedgerEntryType.CHARGE, BigDecimal.ZERO, open.negate(),
                    reference, actor, "Biller confirmed payment " + reference);
        }
    }

    /** Credits PayLink's fee wallet or an agent's commission wallet (FR-16, FR-17). */
    public LedgerEntry credit(UUID walletId, LedgerEntryType type, String reference, BigDecimal amount,
                              String actor, String reason) {
        if (type != LedgerEntryType.FEE_INCOME && type != LedgerEntryType.COMMISSION
                && type != LedgerEntryType.REFUND) {
            throw new IllegalArgumentException("credit() only accepts FEE_INCOME, COMMISSION or REFUND");
        }
        BigDecimal value = money(amount);
        if (value.signum() < 0) {
            throw new IllegalArgumentException("Credit amount cannot be negative");
        }
        Wallet wallet = get(walletId);
        synchronized (wallet) {
            return move(wallet, type, value, BigDecimal.ZERO, reference, actor, reason);
        }
    }

    /**
     * Amount committed to payments today in the business time zone: holds minus released holds.
     * Used by the daily limit fraud rule.
     */
    public BigDecimal spentToday(UUID ownerId) {
        UUID walletId = walletIdByOwner.get(ownerId);
        if (walletId == null) {
            return money(BigDecimal.ZERO);
        }
        LocalDate today = LocalDate.now(clock.withZone(businessZone));
        return get(walletId).entries().stream()
                .filter(e -> e.createdAt().atZone(businessZone).toLocalDate().equals(today))
                .filter(e -> e.type() == LedgerEntryType.HOLD || e.type() == LedgerEntryType.RELEASE)
                .map(e -> e.heldDelta())
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private LedgerEntry move(Wallet wallet, LedgerEntryType type, BigDecimal availableDelta, BigDecimal heldDelta,
                             String reference, String actor, String reason) {
        LedgerEntry entry = new LedgerEntry(UUID.randomUUID(), wallet.getId(), type,
                money(availableDelta), money(heldDelta), reference, actor, reason, clock.instant());
        wallet.append(entry);
        BigDecimal amount = availableDelta.signum() != 0 ? availableDelta.abs() : heldDelta.abs();
        auditLog.record(actor, type.name(), AUDIT_TARGET, wallet.getId().toString(), money(amount), reason);
        return entry;
    }

    private BigDecimal requireOpenHold(Wallet wallet, String reference) {
        BigDecimal open = wallet.openHold(reference);
        if (open.signum() <= 0) {
            throw new IllegalStateException("No open hold for payment " + reference);
        }
        return open;
    }

    private static void requireReference(String reference) {
        if (reference == null || reference.isBlank()) {
            throw new IllegalArgumentException("Payment reference is required");
        }
    }

    private static BigDecimal positive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        return money(amount);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
