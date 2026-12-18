package com.paylink.paylink_api.fraud;

/** approved=true means every rule passed; otherwise rule and reason say which one failed. */
public record FraudCheckResult(boolean approved, String rule, String reason) {

    public static FraudCheckResult approve() {
        return new FraudCheckResult(true, null, null);
    }

    public static FraudCheckResult reject(String rule, String reason) {
        return new FraudCheckResult(false, rule, reason);
    }
}
