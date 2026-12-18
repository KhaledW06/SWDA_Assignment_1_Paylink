package com.paylink.paylink_api.hardcases;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.billers.BillInquiry;
import com.paylink.paylink_api.billers.BillerAdapter;
import com.paylink.paylink_api.billers.BillerPaymentRequest;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.PayBillRequest;
import com.paylink.paylink_api.billpay.PaymentFixture;
import com.paylink.paylink_api.catalog.InputField;
import com.paylink.paylink_api.catalog.PayableService;
import com.paylink.paylink_api.fees.ServiceCategory;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Hard case #8: a new biller must be added.
 * Required: only a new integration and configuration are added; existing modules are unchanged.
 *
 * GasCo below is the whole change: one adapter class + catalog data. Payment Processing, Wallet,
 * Fees and Fraud are used exactly as they are (no new code paths, no "if GASCO").
 */
class HardCase8NewBillerTest {

    /** The only new integration code. */
    static final class GasCoAdapter implements BillerAdapter {
        int paid;

        @Override
        public String billerCode() {
            return "GASCO";
        }

        @Override
        public BillInquiry inquire(String customerNo) {
            return new BillInquiry("GASCO", customerNo, new BigDecimal("75.00"));
        }

        @Override
        public BillerResult pay(BillerPaymentRequest request) {
            paid++;
            return BillerResult.confirmed();
        }

        @Override
        public BillerResult queryStatus(String reference) {
            return BillerResult.confirmed();
        }
    }

    @Test
    void newBillerWorksWithOnlyAnAdapterAndCatalogData() {
        GasCoAdapter gasCo = new GasCoAdapter();
        PaymentFixture f = new PaymentFixture(gasCo);
        // configuration/data: what an admin does through /api/admin/billers
        f.catalog.addBiller("GASCO", "GasCo", ServiceCategory.ELECTRICITY, "admin");
        f.catalog.putService("GASCO", new PayableService("GAS_BILL", "Gas bill", new BigDecimal("5.00"),
                new BigDecimal("10000.00"), List.of(new InputField("customerNo", "Customer number", "[0-9]{6}")), true),
                "admin");
        Account sara = f.customer("500.00");

        assertEquals(new BigDecimal("77.50"), f.payments.inquire("GASCO", "123456").total());
        BillPayment p = f.payments.pay(new PayBillRequest(sara.getId(), null, "GASCO", "GAS_BILL",
                Map.of("customerNo", "123456"), new BigDecimal("75.00")), null);

        assertEquals(PaymentStatus.COMPLETED, p.status());
        assertEquals(1, gasCo.paid);
        assertEquals(new BigDecimal("422.50"), f.balance(sara.getId()).available());
    }
}
