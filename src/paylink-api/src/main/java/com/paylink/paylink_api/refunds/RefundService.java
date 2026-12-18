package com.paylink.paylink_api.refunds;

import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.BillPaymentService;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.LedgerEntryType;
import com.paylink.paylink_api.wallet.WalletService;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FR-27 (Could): refund of a completed payment, requested by the customer, approved by support.
 * Completed stays a final payment state (brief 2.5); the refund is its own record plus a REFUND
 * ledger entry on the wallet that paid, so the ledger still explains every balance (FR-5).
 */
public class RefundService {

    private final BillPaymentService payments;
    private final WalletService wallets;
    private final Clock clock;
    private final Map<UUID, RefundRequest> requests = new ConcurrentHashMap<>();
    private final Map<UUID, RefundRequest> byPayment = new ConcurrentHashMap<>();

    public RefundService(BillPaymentService payments, WalletService wallets, Clock clock) {
        this.payments = payments;
        this.wallets = wallets;
        this.clock = clock;
    }

    public RefundRequest request(UUID paymentId, UUID customerId, String reason) {
        BillPayment payment = payments.get(paymentId);
        if (!payment.customerId().equals(customerId)) {
            throw new IllegalArgumentException("Only the customer who paid can ask for a refund");
        }
        if (payment.status() != PaymentStatus.COMPLETED) {
            throw new IllegalStateException("Only completed payments can be refunded; this one is " + payment.status());
        }
        RefundRequest request = new RefundRequest(UUID.randomUUID(), paymentId, customerId, payment.total(),
                reason, clock.instant());
        RefundRequest winner = byPayment.compute(paymentId,
                (id, existing) -> existing != null && existing.isOpenOrApproved() ? existing : request);
        if (winner != request) {
            throw new IllegalStateException("A refund request already exists for this payment");
        }
        requests.put(request.getId(), request);
        return request;
    }

    public RefundRequest approve(UUID requestId, String supportActor) {
        RefundRequest request = get(requestId);
        BillPayment payment = payments.get(request.getPaymentId());
        synchronized (request) {
            request.approve(supportActor, clock.instant()); // throws if already decided, before any money moves
            wallets.credit(payment.walletId(), LedgerEntryType.REFUND, payment.reference(), request.getAmount(),
                    supportActor, "Refund approved: " + request.getReason());
        }
        return request;
    }

    public RefundRequest decline(UUID requestId, String supportActor, String note) {
        RefundRequest request = get(requestId);
        request.decline(supportActor, note, clock.instant());
        return request;
    }

    public List<RefundRequest> list(RefundStatus status) {
        return requests.values().stream()
                .filter(r -> status == null || r.getStatus() == status)
                .sorted(Comparator.comparing(RefundRequest::getRequestedAt))
                .toList();
    }

    public RefundRequest get(UUID id) {
        RefundRequest request = requests.get(id);
        if (request == null) {
            throw new NoSuchElementException("Refund request not found: " + id);
        }
        return request;
    }
}
