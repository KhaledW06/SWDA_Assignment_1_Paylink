package com.paylink.paylink_api.billpay;

import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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

/** Bill inquiry, bill payment, support search, TopUpNet callback and retry admin. */
@RestController
public class BillPaymentController {

    private final BillPaymentService service;

    public BillPaymentController(BillPaymentService service) {
        this.service = service;
    }

    public record BillPaymentView(UUID id, String reference, PaymentStatus status, String billerCode, String serviceCode,
                                  String accountNumber, BigDecimal amount, BigDecimal fee, BigDecimal total,
                                  UUID customerId, UUID agentId, String reason, String message,
                                  List<StateChange> history) {
        static BillPaymentView from(BillPayment p) {
            return new BillPaymentView(p.id(), p.reference(), p.status(), p.billerCode(), p.serviceCode(),
                    p.accountNumber(), p.amount(), p.fee(), p.total(), p.customerId(), p.agentId(), p.reason(),
                    p.customerMessage(), p.history());
        }
    }

    public record CallbackRequest(String reference, String status, String message) {
    }

    @GetMapping("/api/billers/{billerCode}/bills/{accountNumber}")
    public BillPaymentService.InquiryQuote inquire(@PathVariable String billerCode, @PathVariable String accountNumber) {
        return service.inquire(billerCode, accountNumber);
    }

    /** Hard case #1: send the same Idempotency-Key twice and get the first payment back. */
    @PostMapping("/api/bill-payments")
    @ResponseStatus(HttpStatus.CREATED)
    public BillPaymentView pay(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                               @RequestBody PayBillRequest request) {
        return BillPaymentView.from(service.pay(request, idempotencyKey));
    }

    @GetMapping("/api/bill-payments/{id}")
    public BillPaymentView get(@PathVariable UUID id) {
        return BillPaymentView.from(service.get(id));
    }

    /** FR-20: support searches by reference and sees the full history. */
    @GetMapping("/api/support/payments")
    public List<BillPaymentView> search(@RequestParam(required = false) String reference,
                                        @RequestParam(required = false) PaymentStatus status,
                                        @RequestParam(required = false) String biller) {
        if (reference != null) {
            return List.of(BillPaymentView.from(service.byReference(reference)));
        }
        return service.find(status, biller).stream().map(BillPaymentView::from).toList();
    }

    /** FR-14 / hard case #6: TopUpNet posts SUCCESS or FAILED; duplicates are ignored and logged. */
    @PostMapping("/api/callbacks/topupnet")
    public Map<String, String> topUpNetCallback(@RequestBody CallbackRequest callback) {
        boolean success = "SUCCESS".equalsIgnoreCase(callback.status());
        BillPaymentService.CallbackOutcome outcome = service.onCallback(callback.reference(), success, callback.message());
        return Map.of("reference", callback.reference(), "outcome", outcome.name());
    }

    @GetMapping("/api/admin/payments/retries")
    public List<String> pendingRetries() {
        return service.pendingRetries();
    }
}
