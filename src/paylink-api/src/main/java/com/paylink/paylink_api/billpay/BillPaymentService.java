package com.paylink.paylink_api.billpay;

import com.paylink.paylink_api.accounts.Account;
import com.paylink.paylink_api.accounts.AccountService;
import com.paylink.paylink_api.billers.BillInquiry;
import com.paylink.paylink_api.billers.BillerAdapter;
import com.paylink.paylink_api.billers.BillerAdapterFactory;
import com.paylink.paylink_api.billers.BillerPaymentRequest;
import com.paylink.paylink_api.billers.BillerResult;
import com.paylink.paylink_api.catalog.Biller;
import com.paylink.paylink_api.catalog.BillerCatalogService;
import com.paylink.paylink_api.catalog.PayableService;
import com.paylink.paylink_api.fees.FeeCalculator;
import com.paylink.paylink_api.fees.FeeQuote;
import com.paylink.paylink_api.fraud.FraudCheckRequest;
import com.paylink.paylink_api.fraud.FraudCheckResult;
import com.paylink.paylink_api.fraud.FraudCheckService;
import com.paylink.paylink_api.funds.PaymentFundsService;
import com.paylink.paylink_api.messaging.PaymentFinishedEvent;
import com.paylink.paylink_api.payment.Payment;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.LedgerEntryType;
import com.paylink.paylink_api.wallet.WalletService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Payment Processing: orchestrates the steps of brief section 2.2 around the State machine.
 * <pre>
 * validate (catalog) -> fee (Strategy) -> fraud (Chain) -> hold (wallet) -> biller (Adapter/Factory)
 *   CONFIRMED -> Completed: capture hold, fee income, agent commission, event
 *   REFUSED   -> Failed -> Refunded: hold released, event with the biller's reason
 *   PENDING   -> stays SentToBiller until the callback (TopUpNet)
 *   TIMEOUT   -> Unknown: money stays held, re-queried by RetryCommands, never refunded automatically
 * </pre>
 */
public class BillPaymentService {

    /** Owner id of PayLink's own fee-income wallet. */
    public static final UUID FEE_INCOME_OWNER = UUID.fromString("00000000-0000-0000-0000-00000000fee0");

    private static final Logger log = LoggerFactory.getLogger(BillPaymentService.class);
    private static final Set<PaymentStatus> AWAITING_BILLER = Set.of(PaymentStatus.SENT_TO_BILLER, PaymentStatus.UNKNOWN);

    private record IdempotentCall(String fingerprint, BillPayment[] result) {
    }

    public enum CallbackOutcome { APPLIED, DUPLICATE_IGNORED }

    private final AccountService accounts;
    private final WalletService wallets;
    private final BillerCatalogService catalog;
    private final FeeCalculator fees;
    private final FraudCheckService fraud;
    private final PaymentFundsService funds;
    private final BillerAdapterFactory billers;
    private final PaymentEventSink events;
    private final RetryScheduler retries;
    private final BillPaymentProperties properties;
    private final Clock clock;
    private final UUID feeWalletId;

    private final Map<UUID, BillPayment> payments = new ConcurrentHashMap<>();
    private final Map<String, IdempotentCall> idempotency = new ConcurrentHashMap<>();

    public BillPaymentService(AccountService accounts, WalletService wallets, BillerCatalogService catalog,
                              FeeCalculator fees, FraudCheckService fraud, PaymentFundsService funds,
                              BillerAdapterFactory billers, PaymentEventSink events, RetryScheduler retries,
                              BillPaymentProperties properties, Clock clock) {
        this.accounts = accounts;
        this.wallets = wallets;
        this.catalog = catalog;
        this.fees = fees;
        this.fraud = fraud;
        this.funds = funds;
        this.billers = billers;
        this.events = events;
        this.retries = retries;
        this.properties = properties;
        this.clock = clock;
        this.feeWalletId = wallets.openWallet(FEE_INCOME_OWNER).getId();
    }

    // ------------------------------------------------------------------ inquiry (FR-8)

    public record InquiryQuote(String billerCode, String accountNumber, BigDecimal amountDue, BigDecimal fee,
                               BigDecimal total) {
    }

    public InquiryQuote inquire(String billerCode, String accountNumber) {
        Biller biller = catalog.get(billerCode);
        BillInquiry bill = billers.forBiller(biller.code()).inquire(accountNumber);
        if (bill.amountDue() == null) {
            return new InquiryQuote(biller.code(), accountNumber, null, null, null); // open amount (top-up)
        }
        FeeQuote quote = fees.quote(biller.code(), biller.category(), bill.amountDue(), clock.instant());
        return new InquiryQuote(biller.code(), accountNumber, quote.amount(), quote.fee(), quote.total());
    }

    // ------------------------------------------------------------------ pay (FR-9, FR-10)

    /**
     * Pays a bill. With an idempotency key, a repeated request returns the first result and never
     * charges twice, even when both copies arrive at the same moment (hard case #1).
     */
    public BillPayment pay(PayBillRequest request, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return doPay(request);
        }
        IdempotentCall call = idempotency.computeIfAbsent(idempotencyKey,
                k -> new IdempotentCall(request.fingerprint(), new BillPayment[1]));
        if (!call.fingerprint().equals(request.fingerprint())) {
            throw new IllegalStateException("Idempotency-Key already used with a different request");
        }
        synchronized (call) {
            if (call.result()[0] == null) {
                call.result()[0] = doPay(request);
            }
            return call.result()[0];
        }
    }

    private BillPayment doPay(PayBillRequest request) {
        if (request.customerId() == null || request.billerCode() == null || request.serviceCode() == null) {
            throw new IllegalArgumentException("customerId, billerCode and serviceCode are required");
        }
        List<String> errors = catalog.validate(request.billerCode(), request.serviceCode(), request.inputs(), request.amount());
        if (request.amount() == null) {
            errors = new ArrayList<>(errors);
            errors.add("Amount is required");
        }
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", errors));
        }
        Account customer = accounts.get(request.customerId());
        UUID payerId = request.agentId() == null ? customer.getId() : accounts.get(request.agentId()).getId();
        Account payer = accounts.get(payerId);
        Biller biller = catalog.get(request.billerCode());
        PayableService service = biller.service(request.serviceCode()).orElseThrow();
        String accountNumber = request.inputs().get(service.fields().get(0).name());

        Instant now = clock.instant();
        BigDecimal amount = request.amount().setScale(2, RoundingMode.HALF_UP);
        FeeQuote quote = fees.quote(biller.code(), biller.category(), amount, now);
        UUID walletId = wallets.walletOf(payerId).getId();
        BillPayment bp = new BillPayment(new Payment(UUID.randomUUID(), amount), customer.getId(), request.agentId(),
                walletId, biller.code(), service.code(), accountNumber, quote.fee(), quote.total());
        payments.put(bp.id(), bp);

        synchronized (bp) {
            bp.record(now, "Payment created: " + amount + " + fee " + quote.fee() + " = " + quote.total() + " EGP");

            FraudCheckResult check = fraud.check(new FraudCheckRequest(payerId, payer.getVerificationLevel(),
                    amount, wallets.spentToday(payerId), now));
            if (!check.approved()) {
                return reject(bp, check.rule() + ": " + check.reason());
            }
            if (funds.reserve(bp.payment(), walletId, quote.total(), actor(bp)) == PaymentStatus.REJECTED) {
                return reject(bp, "Insufficient balance for " + quote.total() + " EGP");
            }
            bp.record(clock.instant(), "Funds held: " + quote.total() + " EGP");

            bp.payment().sendToBiller();
            bp.record(clock.instant(), "Sent to " + biller.code() + " with reference " + bp.reference());
        }
        // The biller call happens outside the lock so a callback can be handled meanwhile.
        BillerResult result = billers.forBiller(biller.code())
                .pay(new BillerPaymentRequest(bp.reference(), accountNumber, amount));
        apply(bp, result, "biller answer");
        return bp;
    }

    private BillPayment reject(BillPayment bp, String reason) {
        if (bp.status() == PaymentStatus.INITIATED) {
            bp.payment().reject();
        }
        bp.reason(reason);
        bp.record(clock.instant(), "Rejected: " + reason);
        publish(bp, "REJECTED", reason, bp.amount());
        return bp;
    }

    // ------------------------------------------------------------------ biller outcomes

    private void apply(BillPayment bp, BillerResult result, String source) {
        synchronized (bp) {
            switch (result.outcome()) {
                case CONFIRMED -> complete(bp, "Biller confirmed (" + source + ")");
                case REFUSED -> fail(bp, reasonOf(result));
                case PENDING -> {
                    if (bp.status() == PaymentStatus.SENT_TO_BILLER) {
                        bp.record(clock.instant(), "Biller accepted; waiting for callback");
                    }
                }
                case TIMEOUT -> toUnknown(bp, result.message());
                case NOT_FOUND -> bp.record(clock.instant(), "Biller has no record of the payment yet (" + source + ")");
                default -> throw new IllegalStateException("Unexpected outcome " + result.outcome());
            }
        }
    }

    private static String reasonOf(BillerResult refused) {
        String code = refused.code() == null ? "" : refused.code() + " ";
        String message = refused.message() == null ? "refused by biller" : refused.message();
        return (code + message).trim();
    }

    /** Completed: hold becomes a charge, PayLink earns the fee, the agent earns 40% of it (FR-16, FR-17). */
    private boolean complete(BillPayment bp, String note) {
        if (!AWAITING_BILLER.contains(bp.status())) {
            return false;
        }
        bp.payment().complete();
        String ref = bp.reference();
        wallets.captureHold(bp.walletId(), ref, actor(bp));
        BigDecimal commission = BigDecimal.ZERO.setScale(2);
        if (bp.agentId() != null) {
            commission = fees.agentCommission(bp.fee());
            wallets.credit(bp.walletId(), LedgerEntryType.COMMISSION, ref, commission, "system",
                    "Agent commission for payment " + ref);
        }
        BigDecimal income = bp.fee().subtract(commission);
        if (income.signum() > 0) {
            wallets.credit(feeWalletId, LedgerEntryType.FEE_INCOME, ref, income, "system", "Fee for payment " + ref);
        }
        bp.record(clock.instant(), note + "; fee income " + income + ", commission " + commission);
        publish(bp, "COMPLETED", null, bp.total());
        return true;
    }

    /** Failed then Refunded: the hold goes back and the customer is told why (hard case #3). */
    private boolean fail(BillPayment bp, String reason) {
        if (!AWAITING_BILLER.contains(bp.status())) {
            return false;
        }
        bp.payment().markFailed();
        bp.reason(reason);
        bp.record(clock.instant(), "Failed: " + reason);
        funds.refundFailed(bp.payment(), bp.walletId(), bp.customerId(), reason, actor(bp));
        bp.record(clock.instant(), "Refunded " + bp.total() + " EGP to the wallet");
        return true;
    }

    /** Unknown: money stays held; re-query later (hard case #2, FR-13). */
    private void toUnknown(BillPayment bp, String why) {
        if (bp.status() != PaymentStatus.SENT_TO_BILLER) {
            return;
        }
        bp.payment().markUnknown();
        bp.record(clock.instant(), "Unknown: " + why + ". Money stays held.");
        scheduleRetry(bp);
    }

    private void scheduleRetry(BillPayment bp) {
        List<Duration> delays = properties.retryDelays();
        int done = bp.retryAttempts();
        if (done >= delays.size()) {
            bp.record(clock.instant(), "Retries exhausted; waiting for reconciliation");
            return;
        }
        retries.schedule(new RequeryCommand(bp, clock.instant().plus(delays.get(done))));
    }

    /** Concrete command: ask the biller about one Unknown payment. */
    private final class RequeryCommand implements RetryCommand {
        private final BillPayment bp;
        private final Instant dueAt;

        RequeryCommand(BillPayment bp, Instant dueAt) {
            this.bp = bp;
            this.dueAt = dueAt;
        }

        @Override
        public Instant dueAt() {
            return dueAt;
        }

        @Override
        public String describe() {
            return "re-query " + bp.billerCode() + " payment " + bp.reference();
        }

        @Override
        public void execute() {
            if (bp.status() != PaymentStatus.UNKNOWN) {
                return;
            }
            int attempt = bp.nextRetryAttempt();
            BillerResult result = billers.forBiller(bp.billerCode()).queryStatus(bp.reference());
            synchronized (bp) {
                bp.record(clock.instant(), "Re-query " + attempt + ": " + result.outcome());
                if (result.outcome() == BillerResult.Outcome.CONFIRMED) {
                    complete(bp, "Biller confirmed on re-query " + attempt);
                } else if (result.outcome() == BillerResult.Outcome.REFUSED) {
                    fail(bp, reasonOf(result));
                } else {
                    scheduleRetry(bp); // NOT_FOUND / TIMEOUT: still not sure, so never refund here
                }
            }
        }
    }

    // ------------------------------------------------------------------ callbacks (FR-14, hard case #6)

    public CallbackOutcome onCallback(String reference, boolean success, String detail) {
        BillPayment bp = byReference(reference);
        synchronized (bp) {
            boolean applied = success
                    ? complete(bp, "Callback: success")
                    : fail(bp, detail == null || detail.isBlank() ? "Top-up failed at the provider" : detail);
            if (!applied) {
                log.info("Duplicate or late callback for {} ignored (status {})", reference, bp.status());
                bp.record(clock.instant(), "Duplicate callback (" + (success ? "success" : "failed") + ") ignored");
                return CallbackOutcome.DUPLICATE_IGNORED;
            }
            return CallbackOutcome.APPLIED;
        }
    }

    // ------------------------------------------------------------------ reconciliation hooks

    /** Reconciliation proved the biller has the payment: Unknown -> Completed. */
    public boolean confirmFromSettlement(String reference) {
        BillPayment bp = byReference(reference);
        synchronized (bp) {
            return bp.status() == PaymentStatus.UNKNOWN && complete(bp, "Confirmed by settlement file");
        }
    }

    /** Reconciliation proved the biller never got it: Unknown -> Failed -> Refunded. */
    public boolean failFromSettlement(String reference) {
        BillPayment bp = byReference(reference);
        synchronized (bp) {
            return bp.status() == PaymentStatus.UNKNOWN && fail(bp, "Biller has no record of the payment (settlement file)");
        }
    }

    // ------------------------------------------------------------------ queries (FR-20)

    public BillPayment get(UUID id) {
        BillPayment bp = payments.get(id);
        if (bp == null) {
            throw new NoSuchElementException("Payment not found: " + id);
        }
        return bp;
    }

    public BillPayment byReference(String reference) {
        try {
            return get(UUID.fromString(reference));
        } catch (IllegalArgumentException e) {
            throw new NoSuchElementException("Payment not found: " + reference);
        }
    }

    public List<BillPayment> find(PaymentStatus status, String billerCode) {
        return payments.values().stream()
                .filter(p -> status == null || p.status() == status)
                .filter(p -> billerCode == null || p.billerCode().equalsIgnoreCase(billerCode))
                .sorted(Comparator.comparing((BillPayment p) -> p.history().get(0).at()))
                .toList();
    }

    public UUID feeWalletId() {
        return feeWalletId;
    }

    public List<String> pendingRetries() {
        return retries.pending();
    }

    // ------------------------------------------------------------------ helpers

    private void publish(BillPayment bp, String state, String reason, BigDecimal amount) {
        try {
            events.publish(new PaymentFinishedEvent(bp.id(), bp.reference(), bp.customerId(), state, reason,
                    amount, clock.instant()));
        } catch (RuntimeException e) {
            // Notifications must never undo or block a payment (hard case #5).
            log.warn("Could not publish {} for {}: {}", state, bp.reference(), e.getMessage());
        }
    }

    private static String actor(BillPayment bp) {
        return bp.agentId() == null ? "customer:" + bp.customerId() : "agent:" + bp.agentId();
    }
}
