package com.paylink.paylink_api.billers;

import java.math.BigDecimal;

/** reference is PayLink's unique payment reference, sent so the biller can deduplicate. */
public record BillerPaymentRequest(String reference, String accountNumber, BigDecimal amount) {
}
