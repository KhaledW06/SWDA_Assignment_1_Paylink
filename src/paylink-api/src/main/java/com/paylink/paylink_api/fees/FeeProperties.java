package com.paylink.paylink_api.fees;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Fee and commission values from brief section 2.6.
 * They live in application.properties (prefix paylink.fees), never in code.
 */
@ConfigurationProperties(prefix = "paylink.fees")
public record FeeProperties(
        BigDecimal electricityFixedFee,
        BigDecimal waterFixedFee,
        BigDecimal mobilePercentage,
        BigDecimal mobileMinimumFee,
        BigDecimal internetTierThreshold,
        BigDecimal internetFeeUpToThreshold,
        BigDecimal internetFeeAboveThreshold,
        BigDecimal agentCommissionRate,
        Promotion promotion) {

    /** Fee is 0 for one biller between startsAt (inclusive) and endsAt (exclusive). */
    public record Promotion(String billerCode, Instant startsAt, Instant endsAt) {

        public boolean appliesTo(String code, Instant at) {
            return billerCode != null && !billerCode.isBlank()
                    && startsAt != null && endsAt != null
                    && billerCode.equalsIgnoreCase(code)
                    && !at.isBefore(startsAt)
                    && at.isBefore(endsAt);
        }
    }
}
