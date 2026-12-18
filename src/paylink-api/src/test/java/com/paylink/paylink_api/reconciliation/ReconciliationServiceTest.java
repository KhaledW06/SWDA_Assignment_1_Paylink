package com.paylink.paylink_api.reconciliation;

import static com.paylink.paylink_api.billpay.PaymentFixture.electricity;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.PaymentFixture;
import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReconciliationServiceTest {

    private final PaymentFixture f = new PaymentFixture();
    private final ReconciliationService service = new ReconciliationService(new BillPaymentRecords(f.payments), f.clock);
    private final LocalDate today = LocalDate.of(2026, 12, 18);

    private static SettlementLine paid(BillPayment p) {
        return new SettlementLine(p.reference(), p.amount(), "PAID");
    }

    @Test
    void parsesTheMockBillersCsv() {
        List<SettlementLine> lines = SettlementLine.parseCsv("reference,amount,status\nR1,350.00,PAID\n\nR2,12.5,PAID\n");

        assertEquals(2, lines.size());
        assertEquals(new BigDecimal("12.5"), lines.get(1).amount());
    }

    @Test
    void matchingFileHasNoDifferences() {
        Account sara = f.customer("1000.00");
        BillPayment p = f.payments.pay(electricity(sara.getId(), "350.00"), null);

        ReconciliationReport report = service.reconcile("ELECTROCO", today, List.of(paid(p)));

        assertEquals(1, report.matched());
        assertTrue(report.differences().isEmpty());
    }

    @Test
    void completedPaymentMissingFromTheFileIsFlagged() {
        Account sara = f.customer("1000.00");
        BillPayment p = f.payments.pay(electricity(sara.getId(), "350.00"), null);

        ReconciliationReport report = service.reconcile("ELECTROCO", today, List.of());

        ReconciliationItem item = report.differences().get(0);
        assertEquals(DifferenceType.MISSING_AT_BILLER, item.type());
        assertEquals(p.reference(), item.reference());
        assertFalse(item.resolved());
    }

    @Test
    void unknownReferenceAndAmountMismatchAreFlagged() {
        Account sara = f.customer("1000.00");
        BillPayment p = f.payments.pay(electricity(sara.getId(), "350.00"), null);

        ReconciliationReport report = service.reconcile("ELECTROCO", today, List.of(
                new SettlementLine(p.reference(), new BigDecimal("300.00"), "PAID"),
                new SettlementLine("NOT-OURS", new BigDecimal("10.00"), "PAID")));

        assertEquals(List.of(DifferenceType.AMOUNT_MISMATCH, DifferenceType.MISSING_AT_PAYLINK),
                report.differences().stream().map(ReconciliationItem::type).toList());
        assertEquals(2, report.needsReview());
    }

    @Test
    void unknownPaymentListedInTheFileBecomesCompleted() {
        Account sara = f.customer("1000.00");
        f.electroCo.payAnswers.add(BillerResult.timeout());
        BillPayment p = f.payments.pay(electricity(sara.getId(), "350.00"), null);
        assertEquals(PaymentStatus.UNKNOWN, p.status());

        ReconciliationReport report = service.reconcile("ELECTROCO", today, List.of(paid(p)));

        assertEquals(PaymentStatus.COMPLETED, p.status());
        assertTrue(report.differences().get(0).resolved());
    }

    @Test
    void unknownPaymentMissingFromTheFileIsFailedAndRefunded() {
        Account sara = f.customer("1000.00");
        f.electroCo.payAnswers.add(BillerResult.timeout());
        BillPayment p = f.payments.pay(electricity(sara.getId(), "350.00"), null);

        service.reconcile("ELECTROCO", today, List.of());

        assertEquals(PaymentStatus.REFUNDED, p.status());
        assertEquals(new BigDecimal("1000.00"), f.balance(sara.getId()).available());
    }

    @Test
    void journalCountsRedeliveredEventsOnce() {
        EventJournal journal = new EventJournal(ZoneId.of("Africa/Cairo"));
        PaymentFinishedEvent e = new PaymentFinishedEvent(UUID.randomUUID(), "R1", UUID.randomUUID(), "COMPLETED",
                null, new BigDecimal("352.50"), Instant.parse("2026-12-18T10:00:00Z"));

        journal.record(e);
        journal.record(e);

        EventJournal.DailyTotals totals = journal.dailyTotals().get(today);
        assertEquals(1, totals.completed());
        assertEquals(new BigDecimal("352.50"), totals.completedAmount());
    }
}
