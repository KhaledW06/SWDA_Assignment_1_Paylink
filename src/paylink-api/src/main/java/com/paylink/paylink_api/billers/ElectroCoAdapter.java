package com.paylink.paylink_api.billers;

import java.math.BigDecimal;
import java.net.http.HttpTimeoutException;
import java.util.Map;
import org.springframework.stereotype.Component;

/** ElectroCo API v1: REST + JSON, amounts in pounds as strings, fast and synchronous. */
@Component
public class ElectroCoAdapter implements BillerAdapter {

    private final HttpCalls http;
    private final String baseUrl;

    public ElectroCoAdapter(BillerProperties properties) {
        this.http = new HttpCalls(properties.timeout());
        this.baseUrl = properties.electrocoUrl() + "/v1";
    }

    @Override
    public String billerCode() {
        return "ELECTROCO";
    }

    @Override
    public BillInquiry inquire(String meterNumber) {
        try {
            HttpCalls.Reply reply = http.get(baseUrl + "/bills/" + meterNumber, Map.of());
            return new BillInquiry(billerCode(), meterNumber, new BigDecimal(HttpCalls.json(reply.body(), "amountDue")));
        } catch (HttpTimeoutException e) {
            throw new BillerUnavailableException("ElectroCo inquiry timed out", e);
        }
    }

    @Override
    public BillerResult pay(BillerPaymentRequest request) {
        String body = "{\"meterNumber\":\"" + HttpCalls.escapeJson(request.accountNumber())
                + "\",\"amount\":\"" + request.amount().toPlainString()
                + "\",\"reference\":\"" + HttpCalls.escapeJson(request.reference()) + "\"}";
        try {
            HttpCalls.Reply reply = http.post(baseUrl + "/payments", "application/json", body, Map.of());
            if ("PAID".equals(HttpCalls.json(reply.body(), "status"))) {
                return BillerResult.confirmed();
            }
            return BillerResult.refused(HttpCalls.json(reply.body(), "error"), HttpCalls.json(reply.body(), "message"));
        } catch (HttpTimeoutException e) {
            return BillerResult.timeout();
        }
    }

    @Override
    public BillerResult queryStatus(String reference) {
        try {
            HttpCalls.Reply reply = http.get(baseUrl + "/payments/" + reference, Map.of());
            return "PAID".equals(HttpCalls.json(reply.body(), "status")) ? BillerResult.confirmed() : BillerResult.notFound();
        } catch (HttpTimeoutException e) {
            return BillerResult.timeout();
        }
    }
}
