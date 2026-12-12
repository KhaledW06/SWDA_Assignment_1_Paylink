package com.paylink.paylink_api.payment;

import com.paylink.paylink_api.payment.state.PaymentStatus;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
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
    public PaymentResponse createPayment(@RequestBody CreatePaymentRequest request) {
        return PaymentResponse.from(paymentService.createPayment(request.amount()));
    }

    @GetMapping("/{id}")
    public PaymentResponse getPayment(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.getPayment(id));
    }

    @PostMapping("/{id}/hold-funds")
    public PaymentResponse holdFunds(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.holdFunds(id));
    }

    @PostMapping("/{id}/reject")
    public PaymentResponse reject(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.reject(id));
    }

    @PostMapping("/{id}/send-to-biller")
    public PaymentResponse sendToBiller(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.sendToBiller(id));
    }

    @PostMapping("/{id}/complete")
    public PaymentResponse complete(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.complete(id));
    }

    @PostMapping("/{id}/fail")
    public PaymentResponse fail(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.markFailed(id));
    }

    @PostMapping("/{id}/unknown")
    public PaymentResponse unknown(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.markUnknown(id));
    }

    @PostMapping("/{id}/refund")
    public PaymentResponse refund(@PathVariable UUID id) {
        return PaymentResponse.from(paymentService.refund(id));
    }
}