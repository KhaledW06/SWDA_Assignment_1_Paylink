package com.paylink.paylink_api.fees.strategy;

import com.paylink.paylink_api.fees.FeeRequest;
import java.math.BigDecimal;
import java.util.Objects;

/** One fee up to (and including) a threshold, another above it (internet: 2 / 4 EGP at 200). */
public final class TieredFeeStrategy implements FeeStrategy {

    private final BigDecimal threshold;
    private final BigDecimal feeUpToThreshold;
    private final BigDecimal feeAboveThreshold;

    public TieredFeeStrategy(BigDecimal threshold, BigDecimal feeUpToThreshold, BigDecimal feeAboveThreshold) {
        this.threshold = Objects.requireNonNull(threshold, "threshold");
        this.feeUpToThreshold = Objects.requireNonNull(feeUpToThreshold, "feeUpToThreshold");
        this.feeAboveThreshold = Objects.requireNonNull(feeAboveThreshold, "feeAboveThreshold");
    }

    @Override
    public BigDecimal calculate(FeeRequest request) {
        return request.amount().compareTo(threshold) <= 0 ? feeUpToThreshold : feeAboveThreshold;
    }
}
