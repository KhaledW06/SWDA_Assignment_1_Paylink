package com.paylink.paylink_api.wallet;

/** Kind of money movement. Same values as the CHECK constraint on ledger_entries (V3). */
public enum LedgerEntryType {
    /** Money enters the available balance (card or agent cash). */
    TOP_UP,
    /** available -> held, before calling the biller. */
    HOLD,
    /** held -> available, when a payment fails (refund of a failed payment). */
    RELEASE,
    /** held -> out of the wallet, when the biller confirms. */
    CHARGE,
    /** PayLink's own wallet earns the service fee. */
    FEE_INCOME,
    /** An agent's wallet earns commission. */
    COMMISSION,
    /** Money returned to available after an approved refund of a completed payment. */
    REFUND
}
