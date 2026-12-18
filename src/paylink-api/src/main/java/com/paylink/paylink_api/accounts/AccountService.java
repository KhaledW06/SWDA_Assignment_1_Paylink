package com.paylink.paylink_api.accounts;

import com.paylink.paylink_api.audit.AuditLog;
import com.paylink.paylink_api.fraud.AccountBlockLookup;
import com.paylink.paylink_api.wallet.WalletService;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Public entry point of the accounts half of Accounts and Wallet:
 * registration (FR-1), upgrade to verified (FR-2), block and unblock by support (FR-21).
 * Also answers the Fraud Checks module's "is this account blocked?" question.
 */
public class AccountService implements AccountBlockLookup {

    private static final String AUDIT_TARGET = "ACCOUNT";

    private final Map<UUID, Account> accounts = new ConcurrentHashMap<>();
    private final WalletService walletService;
    private final AuditLog auditLog;

    public AccountService(WalletService walletService, AuditLog auditLog) {
        this.walletService = walletService;
        this.auditLog = auditLog;
    }

    /** Every new account starts BASIC and gets an empty wallet. */
    public Account register(String fullName, String phone, AccountType type) {
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Full name is required");
        }
        if (phone == null || !phone.matches("01[0-9]{9}")) {
            throw new IllegalArgumentException("Phone must be an Egyptian mobile number like 01012345678");
        }
        boolean phoneTaken = accounts.values().stream().anyMatch(a -> a.getPhone().equals(phone));
        if (phoneTaken) {
            throw new IllegalStateException("Phone number already registered");
        }
        Account account = new Account(UUID.randomUUID(), fullName.trim(), phone, type);
        accounts.put(account.getId(), account);
        walletService.openWallet(account.getId());
        auditLog.record(account.getId().toString(), "REGISTER", AUDIT_TARGET, account.getId().toString(),
                null, "Registered as " + type);
        return account;
    }

    public Account get(UUID id) {
        Account account = accounts.get(id);
        if (account == null) {
            throw new NoSuchElementException("Account not found: " + id);
        }
        return account;
    }

    public Account verify(UUID id, String actor) {
        Account account = get(id);
        account.verify();
        auditLog.record(actor, "VERIFY", AUDIT_TARGET, id.toString(), null, "Upgraded to VERIFIED");
        return account;
    }

    public Account block(UUID id, String actor, String reason) {
        Account account = get(id);
        account.setBlocked(true);
        auditLog.record(actor, "BLOCK", AUDIT_TARGET, id.toString(), null, reason);
        return account;
    }

    public Account unblock(UUID id, String actor, String reason) {
        Account account = get(id);
        account.setBlocked(false);
        auditLog.record(actor, "UNBLOCK", AUDIT_TARGET, id.toString(), null, reason);
        return account;
    }

    @Override
    public boolean isBlocked(UUID accountId) {
        Account account = accounts.get(accountId);
        return account != null && account.isBlocked();
    }
}
