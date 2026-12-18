package com.paylink.paylink_api.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

public class FeeCalculator {

    private final FeeProperties properties;

    public FeeCalculator(FeeProperties properties) {
        this.properties = properties;
    }

    public FeeQuote quote(String billerCode, ServiceCategory category, BigDecimal amount, Instant at) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        BigDecimal fee;
        if (properties.promotion() != null && properties.promotion().appliesTo(billerCode, at)) {
            fee = BigDecimal.ZERO;
        } else {
            switch (category) {
                case ELECTRICITY:
                    fee = properties.electricityFixedFee();
                    break;
                case WATER:
                    fee = properties.waterFixedFee();
                    break;
                case MOBILE_TOPUP:
                    fee = amount.multiply(properties.mobilePercentage());
                    if (fee.compareTo(properties.mobileMinimumFee()) < 0) {
                        fee = properties.mobileMinimumFee();
                    }
                    break;
                case INTERNET:
                    if (amount.compareTo(properties.internetTierThreshold()) <= 0) {
                        fee = properties.internetFeeUpToThreshold();
                    } else {
                        fee = properties.internetFeeAboveThreshold();
                    }
                    break;
                default:
                    throw new IllegalArgumentException("Unknown category " + category);
            }
        }
        fee = fee.setScale(2, RoundingMode.HALF_UP);
        BigDecimal scaledAmount = amount.setScale(2, RoundingMode.HALF_UP);
        return new FeeQuote(scaledAmount, fee, scaledAmount.add(fee));
    }

    public BigDecimal agentCommission(BigDecimal fee) {
        return fee.multiply(properties.agentCommissionRate()).setScale(2, RoundingMode.HALF_UP);
    }
}
