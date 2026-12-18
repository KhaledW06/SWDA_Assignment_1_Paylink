package com.paylink.paylink_api.reconciliation;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Nightly comparison of a biller's settlement file with PayLink's payments (brief 2.2 step 9,
 * FR-26, hard case #7). Differences are flagged for support; nothing final is changed here.
 * The only automatic action is settling Unknown payments, which the brief allows
 * ("biller later confirms ... or reconciliation finds no payment").
 */
public class ReconciliationService {

    private static final Set<String> PAID = Set.of("PAID", "SUCCESS", "OK", "COMPLETED");
    private static final Set<String> NOT_PAID_AT_PAYLINK = Set.of("FAILED", "REFUNDED", "REJECTED");

    private final PaymentRecords payments;
    private final Clock clock;
    private final AtomicLong ids = new AtomicLong();
    private final Map<Long, ReconciliationReport> reports = new ConcurrentHashMap<>();

    public ReconciliationService(PaymentRecords payments, Clock clock) {
        this.payments = payments;
        this.clock = clock;
    }

    public ReconciliationReport reconcile(String billerCode, LocalDate settlementDate, List<SettlementLine> file) {
        String biller = billerCode.toUpperCase();
        Map<String, SettlementLine> byRef = new HashMap<>();
        file.forEach(line -> byRef.put(line.reference(), line));
        List<ReconciliationItem> differences = new ArrayList<>();
        int matched = 0;

        for (SettlementLine line : file) {
            boolean billerPaid = PAID.contains(line.status().toUpperCase());
            PaymentRecords.Snapshot ours = payments.byReference(line.reference())
                    .filter(p -> p.billerCode().equalsIgnoreCase(biller))
                    .orElse(null);
            if (ours == null) {
                differences.add(new ReconciliationItem(DifferenceType.MISSING_AT_PAYLINK, line.reference(), null,
                        line.status(), null, line.amount(), false, "Biller lists a payment PayLink does not know"));
            } else if ("UNKNOWN".equals(ours.state()) && billerPaid) {
                payments.confirmUnknown(ours.reference());
                differences.add(new ReconciliationItem(DifferenceType.STATE_MISMATCH, ours.reference(), "UNKNOWN",
                        line.status(), ours.amount(), line.amount(), true, "Unknown payment confirmed by the file: now Completed"));
            } else if (billerPaid && NOT_PAID_AT_PAYLINK.contains(ours.state())) {
                differences.add(new ReconciliationItem(DifferenceType.STATE_MISMATCH, ours.reference(), ours.state(),
                        line.status(), ours.amount(), line.amount(), false,
                        "Biller received the payment but PayLink has it as " + ours.state() + ": support must review"));
            } else if (billerPaid && ours.amount().compareTo(line.amount()) != 0) {
                differences.add(new ReconciliationItem(DifferenceType.AMOUNT_MISMATCH, ours.reference(), ours.state(),
                        line.status(), ours.amount(), line.amount(), false, "Amounts differ"));
            } else {
                matched++;
            }
        }

        for (PaymentRecords.Snapshot ours : payments.forBiller(biller)) {
            if (byRef.containsKey(ours.reference())) {
                continue;
            }
            if ("COMPLETED".equals(ours.state())) {
                differences.add(new ReconciliationItem(DifferenceType.MISSING_AT_BILLER, ours.reference(), "COMPLETED",
                        null, ours.amount(), null, false, "PayLink charged the customer but the biller has no record"));
            } else if ("UNKNOWN".equals(ours.state())) {
                payments.failUnknown(ours.reference());
                differences.add(new ReconciliationItem(DifferenceType.MISSING_AT_BILLER, ours.reference(), "UNKNOWN",
                        null, ours.amount(), null, true, "Unknown payment not in the file: Failed and refunded"));
            }
        }

        long id = ids.incrementAndGet();
        ReconciliationReport report = new ReconciliationReport(id, biller, settlementDate, clock.instant(),
                matched, List.copyOf(differences));
        reports.put(id, report);
        return report;
    }

    public List<ReconciliationReport> reports() {
        return reports.values().stream()
                .sorted((a, b) -> Long.compare(b.id(), a.id()))
                .toList();
    }

    public ReconciliationReport report(long id) {
        ReconciliationReport report = reports.get(id);
        if (report == null) {
            throw new NoSuchElementException("Reconciliation report not found: " + id);
        }
        return report;
    }
}
