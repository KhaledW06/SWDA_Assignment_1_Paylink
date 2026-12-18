package com.paylink.paylink_api.hardcases;

import static com.paylink.paylink_api.billpay.PaymentFixture.water;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.PaymentFixture;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.reconciliation.BillPaymentRecords;
import com.paylink.paylink_api.reconciliation.DifferenceType;
import com.paylink.paylink_api.reconciliation.ReconciliationItem;
import com.paylink.paylink_api.reconciliation.ReconciliationReport;
import com.paylink.paylink_api.reconciliation.ReconciliationService;
import com.paylink.paylink_api.reconciliation.SettlementLine;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Hard case #7: the nightly settlement file lists a payment PayLink has as Failed.
 * Required: the difference is flagged in the reconciliation report for support to review.
 */
class HardCase7SettlementMismatchTest {

    private final PaymentFixture f = new PaymentFixture();
    private final ReconciliationService reconciliation =
            new ReconciliationService(new BillPaymentRecords(f.payments), f.clock);

    @Test
    void billerPaidButPayLinkFailedIsFlaggedForSupport() {
        Account sara = f.customer("500.00");
        f.aquaCo.payAnswers.add(BillerResult.refused("AQ-503", "Account is suspended"));
        BillPayment failed = f.payments.pay(water(sara.getId(), "120.00"), null);
        assertEquals(PaymentStatus.REFUNDED, failed.status());

        String csv = "reference,amount,status\n" + failed.reference() + ",120.00,PAID\n";
        ReconciliationReport report = reconciliation.reconcile("AQUACO", LocalDate.of(2026, 12, 18),
                SettlementLine.parseCsv(csv));

        assertEquals(1, report.needsReview());
        ReconciliationItem item = report.differences().get(0);
        assertEquals(DifferenceType.STATE_MISMATCH, item.type());
        assertEquals(failed.reference(), item.reference());
        assertEquals("REFUNDED", item.paylinkState());
        assertEquals("PAID", item.billerStatus());
        assertFalse(item.resolved(), "support decides; nothing is changed automatically");
        assertEquals(PaymentStatus.REFUNDED, failed.status());
    }
}
