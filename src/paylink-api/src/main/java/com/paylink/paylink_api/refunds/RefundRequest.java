package com.paylink.paylink_api.refunds;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * FR-27: a customer's request to get a completed payment back; support decides.
 * The request guards its own life cycle (PENDING -> APPROVED | DECLINED, decided once),
 * so no caller can approve twice or change a decision.
 */
public class RefundRequest {

    private final UUID id;
    private final UUID paymentId;
    private final UUID customerId;
    private final BigDecimal amount;
    private final String reason;
    private final Instant requestedAt;
    private RefundStatus status = RefundStatus.PENDING;
    private String decidedBy;
    private String decisionNote;
    private Instant decidedAt;

    RefundRequest(UUID id, UUID paymentId, UUID customerId, BigDecimal amount, String reason, Instant requestedAt) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required");
        }
        this.id = id;
        this.paymentId = paymentId;
        this.customerId = customerId;
        this.amount = amount;
        this.reason = reason.strip();
        this.requestedAt = requestedAt;
    }

    synchronized void approve(String actor, Instant at) {
        decide(RefundStatus.APPROVED, actor, null, at);
    }

    synchronized void decline(String actor, String note, Instant at) {
        decide(RefundStatus.DECLINED, actor, note, at);
    }

    private void decide(RefundStatus outcome, String actor, String note, Instant at) {
        if (status != RefundStatus.PENDING) {
            throw new IllegalStateException("Refund request is already " + status);
        }
        status = outcome;
        decidedBy = actor;
        decisionNote = note;
        decidedAt = at;
    }

    /** An approved or pending request blocks a new one for the same payment; a declined one does not. */
    synchronized boolean isOpenOrApproved() {
        return status != RefundStatus.DECLINED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getReason() {
        return reason;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public synchronized RefundStatus getStatus() {
        return status;
    }

    public synchronized String getDecidedBy() {
        return decidedBy;
    }

    public synchronized String getDecisionNote() {
        return decisionNote;
    }

    public synchronized Instant getDecidedAt() {
        return decidedAt;
    }
}
