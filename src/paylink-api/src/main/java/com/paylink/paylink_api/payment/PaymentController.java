package com.paylink.paylink_api.payment;

import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final IdempotencyStore idempotencyStore;

    public PaymentController(PaymentService paymentService, IdempotencyStore idempotencyStore) {
        this.paymentService = paymentService;
        this.idempotencyStore = idempotencyStore;
    }

    public record CreatePaymentRequest(BigDecimal amount) {
    }

    public record PaymentResponse(UUID id, BigDecimal amount, PaymentStatus status) {
        static PaymentResponse from(Payment payment) {
            return new PaymentResponse(payment.getId(), payment.getAmount(), payment.getStatus());
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse createPayment(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody CreatePaymentRequest request) {
        String fingerprint = "POST /api/payments:" + request.amount();
        return idempotencyStore.execute(
                idempotencyKey,
                fingerprint,
                () -> PaymentResponse.from(paymentService.createPayment(request.amount())));
    }

    @GetMapping("/{id}")
    public PaymentResponse getPayment(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.getPayment(id));
    }

    @PostMapping("/{id}/hold-funds")
    public PaymentResponse holdFunds(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable UUID id) {
        return idempotencyStore.execute(
                idempotencyKey,
                "POST /api/payments/" + id + "/hold-funds",
                () -> PaymentResponse.from(paymentService.holdFunds(id)));
    }

    @PostMapping("/{id}/reject")
    public PaymentResponse reject(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable UUID id) {
        return idempotencyStore.execute(
                idempotencyKey,
                "POST /api/payments/" + id + "/reject",
                () -> PaymentResponse.from(paymentService.reject(id)));
    }

    @PostMapping("/{id}/send-to-biller")
    public PaymentResponse sendToBiller(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable UUID id) {
        return idempotencyStore.execute(
                idempotencyKey,
                "POST /api/payments/" + id + "/send-to-biller",
                () -> PaymentResponse.from(paymentService.sendToBiller(id)));
    }

    @PostMapping("/{id}/complete")
    public PaymentResponse complete(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable UUID id) {
        return idempotencyStore.execute(
                idempotencyKey,
                "POST /api/payments/" + id + "/complete",
                () -> PaymentResponse.from(paymentService.complete(id)));
    }

    @PostMapping("/{id}/fail")
    public PaymentResponse fail(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable UUID id) {
        return idempotencyStore.execute(
                idempotencyKey,
                "POST /api/payments/" + id + "/fail",
                () -> PaymentResponse.from(paymentService.markFailed(id)));
    }

    @PostMapping("/{id}/unknown")
    public PaymentResponse unknown(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable UUID id) {
        return idempotencyStore.execute(
                idempotencyKey,
                "POST /api/payments/" + id + "/unknown",
                () -> PaymentResponse.from(paymentService.markUnknown(id)));
    }

    @PostMapping("/{id}/refund")
    public PaymentResponse refund(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable UUID id) {
        return idempotencyStore.execute(
                idempotencyKey,
                "POST /api/payments/" + id + "/refund",
                () -> PaymentResponse.from(paymentService.refund(id)));
    }
}