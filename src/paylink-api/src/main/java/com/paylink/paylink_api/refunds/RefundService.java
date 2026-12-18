package com.paylink.paylink_api.refunds;

import com.paylink.paylink_api.billpay.BillPayment;
import com.paylink.paylink_api.billpay.BillPaymentService;
import com.paylink.paylink_api.payment.state.PaymentStatus;
import com.paylink.paylink_api.wallet.LedgerEntryType;
import com.paylink.paylink_api.wallet.WalletService;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** FR-27 (Could): refund of a completed payment, requested by the customer, approved by support. */
public class RefundService {

    private final BillPaymentService payments;
    private final WalletService wallets;
    private final Clock clock;
    private final Map<UUID, RefundRequest> requests = new ConcurrentHashMap<>();

    public RefundService(BillPaymentService payments, WalletService wallets, Clock clock) {
        this.payments = payments;
        this.wallets = wallets;
        this.clock = clock;
    }

    public synchronized RefundRequest request(UUID paymentId, UUID customerId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required");
        }
        BillPayment payment = payments.get(paymentId);
        if (!payment.customerId().equals(customerId)) {
            throw new IllegalArgumentException("Only the customer who paid can ask for a refund");
        }
        if (payment.status() != PaymentStatus.COMPLETED) {
            throw new IllegalStateException("Only completed payments can be refunded; this one is " + payment.status());
        }
        for (RefundRequest existing : requests.values()) {
            if (existing.getPaymentId().equals(paymentId) && existing.getStatus() != RefundStatus.DECLINED) {
                throw new IllegalStateException("A refund request already exists for this payment");
            }
        }
        RefundRequest request = new RefundRequest(UUID.randomUUID(), paymentId, customerId, payment.total(),
                reason.strip(), clock.instant());
        requests.put(request.getId(), request);
        return request;
    }

    public synchronized RefundRequest approve(UUID requestId, String supportActor) {
        RefundRequest request = get(requestId);
        if (request.getStatus() != RefundStatus.PENDING) {
            throw new IllegalStateException("Refund request is already " + request.getStatus());
        }
        BillPayment payment = payments.get(request.getPaymentId());
        wallets.credit(payment.walletId(), LedgerEntryType.REFUND, payment.reference(), request.getAmount(),
                supportActor, "Refund approved: " + request.getReason());
        request.setStatus(RefundStatus.APPROVED);
        request.setDecidedBy(supportActor);
        return request;
    }

    public synchronized RefundRequest decline(UUID requestId, String supportActor, String note) {
        RefundRequest request = get(requestId);
        if (request.getStatus() != RefundStatus.PENDING) {
            throw new IllegalStateException("Refund request is already " + request.getStatus());
        }
        request.setStatus(RefundStatus.DECLINED);
        request.setDecidedBy(supportActor);
        request.setDecisionNote(note);
        return request;
    }

    public List<RefundRequest> list(RefundStatus status) {
        List<RefundRequest> result = new ArrayList<>();
        for (RefundRequest r : requests.values()) {
            if (status == null || r.getStatus() == status) {
                result.add(r);
            }
        }
        result.sort((a, b) -> a.getRequestedAt().compareTo(b.getRequestedAt()));
        return result;
    }

    private RefundRequest get(UUID id) {
        RefundRequest request = requests.get(id);
        if (request == null) {
            throw new NoSuchElementException("Refund request not found: " + id);
        }
        return request;
    }
}
