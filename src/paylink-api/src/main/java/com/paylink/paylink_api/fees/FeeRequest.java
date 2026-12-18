package com.paylink.paylink_api.fees;

import java.math.BigDecimal;
import java.time.Instant;

/** Everything a fee strategy may need to price one payment. */
public record FeeRequest(String billerCode, ServiceCategory category, BigDecimal amount, Instant at) {
}
