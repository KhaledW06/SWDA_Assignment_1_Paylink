package com.paylink.paylink_api.payment;

record IdempotencyRecord(String fingerprint, PaymentController.PaymentResponse response) {
}