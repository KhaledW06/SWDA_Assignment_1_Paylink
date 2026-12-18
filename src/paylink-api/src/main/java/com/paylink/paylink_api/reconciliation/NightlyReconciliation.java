package com.paylink.paylink_api.reconciliation;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs reconciliation for every live biller each night (cron in configuration). */
public class NightlyReconciliation {

    private static final Logger log = LoggerFactory.getLogger(NightlyReconciliation.class);

    private final ReconciliationService service;
    private final SettlementFileClient files;
    private final List<String> billers;
    private final Clock clock;
    private final ZoneId zone;

    public NightlyReconciliation(ReconciliationService service, SettlementFileClient files, List<String> billers,
                                 Clock clock, ZoneId zone) {
        this.service = service;
        this.files = files;
        this.billers = billers;
        this.clock = clock;
        this.zone = zone;
    }

    @Scheduled(cron = "${paylink.reconciliation.cron:0 0 2 * * *}", zone = "${paylink.business-zone:Africa/Cairo}")
    public void run() {
        LocalDate yesterday = LocalDate.now(clock.withZone(zone)).minusDays(1);
        for (String biller : billers) {
            try {
                ReconciliationReport report = service.reconcile(biller, yesterday,
                        SettlementLine.parseCsv(files.download(biller)));
                log.info("Reconciliation {} {}: {} matched, {} to review", biller, yesterday, report.matched(),
                        report.needsReview());
            } catch (RuntimeException e) {
                // one biller's outage must not stop the others (resilience NFR)
                log.warn("Reconciliation for {} failed: {}", biller, e.getMessage());
            }
        }
    }
}
