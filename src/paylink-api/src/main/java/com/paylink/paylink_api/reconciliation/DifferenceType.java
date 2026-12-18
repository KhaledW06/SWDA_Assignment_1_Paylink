package com.paylink.paylink_api.reconciliation;

/** Same values as reconciliation_items.difference_type in migration V3. */
public enum DifferenceType {
    /** PayLink has the payment as Completed; the biller's file does not list it. */
    MISSING_AT_BILLER,
    /** The biller lists a reference PayLink does not know. */
    MISSING_AT_PAYLINK,
    /** Both know it but disagree on the outcome (hard case #7: biller paid, PayLink Failed). */
    STATE_MISMATCH,
    /** Both say paid but with different amounts. */
    AMOUNT_MISMATCH
}
