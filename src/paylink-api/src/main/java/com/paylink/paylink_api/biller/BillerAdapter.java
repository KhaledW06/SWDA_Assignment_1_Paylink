package com.paylink.paylink_api.biller;

import java.math.BigDecimal;

public interface BillerAdapter {

    String billerCode();

    BillInquiry inquire(String accountNumber);

    BillPaymentResult pay(String referenceId, String accountNumber, BigDecimal amount);

    record BillInquiry(String accountNumber, BigDecimal dueAmount, String currency, boolean payable) {
    }

    record BillPaymentResult(String status, String externalTransactionId, String message) {
    }
}