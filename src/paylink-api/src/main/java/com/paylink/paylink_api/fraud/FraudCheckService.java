package com.paylink.paylink_api.fraud;

import com.paylink.paylink_api.fraud.chain.BlockedAccountRule;
import com.paylink.paylink_api.fraud.chain.DailyLimitRule;
import com.paylink.paylink_api.fraud.chain.FraudRule;
import com.paylink.paylink_api.fraud.chain.PaymentAmountRule;
import com.paylink.paylink_api.fraud.chain.VelocityBlockRegistry;
import com.paylink.paylink_api.fraud.chain.VelocityRule;
import java.time.Instant;
import java.util.UUID;

/**
 * Public entry point of the Fraud Checks module. Builds the rule chain once:
 * blocked account -> amount bounds -> daily limit -> velocity.
 */
public class FraudCheckService {

    private final VelocityBlockRegistry velocityBlocks = new VelocityBlockRegistry();
    private final FraudRule chain;

    public FraudCheckService(FraudProperties properties, AccountBlockLookup supportBlocks) {
        FraudRule first = new BlockedAccountRule(supportBlocks, velocityBlocks);
        first.linkWith(new PaymentAmountRule(properties.minPayment(), properties.maxPayment()))
             .linkWith(new DailyLimitRule(properties.dailyLimitBasic(), properties.dailyLimitVerified()))
             .linkWith(new VelocityRule(properties.velocityMaxPayments(), properties.velocityWindow(),
                     properties.velocityBlock(), velocityBlocks));
        this.chain = first;
    }

    public FraudCheckResult check(FraudCheckRequest request) {
        return chain.check(request);
    }

    public boolean isTemporarilyBlocked(UUID accountId, Instant at) {
        return velocityBlocks.isBlocked(accountId, at);
    }
}
