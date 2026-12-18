package com.paylink.paylink_api.billpay;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.accounts.AccountService;
import com.paylink.paylink_api.accounts.AccountType;
import com.paylink.paylink_api.audit.AuditLog;
import com.paylink.paylink_api.billers.BillInquiry;
import com.paylink.paylink_api.billers.BillerAdapter;
import com.paylink.paylink_api.billers.BillerAdapterFactory;
import com.paylink.paylink_api.billers.BillerPaymentRequest;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.catalog.BillerCatalogService;
import com.paylink.paylink_api.fees.FeeCalculator;
import com.paylink.paylink_api.fees.FeeProperties;
import com.paylink.paylink_api.fraud.FraudCheckService;
import com.paylink.paylink_api.fraud.FraudProperties;
import com.paylink.paylink_api.funds.PaymentFundsService;
import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import com.paylink.paylink_api.wallet.WalletBalance;
import com.paylink.paylink_api.wallet.WalletService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/** Wires the real modules with business-rule values from brief 2.6 and scripted fake billers. */
public class PaymentFixture {

    /** A clock the test moves forward to trigger retries. */
    public static final class MutableClock extends Clock {
        private volatile Instant now;

        MutableClock(Instant start) {
            this.now = start;
        }

        public void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    /** A biller whose answers the test scripts; it counts how often it was paid. */
    public static final class ScriptedBiller implements BillerAdapter {
        private final String code;
        public final ConcurrentLinkedDeque<BillerResult> payAnswers = new ConcurrentLinkedDeque<>();
        public final ConcurrentLinkedDeque<BillerResult> statusAnswers = new ConcurrentLinkedDeque<>();
        public final AtomicInteger payCalls = new AtomicInteger();
        public final AtomicInteger statusCalls = new AtomicInteger();
        public volatile BigDecimal amountDue = new BigDecimal("350.00");

        ScriptedBiller(String code) {
            this.code = code;
        }

        @Override
        public String billerCode() {
            return code;
        }

        @Override
        public BillInquiry inquire(String accountNumber) {
            return new BillInquiry(code, accountNumber, amountDue);
        }

        @Override
        public BillerResult pay(BillerPaymentRequest request) {
            payCalls.incrementAndGet();
            BillerResult next = payAnswers.poll();
            return next == null ? BillerResult.confirmed() : next;
        }

        @Override
        public BillerResult queryStatus(String reference) {
            statusCalls.incrementAndGet();
            BillerResult next = statusAnswers.poll();
            return next == null ? BillerResult.notFound() : next;
        }
    }

    public final MutableClock clock = new MutableClock(Instant.parse("2026-12-18T09:00:00Z"));
    public final AuditLog audit = new AuditLog(clock);
    public final WalletService wallets = new WalletService(audit, clock, ZoneId.of("Africa/Cairo"));
    public final AccountService accounts = new AccountService(wallets, audit);
    public final BillerCatalogService catalog = new BillerCatalogService(audit);
    public final FeeCalculator fees = new FeeCalculator(new FeeProperties(
            new BigDecimal("2.50"), new BigDecimal("2.50"), new BigDecimal("0.015"), new BigDecimal("1.00"),
            new BigDecimal("200.00"), new BigDecimal("2.00"), new BigDecimal("4.00"), new BigDecimal("0.40"),
            new FeeProperties.Promotion("", null, null)));
    public final FraudCheckService fraud = new FraudCheckService(new FraudProperties(
            new BigDecimal("5.00"), new BigDecimal("10000.00"), new BigDecimal("5000.00"), new BigDecimal("30000.00"),
            5, Duration.ofSeconds(60), Duration.ofMinutes(10)), accounts);
    public final ConcurrentLinkedQueue<PaymentFinishedEvent> events = new ConcurrentLinkedQueue<>();
    public final PaymentFundsService funds = new PaymentFundsService(wallets, events::add, clock);
    public final ScriptedBiller electroCo = new ScriptedBiller("ELECTROCO");
    public final ScriptedBiller aquaCo = new ScriptedBiller("AQUACO");
    public final ScriptedBiller topUpNet = new ScriptedBiller("TOPUPNET");
    public final RetryScheduler retries = new RetryScheduler(clock);
    public final BillPaymentService payments;

    public PaymentFixture(BillerAdapter... extraBillers) {
        catalog.seedDefaults();
        List<BillerAdapter> adapters = new java.util.ArrayList<>(List.of(electroCo, aquaCo, topUpNet));
        adapters.addAll(List.of(extraBillers));
        payments = new BillPaymentService(accounts, wallets, catalog, fees, fraud, funds,
                new BillerAdapterFactory(adapters), events::add, retries,
                new BillPaymentProperties(null), clock);
    }

    /** A customer with a funded wallet. Phones must be unique, so each call uses a new one. */
    private final AtomicInteger phones = new AtomicInteger(10000000);

    public Account customer(String balance) {
        return account(AccountType.CUSTOMER, balance);
    }

    public Account account(AccountType type, String balance) {
        Account a = accounts.register("Test " + type, "010" + phones.incrementAndGet(), type);
        if (new BigDecimal(balance).signum() > 0) {
            wallets.topUp(wallets.walletOf(a.getId()).getId(), new BigDecimal(balance), "CARD", "test");
        }
        return a;
    }

    public WalletBalance balance(UUID ownerId) {
        return wallets.balance(wallets.walletOf(ownerId).getId());
    }

    public static PayBillRequest electricity(UUID customer, String amount) {
        return new PayBillRequest(customer, null, "ELECTROCO", "ELEC_BILL", Map.of("meterNumber", "123456789"),
                new BigDecimal(amount));
    }

    public static PayBillRequest water(UUID customer, String amount) {
        return new PayBillRequest(customer, null, "AQUACO", "WATER_BILL", Map.of("accountNumber", "123456"),
                new BigDecimal(amount));
    }

    public static PayBillRequest topUp(UUID customer, String amount) {
        return new PayBillRequest(customer, null, "TOPUPNET", "MOBILE_TOPUP", Map.of("phoneNumber", "01012345678"),
                new BigDecimal(amount));
    }

    public List<PaymentFinishedEvent> eventsFor(UUID paymentId) {
        return events.stream().filter(e -> e.paymentId().equals(paymentId)).toList();
    }
}
