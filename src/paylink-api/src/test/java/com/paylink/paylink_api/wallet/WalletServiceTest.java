package com.paylink.paylink_api.wallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.paylink.paylink_api.audit.AuditEntry;
import com.paylink.paylink_api.audit.AuditLog;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WalletServiceTest {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private AuditLog auditLog;
    private WalletService service;
    private UUID walletId;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneOffset.UTC);
        auditLog = new AuditLog(clock);
        service = new WalletService(auditLog, clock, CAIRO);
        walletId = service.openWallet(UUID.randomUUID()).getId();
    }

    private static BigDecimal egp(String value) {
        return new BigDecimal(value);
    }

    @Test
    void newWalletIsEmpty() {
        WalletBalance balance = service.balance(walletId);

        assertEquals(egp("0.00"), balance.available());
        assertEquals(egp("0.00"), balance.held());
    }

    @Test
    void openingTwiceForTheSameOwnerReturnsTheSameWallet() {
        UUID owner = UUID.randomUUID();

        assertSame(service.openWallet(owner), service.openWallet(owner));
    }

    @Test
    void topUpRaisesAvailableBalance() {
        service.topUp(walletId, egp("500.00"), "CARD", "customer");

        assertEquals(egp("500.00"), service.balance(walletId).available());
    }

    @Test
    void topUpRejectsZeroOrNegative() {
        assertThrows(IllegalArgumentException.class, () -> service.topUp(walletId, egp("0"), "CARD", "c"));
        assertThrows(IllegalArgumentException.class, () -> service.topUp(walletId, egp("-1"), "CARD", "c"));
    }

    @Test
    void holdMovesMoneyFromAvailableToHeld() {
        service.topUp(walletId, egp("500.00"), "CARD", "customer");

        service.hold(walletId, "PAY-1", egp("352.50"), "system");

        WalletBalance balance = service.balance(walletId);
        assertEquals(egp("147.50"), balance.available());
        assertEquals(egp("352.50"), balance.held());
    }

    @Test
    void holdFailsWhenAvailableIsNotEnough() {
        service.topUp(walletId, egp("100.00"), "CARD", "customer");

        assertThrows(InsufficientFundsException.class,
                () -> service.hold(walletId, "PAY-1", egp("100.01"), "system"));
        assertEquals(egp("100.00"), service.balance(walletId).available());
    }

    @Test
    void holdingTheSameReferenceTwiceHoldsOnlyOnce() {
        service.topUp(walletId, egp("500.00"), "CARD", "customer");

        LedgerEntry first = service.hold(walletId, "PAY-1", egp("100.00"), "system");
        LedgerEntry second = service.hold(walletId, "PAY-1", egp("100.00"), "system");

        assertEquals(first.id(), second.id());
        assertEquals(egp("100.00"), service.balance(walletId).held());
    }

    @Test
    void releaseReturnsHeldMoneyToAvailable() {
        service.topUp(walletId, egp("500.00"), "CARD", "customer");
        service.hold(walletId, "PAY-1", egp("352.50"), "system");

        service.releaseHold(walletId, "PAY-1", "system", "Biller refused");

        WalletBalance balance = service.balance(walletId);
        assertEquals(egp("500.00"), balance.available());
        assertEquals(egp("0.00"), balance.held());
    }

    @Test
    void releaseOrCaptureWithoutAnOpenHoldFails() {
        assertThrows(IllegalStateException.class, () -> service.releaseHold(walletId, "NOPE", "s", "r"));
        assertThrows(IllegalStateException.class, () -> service.captureHold(walletId, "NOPE", "s"));
    }

    @Test
    void holdCannotBeReleasedTwice() {
        service.topUp(walletId, egp("500.00"), "CARD", "customer");
        service.hold(walletId, "PAY-1", egp("100.00"), "system");
        service.releaseHold(walletId, "PAY-1", "system", "failed");

        assertThrows(IllegalStateException.class, () -> service.releaseHold(walletId, "PAY-1", "system", "again"));
        assertEquals(egp("500.00"), service.balance(walletId).available());
    }

    @Test
    void captureTakesHeldMoneyOutOfTheWallet() {
        service.topUp(walletId, egp("500.00"), "CARD", "customer");
        service.hold(walletId, "PAY-1", egp("352.50"), "system");

        service.captureHold(walletId, "PAY-1", "system");

        WalletBalance balance = service.balance(walletId);
        assertEquals(egp("147.50"), balance.available());
        assertEquals(egp("0.00"), balance.held());
    }

    @Test
    void balanceIsTheSumOfTheLedger() {
        service.topUp(walletId, egp("1000.00"), "CARD", "customer");
        service.hold(walletId, "PAY-1", egp("200.00"), "system");
        service.captureHold(walletId, "PAY-1", "system");
        service.hold(walletId, "PAY-2", egp("50.00"), "system");

        List<LedgerEntry> ledger = service.history(walletId);
        BigDecimal available = ledger.stream().map(LedgerEntry::availableDelta).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal held = ledger.stream().map(LedgerEntry::heldDelta).reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(4, ledger.size());
        assertEquals(available, service.balance(walletId).available());
        assertEquals(held, service.balance(walletId).held());
        assertEquals(egp("750.00"), available);
        assertEquals(egp("50.00"), held);
    }

    @Test
    void creditAcceptsOnlyIncomeTypes() {
        service.credit(walletId, LedgerEntryType.COMMISSION, "PAY-1", egp("1.00"), "system", "Agent commission");

        assertEquals(egp("1.00"), service.balance(walletId).available());
        assertThrows(IllegalArgumentException.class,
                () -> service.credit(walletId, LedgerEntryType.HOLD, "PAY-1", egp("1.00"), "s", "r"));
    }

    @Test
    void everyMoneyMovementIsAudited() {
        service.topUp(walletId, egp("500.00"), "CARD", "sara");
        service.hold(walletId, "PAY-1", egp("352.50"), "payment-service");
        service.releaseHold(walletId, "PAY-1", "payment-service", "AquaCo refused");

        List<AuditEntry> audit = auditLog.entriesFor("WALLET", walletId.toString());

        assertEquals(3, audit.size());
        assertEquals(List.of("TOP_UP", "HOLD", "RELEASE"), audit.stream().map(AuditEntry::action).toList());
        assertEquals("sara", audit.get(0).actor());
        assertEquals(egp("352.50"), audit.get(2).amount());
        assertEquals("AquaCo refused", audit.get(2).reason());
    }

    @Test
    void spentTodayCountsHoldsMinusReleases() {
        UUID owner = UUID.randomUUID();
        UUID id = service.openWallet(owner).getId();
        service.topUp(id, egp("1000.00"), "CARD", "c");
        service.hold(id, "PAY-1", egp("300.00"), "s");
        service.hold(id, "PAY-2", egp("200.00"), "s");
        service.releaseHold(id, "PAY-2", "s", "failed");
        service.captureHold(id, "PAY-1", "s");

        assertEquals(egp("300.00"), service.spentToday(owner));
    }
}
