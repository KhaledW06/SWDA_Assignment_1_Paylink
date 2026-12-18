package com.paylink.paylink_api.billers;

/**
 * Adapter pattern: every biller speaks its own protocol (REST JSON, SOAP-style XML, async
 * callbacks). Payment Processing only sees this interface, so a protocol change stays inside
 * one adapter class (ElectroCo v2 change request, hard case #8).
 */
public interface BillerAdapter {

    /** Biller code as stored in the catalog, e.g. ELECTROCO. */
    String billerCode();

    /** Asks the biller what the customer owes (FR-8). */
    BillInquiry inquire(String accountNumber);

    /** Sends the payment. A timeout is reported as {@link BillerResult.Outcome#TIMEOUT}, never thrown. */
    BillerResult pay(BillerPaymentRequest request);

    /** Re-queries a payment whose first answer was lost (retries of Unknown payments, FR-13). */
    BillerResult queryStatus(String reference);
}
