package com.paylink.paylink_api.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public class CappedPercentageFeeStrategy {

    private final BigDecimal rate;
    private final BigDecimal maxFee;

    public CappedPercentageFeeStrategy(BigDecimal rate, BigDecimal maxFee) {
        this.rate = Objects.requireNonNull(rate, "rate must not be null");
        this.maxFee = Objects.requireNonNull(maxFee, "maxFee must not be null");

        if (rate.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("rate must not be negative");
        }
        if (maxFee.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("maxFee must not be negative");
        }
    }

    public BigDecimal calculate(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("amount must not be negative");
        }

        BigDecimal rawFee = amount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        BigDecimal cappedMax = maxFee.setScale(2, RoundingMode.HALF_UP);
        return rawFee.min(cappedMax);
    }
}