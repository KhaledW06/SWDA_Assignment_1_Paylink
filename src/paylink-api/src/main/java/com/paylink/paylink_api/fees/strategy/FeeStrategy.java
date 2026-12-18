package com.paylink.paylink_api.fees.strategy;

import com.paylink.paylink_api.fees.FeeRequest;
import java.math.BigDecimal;

/**
 * Strategy pattern: one way of pricing a payment.
 * Adding a new fee rule means adding a class, not editing a switch.
 */
public interface FeeStrategy {

    /** Returns the raw fee (not yet rounded); the caller rounds once to 2 decimals. */
    BigDecimal calculate(FeeRequest request);
}
