package com.paylink.paylink_api.billers;

import java.net.http.HttpTimeoutException;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * TopUpNet: asynchronous. The top-up request is answered "accepted" (PENDING); the final
 * SUCCESS/FAILED arrives later on PayLink's callback endpoint. There is no bill to inquire:
 * the customer chooses the amount.
 */
@Component
public class TopUpNetAdapter implements BillerAdapter {

    private final HttpCalls http;
    private final String url;
    private final String callbackUrl;

    public TopUpNetAdapter(BillerProperties properties) {
        this.http = new HttpCalls(properties.timeout());
        this.url = properties.topupnetUrl() + "/topups";
        this.callbackUrl = properties.callbackBaseUrl() + "/api/callbacks/topupnet";
    }

    @Override
    public String billerCode() {
        return "TOPUPNET";
    }

    @Override
    public BillInquiry inquire(String phoneNumber) {
        return new BillInquiry(billerCode(), phoneNumber, null); // open amount
    }

    @Override
    public BillerResult pay(BillerPaymentRequest request) {
        String body = "{\"phone\":\"" + HttpCalls.escapeJson(request.accountNumber())
                + "\",\"amount\":\"" + request.amount().toPlainString()
                + "\",\"reference\":\"" + HttpCalls.escapeJson(request.reference())
                + "\",\"callbackUrl\":\"" + callbackUrl + "\"}";
        try {
            HttpCalls.Reply reply = http.post(url, "application/json", body, Map.of());
            if (reply.status() == 202 || "ACCEPTED".equals(HttpCalls.json(reply.body(), "status"))) {
                return BillerResult.pending();
            }
            return BillerResult.refused("TU-" + reply.status(), HttpCalls.json(reply.body(), "message"));
        } catch (HttpTimeoutException e) {
            return BillerResult.timeout();
        }
    }

    @Override
    public BillerResult queryStatus(String reference) {
        return BillerResult.pending(); // TopUpNet only reports through callbacks or the settlement file
    }
}
