package com.paylink.paylink_api.refunds;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RefundController {

    private final RefundService refunds;

    public RefundController(RefundService refunds) {
        this.refunds = refunds;
    }

    public record RefundAsk(UUID customerId, String reason) {
    }

    public record Decision(String note) {
    }

    @PostMapping("/api/bill-payments/{paymentId}/refund-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RefundRequest request(@PathVariable UUID paymentId, @RequestBody RefundAsk ask) {
        return refunds.request(paymentId, ask.customerId(), ask.reason());
    }

    @GetMapping("/api/support/refund-requests")
    public List<RefundRequest> list(@RequestParam(required = false) RefundStatus status) {
        return refunds.list(status);
    }

    @PostMapping("/api/support/refund-requests/{id}/approve")
    public RefundRequest approve(@PathVariable UUID id,
                                 @RequestHeader(value = "X-Actor", defaultValue = "support") String actor) {
        return refunds.approve(id, actor);
    }

    @PostMapping("/api/support/refund-requests/{id}/decline")
    public RefundRequest decline(@PathVariable UUID id,
                                 @RequestHeader(value = "X-Actor", defaultValue = "support") String actor,
                                 @RequestBody(required = false) Decision decision) {
        return refunds.decline(id, actor, decision == null ? null : decision.note());
    }
}
