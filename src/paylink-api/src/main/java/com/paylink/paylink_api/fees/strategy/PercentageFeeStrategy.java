package com.paylink.paylink_api.fees.strategy;

import com.paylink.paylink_api.fees.FeeRequest;
import java.math.BigDecimal;
import java.util.Objects;

/** A percentage of the amount with a floor (mobile top-up: 1.5 %, minimum 1 EGP). */
public final class PercentageFeeStrategy implements FeeStrategy {

    private final BigDecimal rate;
    private final BigDecimal minimum;

    public PercentageFeeStrategy(BigDecimal rate, BigDecimal minimum) {
        this.rate = Objects.requireNonNull(rate, "rate");
        this.minimum = Objects.requireNonNull(minimum, "minimum");
    }

    @Override
    public BigDecimal calculate(FeeRequest request) {
        return request.amount().multiply(rate).max(minimum);
    }
}
