package com.paylink.paylink_api.biller;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ElectroCoAdapter implements BillerAdapter {

    private final RestClient restClient;

    public ElectroCoAdapter(
            @Value("${billers.electro-co.base-url:http://localhost:8081}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    @Override
    public String billerCode() {
        return "ELECTRO_CO";
    }

    @Override
    public BillInquiry inquire(String accountNumber) {
        ElectroInquiryResponse body = restClient.get()
                .uri("/api/bills/{accountNumber}", accountNumber)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(ElectroInquiryResponse.class);

        if (body == null) {
            throw new IllegalStateException("Empty response from ElectroCo inquiry");
        }
        return new BillInquiry(
                body.meterNumber(),
                body.amountDue(),
                body.currency() != null ? body.currency() : "EGP",
                body.payable());
    }

    @Override
    public BillPaymentResult pay(String referenceId, String accountNumber, BigDecimal amount) {
        ElectroPaymentResponse body = restClient.post()
                .uri("/api/payments")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ElectroPaymentRequest(referenceId, accountNumber, amount))
                .retrieve()
                .body(ElectroPaymentResponse.class);

        if (body == null) {
            throw new IllegalStateException("Empty response from ElectroCo payment");
        }
        return new BillPaymentResult(body.status(), body.txId(), body.message());
    }

    private record ElectroInquiryResponse(
            String meterNumber, BigDecimal amountDue, String currency, boolean payable) {
    }

    private record ElectroPaymentRequest(String referenceId, String meterNumber, BigDecimal amount) {
    }

    private record ElectroPaymentResponse(String status, String txId, String message) {
    }
}