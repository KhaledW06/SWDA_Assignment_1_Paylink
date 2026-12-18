package com.paylink.paylink_api.fraud.chain;

import com.paylink.paylink_api.fraud.AccountBlockLookup;
import com.paylink.paylink_api.fraud.FraudCheckRequest;
import com.paylink.paylink_api.fraud.FraudCheckResult;

/** Rejects accounts blocked by support (FR-21) or by the velocity rule (FR-19). */
public class BlockedAccountRule extends FraudRule {

    public static final String NAME = "BLOCKED_ACCOUNT";

    private final AccountBlockLookup supportBlocks;
    private final VelocityBlockRegistry velocityBlocks;

    public BlockedAccountRule(AccountBlockLookup supportBlocks, VelocityBlockRegistry velocityBlocks) {
        this.supportBlocks = supportBlocks;
        this.velocityBlocks = velocityBlocks;
    }

    @Override
    protected FraudCheckResult evaluate(FraudCheckRequest request) {
        if (supportBlocks.isBlocked(request.accountId())) {
            return FraudCheckResult.reject(NAME, "Account is blocked by support");
        }
        if (velocityBlocks.isBlocked(request.accountId(), request.at())) {
            return FraudCheckResult.reject(NAME, "Account is temporarily blocked after too many payments");
        }
        return FraudCheckResult.approve();
    }
}
