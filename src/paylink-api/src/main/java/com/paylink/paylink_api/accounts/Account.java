package com.paylink.paylink_api.accounts;

import java.util.UUID;

/** A customer, agent or system account. Verification level and block flag change over time. */
public class Account {

    private final UUID id;
    private final String fullName;
    private final String phone;
    private final AccountType type;
    private volatile VerificationLevel verificationLevel;
    private volatile boolean blocked;

    Account(UUID id, String fullName, String phone, AccountType type) {
        this.id = id;
        this.fullName = fullName;
        this.phone = phone;
        this.type = type;
        this.verificationLevel = VerificationLevel.BASIC;
    }

    public UUID getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getPhone() {
        return phone;
    }

    public AccountType getType() {
        return type;
    }

    public VerificationLevel getVerificationLevel() {
        return verificationLevel;
    }

    public boolean isBlocked() {
        return blocked;
    }

    void verify() {
        this.verificationLevel = VerificationLevel.VERIFIED;
    }

    void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }
}
