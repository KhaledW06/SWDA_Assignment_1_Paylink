package com.paylink.paylink_api.billers;

import java.math.BigDecimal;

/** What the biller says the customer owes. Amounts are always EGP with 2 decimals inside PayLink. */
public record BillInquiry(String billerCode, String accountNumber, BigDecimal amountDue) {
}
