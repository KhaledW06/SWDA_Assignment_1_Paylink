package com.paylink.paylink_api.refunds;

import com.paylink.paylink_api.billpay.BillPaymentService;
import com.paylink.paylink_api.wallet.WalletService;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/** FR-27 (Could): refund of a completed payment, requested by the customer, approved by support. */
public class RefundService {

    public RefundService(BillPaymentService payments, WalletService wallets, Clock clock) {
    }

    public RefundRequest request(UUID paymentId, UUID customerId, String reason) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public RefundRequest approve(UUID requestId, String supportActor) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public RefundRequest decline(UUID requestId, String supportActor, String note) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public List<RefundRequest> list(RefundStatus status) {
        throw new UnsupportedOperationException("not implemented yet");
    }
}
