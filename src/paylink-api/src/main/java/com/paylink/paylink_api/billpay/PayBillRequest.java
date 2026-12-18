package com.paylink.paylink_api.billpay;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * A customer's (or an agent's, FR-17) request to pay one bill.
 * agentId is null when the customer pays from the app; when set, the agent's wallet pays
 * and the agent earns the commission.
 */
public record PayBillRequest(
        UUID customerId,
        UUID agentId,
        String billerCode,
        String serviceCode,
        Map<String, String> inputs,
        BigDecimal amount) {

    /** Same request body -> same fingerprint; used to refuse a reused idempotency key with other data. */
    String fingerprint() {
        return customerId + "|" + agentId + "|" + billerCode + "|" + serviceCode + "|" + inputs + "|"
                + (amount == null ? null : amount.stripTrailingZeros().toPlainString());
    }
}
