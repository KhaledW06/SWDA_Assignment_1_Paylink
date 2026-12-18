package com.paylink.paylink_api.accounts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.audit.AuditEntry;
import com.paylink.paylink_api.audit.AuditLog;
import com.paylink.paylink_api.wallet.WalletService;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountServiceTest {

    private final Clock clock = Clock.systemUTC();
    private final AuditLog auditLog = new AuditLog(clock);
    private final WalletService wallets = new WalletService(auditLog, clock, ZoneId.of("Africa/Cairo"));
    private final AccountService service = new AccountService(wallets, auditLog);

    @Test
    void newCustomerIsBasicAndGetsAWallet() {
        Account sara = service.register("Sara Ahmed", "01012345678", AccountType.CUSTOMER);

        assertEquals(VerificationLevel.BASIC, sara.getVerificationLevel());
        assertFalse(sara.isBlocked());
        assertNotNull(wallets.walletOf(sara.getId()));
    }

    @Test
    void registrationValidatesNameAndPhone() {
        assertThrows(IllegalArgumentException.class, () -> service.register(" ", "01012345678", AccountType.CUSTOMER));
        assertThrows(IllegalArgumentException.class, () -> service.register("Sara", "12345", AccountType.CUSTOMER));
    }

    @Test
    void phoneNumberCanOnlyBeRegisteredOnce() {
        service.register("Sara", "01012345678", AccountType.CUSTOMER);

        assertThrows(IllegalStateException.class, () -> service.register("Other", "01012345678", AccountType.CUSTOMER));
    }

    @Test
    void customerCanBeUpgradedToVerified() {
        Account sara = service.register("Sara", "01012345678", AccountType.CUSTOMER);

        service.verify(sara.getId(), "admin-1");

        assertEquals(VerificationLevel.VERIFIED, service.get(sara.getId()).getVerificationLevel());
    }

    @Test
    void supportCanBlockAndUnblockAndFraudSeesIt() {
        Account sara = service.register("Sara", "01012345678", AccountType.CUSTOMER);

        service.block(sara.getId(), "support-7", "Suspicious activity");
        assertTrue(service.isBlocked(sara.getId()));

        service.unblock(sara.getId(), "support-7", "Customer verified by phone");
        assertFalse(service.isBlocked(sara.getId()));
    }

    @Test
    void adminActionsAreAudited() {
        Account sara = service.register("Sara", "01012345678", AccountType.CUSTOMER);
        service.verify(sara.getId(), "admin-1");
        service.block(sara.getId(), "support-7", "Suspicious activity");

        List<AuditEntry> audit = auditLog.entriesFor("ACCOUNT", sara.getId().toString());

        assertEquals(List.of("REGISTER", "VERIFY", "BLOCK"), audit.stream().map(AuditEntry::action).toList());
        assertEquals("support-7", audit.get(2).actor());
        assertEquals("Suspicious activity", audit.get(2).reason());
    }

    @Test
    void unknownAccountIsNotFoundAndNotBlocked() {
        UUID missing = UUID.randomUUID();

        assertThrows(NoSuchElementException.class, () -> service.get(missing));
        assertFalse(service.isBlocked(missing));
    }
}
