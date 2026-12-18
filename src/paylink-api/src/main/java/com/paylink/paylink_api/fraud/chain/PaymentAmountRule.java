package com.paylink.paylink_api.fraud.chain;

import com.paylink.paylink_api.fraud.FraudCheckRequest;
import com.paylink.paylink_api.fraud.FraudCheckResult;
import java.math.BigDecimal;

/** Single payment must be between the configured minimum and maximum (5 and 10,000 EGP, FR-18). */
public class PaymentAmountRule extends FraudRule {

    public static final String NAME = "PAYMENT_AMOUNT";

    private final BigDecimal min;
    private final BigDecimal max;

    public PaymentAmountRule(BigDecimal min, BigDecimal max) {
        this.min = min;
        this.max = max;
    }

    @Override
    protected FraudCheckResult evaluate(FraudCheckRequest request) {
        BigDecimal amount = request.amount();
        if (amount.compareTo(min) < 0 || amount.compareTo(max) > 0) {
            return FraudCheckResult.reject(NAME, "Amount must be between " + min + " and " + max + " EGP");
        }
        return FraudCheckResult.approve();
    }
}
