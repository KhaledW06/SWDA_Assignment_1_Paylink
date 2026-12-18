package com.paylink.paylink_api.reconciliation;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReconciliationController {

    private final ReconciliationService service;
    private final SettlementFileClient files;
    private final EventJournal journal;
    private final Clock clock;
    private final ZoneId zone;

    public ReconciliationController(ReconciliationService service, SettlementFileClient files, EventJournal journal,
                                    Clock clock, ReconciliationConfig.Zone zone) {
        this.service = service;
        this.files = files;
        this.journal = journal;
        this.clock = clock;
        this.zone = zone.id();
    }

    /** Uploads a settlement CSV (reference,amount,status) and reconciles it. */
    @PostMapping(value = "/api/admin/reconciliation/{billerCode}", consumes = {MediaType.TEXT_PLAIN_VALUE, "text/csv"})
    public ReconciliationReport upload(@PathVariable String billerCode, @RequestBody String csv) {
        return service.reconcile(billerCode, LocalDate.now(clock.withZone(zone)), SettlementLine.parseCsv(csv));
    }

    /** Downloads the biller's file from the mock biller and reconciles it (same as the nightly job). */
    @PostMapping("/api/admin/reconciliation/{billerCode}/run")
    public ReconciliationReport run(@PathVariable String billerCode) {
        return service.reconcile(billerCode, LocalDate.now(clock.withZone(zone)),
                SettlementLine.parseCsv(files.download(billerCode)));
    }

    @GetMapping("/api/support/reconciliation/reports")
    public List<ReconciliationReport> reports() {
        return service.reports();
    }

    @GetMapping("/api/support/reconciliation/reports/{id}")
    public ReconciliationReport report(@PathVariable long id) {
        return service.report(id);
    }

    /** FR-28: daily totals built only from consumed events. */
    @GetMapping("/api/admin/reports/daily-totals")
    public Map<LocalDate, EventJournal.DailyTotals> dailyTotals() {
        return journal.dailyTotals();
    }
}
