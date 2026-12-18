package com.paylink.paylink_api.reconciliation;

import java.math.BigDecimal;

/**
 * One difference in a report. resolved=true means reconciliation could settle it on its own
 * (an Unknown payment confirmed or failed by the file); false means support must review it.
 */
public record ReconciliationItem(
        DifferenceType type,
        String reference,
        String paylinkState,
        String billerStatus,
        BigDecimal paylinkAmount,
        BigDecimal billerAmount,
        boolean resolved,
        String note) {
}
