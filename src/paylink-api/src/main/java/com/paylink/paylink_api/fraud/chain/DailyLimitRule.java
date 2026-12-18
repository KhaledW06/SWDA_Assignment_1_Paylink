package com.paylink.paylink_api.fraud.chain;

import com.paylink.paylink_api.accounts.VerificationLevel;
import com.paylink.paylink_api.fraud.FraudCheckRequest;
import com.paylink.paylink_api.fraud.FraudCheckResult;
import java.math.BigDecimal;

/** Today's spending plus this payment may not exceed the tier limit (5,000 / 30,000 EGP, FR-18). */
public class DailyLimitRule extends FraudRule {

    public static final String NAME = "DAILY_LIMIT";

    private final BigDecimal basicLimit;
    private final BigDecimal verifiedLimit;

    public DailyLimitRule(BigDecimal basicLimit, BigDecimal verifiedLimit) {
        this.basicLimit = basicLimit;
        this.verifiedLimit = verifiedLimit;
    }

    @Override
    protected FraudCheckResult evaluate(FraudCheckRequest request) {
        BigDecimal limit = request.level() == VerificationLevel.VERIFIED ? verifiedLimit : basicLimit;
        if (request.spentToday().add(request.amount()).compareTo(limit) > 0) {
            return FraudCheckResult.reject(NAME, "Daily limit of " + limit + " EGP would be exceeded");
        }
        return FraudCheckResult.approve();
    }
}
