package com.paylink.paylink_api.fees;

import java.math.BigDecimal;

/** What the customer sees before paying: bill amount, service fee and total (FR-8). */
public record FeeQuote(BigDecimal amount, BigDecimal fee, BigDecimal total) {
}
