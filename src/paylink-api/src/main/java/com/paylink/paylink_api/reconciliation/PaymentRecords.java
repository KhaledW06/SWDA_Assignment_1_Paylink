package com.paylink.paylink_api.reconciliation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Port: what Reconciliation needs from Payment Processing. Reconciliation never changes a
 * payment directly; it can only ask Payment Processing to settle an Unknown one.
 */
public interface PaymentRecords {

    record Snapshot(String reference, String billerCode, String state, BigDecimal amount) {
    }

    List<Snapshot> forBiller(String billerCode);

    Optional<Snapshot> byReference(String reference);

    /** Unknown -> Completed because the biller's file lists it. */
    boolean confirmUnknown(String reference);

    /** Unknown -> Failed -> Refunded because the biller's file does not list it. */
    boolean failUnknown(String reference);
}
