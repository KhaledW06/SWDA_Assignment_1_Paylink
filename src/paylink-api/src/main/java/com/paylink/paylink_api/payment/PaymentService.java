package com.paylink.paylink_api.payment;

import java.math.BigDecimal;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {

    private final Map<UUID, Payment> payments = new ConcurrentHashMap<>();

    public Payment createPayment(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        Payment payment = new Payment(UUID.randomUUID(), amount);
        payments.put(payment.getId(), payment);
        return payment;
    }

    public Payment getPayment(UUID id) {
        Payment payment = payments.get(id);
        if (payment == null) {
            throw new NoSuchElementException("Payment not found: " + id);
        }
        return payment;
    }

    public Payment holdFunds(UUID id) {
        Payment payment = getPayment(id);
        payment.holdFunds();
        return payment;
    }

    public Payment reject(UUID id) {
        Payment payment = getPayment(id);
        payment.reject();
        return payment;
    }

    public Payment sendToBiller(UUID id) {
        Payment payment = getPayment(id);
        payment.sendToBiller();
        return payment;
    }

    public Payment complete(UUID id) {
        Payment payment = getPayment(id);
        payment.complete();
        return payment;
    }

    public Payment markFailed(UUID id) {
        Payment payment = getPayment(id);
        payment.markFailed();
        return payment;
    }

    public Payment markUnknown(UUID id) {
        Payment payment = getPayment(id);
        payment.markUnknown();
        return payment;
    }

    public Payment refund(UUID id) {
        Payment payment = getPayment(id);
        payment.refund();
        return payment;
    }
}