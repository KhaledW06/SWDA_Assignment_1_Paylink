package com.paylink.paylink_api.billpay;

import static com.paylink.paylink_api.billpay.PaymentFixture.electricity;
import static com.paylink.paylink_api.billpay.PaymentFixture.water;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.accounts.AccountType;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.LedgerEntryType;
import com.paylink.paylink_api.wallet.WalletBalance;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The happy path of brief section 2.2 (Sara pays 350.00 to ElectroCo) and the main branches. */
class BillPaymentServiceTest {

    private final PaymentFixture f = new PaymentFixture();

    @Test
    void inquiryShowsAmountFeeAndTotal() {
        BillPaymentService.InquiryQuote quote = f.payments.inquire("ELECTROCO", "123456789");

        assertEquals(new BigDecimal("350.00"), quote.amountDue());
        assertEquals(new BigDecimal("2.50"), quote.fee());
        assertEquals(new BigDecimal("352.50"), quote.total());
    }

    @Test
    void sarasPaymentCompletesChargesTotalAndCreditsFeeIncome() {
        Account sara = f.customer("1000.00");

        BillPayment p = f.payments.pay(electricity(sara.getId(), "350.00"), null);

        assertEquals(PaymentStatus.COMPLETED, p.status());
        assertEquals(new BigDecimal("352.50"), p.total());
        WalletBalance balance = f.balance(sara.getId());
        assertEquals(new BigDecimal("647.50"), balance.available());
        assertEquals(new BigDecimal("0.00"), balance.held());
        assertEquals(new BigDecimal("2.50"), f.wallets.balance(f.payments.feeWalletId()).available());
        assertEquals("COMPLETED", f.eventsFor(p.id()).get(0).state());
    }

    @Test
    void agentPaymentEarnsFortyPercentCommission() {
        Account customer = f.customer("0");
        Account agent = f.account(AccountType.AGENT, "1000.00");

        BillPayment p = f.payments.pay(new PayBillRequest(customer.getId(), agent.getId(), "ELECTROCO", "ELEC_BILL",
                Map.of("meterNumber", "123456789"), new BigDecimal("350.00")), null);

        assertEquals(PaymentStatus.COMPLETED, p.status());
        // agent pays 352.50 and gets 1.00 commission back; PayLink keeps 1.50
        assertEquals(new BigDecimal("648.50"), f.balance(agent.getId()).available());
        assertEquals(new BigDecimal("1.50"), f.wallets.balance(f.payments.feeWalletId()).available());
        assertTrue(f.wallets.history(f.wallets.walletOf(agent.getId()).getId()).stream()
                .anyMatch(e -> e.type() == LedgerEntryType.COMMISSION));
    }

    @Test
    void insufficientBalanceIsRejectedWithoutCallingTheBiller() {
        Account poor = f.customer("100.00");

        BillPayment p = f.payments.pay(electricity(poor.getId(), "350.00"), null);

        assertEquals(PaymentStatus.REJECTED, p.status());
        assertTrue(p.reason().contains("Insufficient balance"));
        assertEquals(0, f.electroCo.payCalls.get());
        assertEquals(new BigDecimal("100.00"), f.balance(poor.getId()).available());
    }

    @Test
    void dailyLimitRejectsWithAClearReason() {
        Account basic = f.customer("20000.00");
        f.payments.pay(electricity(basic.getId(), "4900.00"), null);

        BillPayment second = f.payments.pay(electricity(basic.getId(), "200.00"), null);

        assertEquals(PaymentStatus.REJECTED, second.status());
        assertTrue(second.reason().startsWith("DAILY_LIMIT"), second.reason());
    }

    @Test
    void blockedAccountIsRejected() {
        Account sara = f.customer("1000.00");
        f.accounts.block(sara.getId(), "support", "Suspicious activity");

        BillPayment p = f.payments.pay(electricity(sara.getId(), "350.00"), null);

        assertEquals(PaymentStatus.REJECTED, p.status());
        assertTrue(p.reason().startsWith("BLOCKED_ACCOUNT"), p.reason());
    }

    @Test
    void invalidInputsAreRefusedBeforeAnyMoneyMoves() {
        Account sara = f.customer("1000.00");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> f.payments.pay(
                new PayBillRequest(sara.getId(), null, "ELECTROCO", "ELEC_BILL", Map.of("meterNumber", "12"),
                        new BigDecimal("350.00")), null));

        assertTrue(e.getMessage().contains("invalid format"));
        assertEquals(new BigDecimal("1000.00"), f.balance(sara.getId()).available());
    }

    @Test
    void historyShowsEveryStepForSupport() {
        Account sara = f.customer("1000.00");
        f.aquaCo.payAnswers.add(BillerResult.refused("AQ-503", "Account is suspended"));

        BillPayment p = f.payments.pay(water(sara.getId(), "120.00"), null);

        assertEquals(PaymentStatus.REFUNDED, f.payments.byReference(p.reference()).status());
        assertEquals(java.util.List.of(PaymentStatus.INITIATED, PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER,
                        PaymentStatus.FAILED, PaymentStatus.REFUNDED),
                p.history().stream().map(StateChange::status).distinct().toList());
    }
}
