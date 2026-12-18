package com.paylink.paylink_api.refunds;

import static com.paylink.paylink_api.billpay.PaymentFixture.electricity;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.PaymentFixture;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.LedgerEntryType;
import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** FR-27: a customer can request a refund of a completed payment; support approves it. */
class RefundServiceTest {

    private final PaymentFixture f = new PaymentFixture();
    private final RefundService refunds = new RefundService(f.payments, f.wallets, f.clock);

    private BillPayment completedPayment(Account customer) {
        BillPayment p = f.payments.pay(electricity(customer.getId(), "350.00"), null);
        assertEquals(PaymentStatus.COMPLETED, p.status());
        return p;
    }

    @Test
    void customerRequestsARefundOfACompletedPayment() {
        Account sara = f.customer("1000.00");
        BillPayment p = completedPayment(sara);

        RefundRequest r = refunds.request(p.id(), sara.getId(), "Paid the wrong meter");

        assertEquals(RefundStatus.PENDING, r.getStatus());
        assertEquals(new BigDecimal("352.50"), r.getAmount());
        assertEquals(new BigDecimal("647.50"), f.balance(sara.getId()).available(), "no money moves before approval");
    }

    @Test
    void approvalCreditsTheWalletWithARefundLedgerEntry() {
        Account sara = f.customer("1000.00");
        BillPayment p = completedPayment(sara);
        RefundRequest r = refunds.request(p.id(), sara.getId(), "Paid the wrong meter");

        RefundRequest approved = refunds.approve(r.getId(), "support:mona");

        assertEquals(RefundStatus.APPROVED, approved.getStatus());
        assertEquals("support:mona", approved.getDecidedBy());
        assertEquals(new BigDecimal("1000.00"), f.balance(sara.getId()).available());
        assertTrue(f.wallets.history(f.wallets.walletOf(sara.getId()).getId()).stream()
                .anyMatch(e -> e.type() == LedgerEntryType.REFUND && p.reference().equals(e.reference())));
        assertEquals(PaymentStatus.COMPLETED, p.status(), "Completed stays final (brief 2.5); the refund is its own record");
    }

    @Test
    void declineMovesNoMoney() {
        Account sara = f.customer("1000.00");
        BillPayment p = completedPayment(sara);
        RefundRequest r = refunds.request(p.id(), sara.getId(), "Changed my mind");

        RefundRequest declined = refunds.decline(r.getId(), "support:mona", "Bill already credited by ElectroCo");

        assertEquals(RefundStatus.DECLINED, declined.getStatus());
        assertEquals("Bill already credited by ElectroCo", declined.getDecisionNote());
        assertEquals(new BigDecimal("647.50"), f.balance(sara.getId()).available());
    }

    @Test
    void approvingTwiceDoesNotPayTwice() {
        Account sara = f.customer("1000.00");
        RefundRequest r = refunds.request(completedPayment(sara).id(), sara.getId(), "Wrong meter");
        refunds.approve(r.getId(), "support:mona");

        assertThrows(IllegalStateException.class, () -> refunds.approve(r.getId(), "support:ali"));
        assertEquals(new BigDecimal("1000.00"), f.balance(sara.getId()).available());
    }

    @Test
    void onlyCompletedPaymentsCanBeRefunded() {
        Account sara = f.customer("1000.00");
        f.electroCo.payAnswers.add(BillerResult.timeout());
        BillPayment unknown = f.payments.pay(electricity(sara.getId(), "350.00"), null);

        assertThrows(IllegalStateException.class, () -> refunds.request(unknown.id(), sara.getId(), "Taking too long"));
    }

    @Test
    void onlyThePayingCustomerCanAsk() {
        Account sara = f.customer("1000.00");
        Account other = f.customer("0");
        BillPayment p = completedPayment(sara);

        assertThrows(IllegalArgumentException.class, () -> refunds.request(p.id(), other.getId(), "Not mine"));
    }

    @Test
    void oneOpenRequestPerPaymentAndAReasonIsRequired() {
        Account sara = f.customer("1000.00");
        BillPayment p = completedPayment(sara);

        assertThrows(IllegalArgumentException.class, () -> refunds.request(p.id(), sara.getId(), " "));
        refunds.request(p.id(), sara.getId(), "Wrong meter");
        assertThrows(IllegalStateException.class, () -> refunds.request(p.id(), sara.getId(), "Again"));
    }

    @Test
    void supportListsPendingRequests() {
        Account sara = f.customer("2000.00");
        RefundRequest first = refunds.request(completedPayment(sara).id(), sara.getId(), "Wrong meter");
        RefundRequest second = refunds.request(completedPayment(sara).id(), sara.getId(), "Duplicate bill");
        refunds.decline(second.getId(), "support:mona", "No");

        List<RefundRequest> pending = refunds.list(RefundStatus.PENDING);

        assertEquals(List.of(first.getId()), pending.stream().map(RefundRequest::getId).toList());
        assertThrows(NoSuchElementException.class, () -> refunds.approve(UUID.randomUUID(), "support:mona"));
    }
}
