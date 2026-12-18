package com.paylink.paylink_api.refunds;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** FR-27: a customer's request to get a completed payment back; support decides. */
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

    public RefundRequest(UUID id, UUID paymentId, UUID customerId, BigDecimal amount, String reason, Instant requestedAt) {
        this.id = id;
        this.paymentId = paymentId;
        this.customerId = customerId;
        this.amount = amount;
        this.reason = reason;
        this.requestedAt = requestedAt;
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

    public RefundStatus getStatus() {
        return status;
    }

    public void setStatus(RefundStatus status) {
        this.status = status;
    }

    public String getDecidedBy() {
        return decidedBy;
    }

    public void setDecidedBy(String decidedBy) {
        this.decidedBy = decidedBy;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public void setDecisionNote(String decisionNote) {
        this.decisionNote = decisionNote;
    }
}
