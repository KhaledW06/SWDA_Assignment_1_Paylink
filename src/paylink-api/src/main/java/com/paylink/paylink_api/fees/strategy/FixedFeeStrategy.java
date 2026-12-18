package com.paylink.paylink_api.fees.strategy;

import com.paylink.paylink_api.fees.FeeRequest;
import java.math.BigDecimal;
import java.util.Objects;

/** Same fee whatever the amount (electricity and water: 2.50 EGP). */
public final class FixedFeeStrategy implements FeeStrategy {

    private final BigDecimal fee;

    public FixedFeeStrategy(BigDecimal fee) {
        this.fee = Objects.requireNonNull(fee, "fee");
    }

    @Override
    public BigDecimal calculate(FeeRequest request) {
        return fee;
    }
}
