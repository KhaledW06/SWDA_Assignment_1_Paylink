package com.paylink.paylink_api.fraud.chain;

import com.paylink.paylink_api.fraud.FraudCheckRequest;
import com.paylink.paylink_api.fraud.FraudCheckResult;

/**
 * Chain of Responsibility: each rule either rejects the payment or hands it to the next rule.
 * The first rule that rejects stops the chain, so cheap or decisive checks go first.
 */
public abstract class FraudRule {

    private FraudRule next;

    /** Links the next rule and returns it, so a chain reads a.linkWith(b).linkWith(c). */
    public FraudRule linkWith(FraudRule nextRule) {
        this.next = nextRule;
        return nextRule;
    }

    public final FraudCheckResult check(FraudCheckRequest request) {
        FraudCheckResult result = evaluate(request);
        if (!result.approved() || next == null) {
            return result;
        }
        return next.check(request);
    }

    /** Applies only this rule. */
    protected abstract FraudCheckResult evaluate(FraudCheckRequest request);
}
