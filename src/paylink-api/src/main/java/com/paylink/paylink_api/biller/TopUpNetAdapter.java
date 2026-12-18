package com.paylink.paylink_api.biller;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class TopUpNetAdapter implements BillerAdapter {

    private final RestClient restClient;
    private final String callbackUrl;

    public TopUpNetAdapter(
            @Value("${billers.top-up-net.base-url:http://localhost:8083}") String baseUrl,
            @Value("${billers.top-up-net.callback-url:http://localhost:8080/api/billers/callbacks/top-up-net}") String callbackUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.callbackUrl = callbackUrl;
    }

    @Override
    public String billerCode() {
        return "TOP_UP_NET";
    }

    @Override
    public BillInquiry inquire(String accountNumber) {
        TopUpInquiryResponse body = restClient.get()
                .uri("/api/topups/inquiry/{msisdn}", accountNumber)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(TopUpInquiryResponse.class);

        if (body == null) {
            throw new IllegalStateException("Empty response from TopUpNet inquiry");
        }
        return new BillInquiry(
                body.msisdn() != null ? body.msisdn() : accountNumber,
                body.suggestedAmount() != null ? body.suggestedAmount() : BigDecimal.ZERO,
                body.currency() != null ? body.currency() : "EGP",
                body.active());
    }

    @Override
    public BillPaymentResult pay(String referenceId, String accountNumber, BigDecimal amount) {
        TopUpAcceptedResponse body = restClient.post()
                .uri("/api/topups")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new TopUpRequest(referenceId, accountNumber, amount, callbackUrl))
                .retrieve()
                .body(TopUpAcceptedResponse.class);

        if (body == null) {
            throw new IllegalStateException("Empty response from TopUpNet top-up request");
        }
        return new BillPaymentResult(
                body.status() != null ? body.status() : "accepted",
                body.trackingId() != null ? body.trackingId() : referenceId,
                body.message() != null ? body.message() : "Top-up accepted for async processing");
    }

    private record TopUpInquiryResponse(
            String msisdn, BigDecimal suggestedAmount, String currency, boolean active) {
    }

    private record TopUpRequest(
            String referenceId, String msisdn, BigDecimal amount, String callbackUrl) {
    }

    private record TopUpAcceptedResponse(String status, String trackingId, String message) {
    }
}