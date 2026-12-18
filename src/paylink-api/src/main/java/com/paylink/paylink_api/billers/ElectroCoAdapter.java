package com.paylink.paylink_api.billers;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * ElectroCo API v2 (Phase 2 change request): new field names (meter_id, payment_ref,
 * result/error_code), amounts in piasters (integer), and every request signed with
 * HMAC-SHA256 in the X-Signature header (body for POST, path for GET).
 * PayLink keeps pounds with 2 decimals; the conversion happens only here.
 */
@Component
public class ElectroCoAdapter implements BillerAdapter {

    private final HttpCalls http;
    private final String baseUrl;
    private final byte[] secret;

    @Autowired
    public ElectroCoAdapter(BillerProperties properties,
                            @Value("${paylink.billers.electroco-secret}") String secret) {
        this.http = new HttpCalls(properties.timeout());
        this.baseUrl = properties.electrocoUrl() + "/v2";
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public String billerCode() {
        return "ELECTROCO";
    }

    @Override
    public BillInquiry inquire(String meterNumber) {
        String path = "/electroco/v2/bills/" + meterNumber;
        try {
            HttpCalls.Reply reply = http.get(baseUrl + "/bills/" + meterNumber, Map.of("X-Signature", sign(path)));
            long piasters = Long.parseLong(HttpCalls.json(reply.body(), "due_piasters"));
            return new BillInquiry(billerCode(), meterNumber, toPounds(piasters));
        } catch (HttpTimeoutException e) {
            throw new BillerUnavailableException("ElectroCo inquiry timed out", e);
        }
    }

    @Override
    public BillerResult pay(BillerPaymentRequest request) {
        String body = "{\"meter_id\":\"" + HttpCalls.escapeJson(request.accountNumber())
                + "\",\"amount_piasters\":" + toPiasters(request.amount())
                + ",\"payment_ref\":\"" + HttpCalls.escapeJson(request.reference()) + "\"}";
        try {
            HttpCalls.Reply reply = http.post(baseUrl + "/payments", "application/json", body,
                    Map.of("X-Signature", sign(body)));
            if ("SUCCESS".equals(HttpCalls.json(reply.body(), "result"))) {
                return BillerResult.confirmed();
            }
            return BillerResult.refused(HttpCalls.json(reply.body(), "error_code"),
                    HttpCalls.json(reply.body(), "error_text"));
        } catch (HttpTimeoutException e) {
            return BillerResult.timeout();
        }
    }

    @Override
    public BillerResult queryStatus(String reference) {
        String path = "/electroco/v2/payments/" + reference;
        try {
            HttpCalls.Reply reply = http.get(baseUrl + "/payments/" + reference, Map.of("X-Signature", sign(path)));
            return "SUCCESS".equals(HttpCalls.json(reply.body(), "result")) ? BillerResult.confirmed() : BillerResult.notFound();
        } catch (HttpTimeoutException e) {
            return BillerResult.timeout();
        }
    }

    static long toPiasters(BigDecimal pounds) {
        return pounds.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }

    static BigDecimal toPounds(long piasters) {
        return BigDecimal.valueOf(piasters, 2);
    }

    String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Cannot sign ElectroCo request", e);
        }
    }
}
