package com.paylink.paylink_api.payment;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

@Component
public class IdempotencyStore {

    private final Map<String, IdempotencyRecord> records = new ConcurrentHashMap<>();

    public PaymentController.PaymentResponse execute(
            String idempotencyKey,
            String fingerprint,
            Supplier<PaymentController.PaymentResponse> action) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return action.get();
        }

        IdempotencyRecord existing = records.get(idempotencyKey);
        if (existing != null) {
            if (!existing.fingerprint().equals(fingerprint)) {
                throw new IllegalStateException(
                        "Idempotency-Key already used with a different request");
            }
            return existing.response();
        }

        PaymentController.PaymentResponse created = action.get();
        records.putIfAbsent(idempotencyKey, new IdempotencyRecord(fingerprint, created));
        return records.get(idempotencyKey).response();
    }
}   