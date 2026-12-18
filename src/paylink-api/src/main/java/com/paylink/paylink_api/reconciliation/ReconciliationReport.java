package com.paylink.paylink_api.reconciliation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** FR-26: result of comparing one biller's settlement file with PayLink's records. */
public record ReconciliationReport(
        long id,
        String billerCode,
        LocalDate settlementDate,
        Instant createdAt,
        int matched,
        List<ReconciliationItem> differences) {

    public long needsReview() {
        return differences.stream().filter(d -> !d.resolved()).count();
    }
}
