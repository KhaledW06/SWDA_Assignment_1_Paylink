package com.paylink.paylink_api.billers;

import java.math.BigDecimal;
import java.net.http.HttpTimeoutException;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * AquaCo: SOAP-style XML over HTTP, slow (2-4 s), its own field names (AccountNo, PaidAmount,
 * TransRef) and its own error codes inside a Fault element.
 */
@Component
public class AquaCoAdapter implements BillerAdapter {

    private final HttpCalls http;
    private final String url;

    public AquaCoAdapter(BillerProperties properties) {
        this.http = new HttpCalls(properties.timeout());
        this.url = properties.aquacoUrl() + "/soap";
    }

    @Override
    public String billerCode() {
        return "AQUACO";
    }

    @Override
    public BillInquiry inquire(String accountNumber) {
        String xml = "<InquiryRequest><AccountNo>" + HttpCalls.escapeXml(accountNumber) + "</AccountNo></InquiryRequest>";
        try {
            HttpCalls.Reply reply = http.post(url, "text/xml", xml, Map.of());
            return new BillInquiry(billerCode(), accountNumber, new BigDecimal(HttpCalls.xml(reply.body(), "DueAmount")));
        } catch (HttpTimeoutException e) {
            throw new BillerUnavailableException("AquaCo inquiry timed out", e);
        }
    }

    @Override
    public BillerResult pay(BillerPaymentRequest request) {
        String xml = "<PaymentRequest><AccountNo>" + HttpCalls.escapeXml(request.accountNumber())
                + "</AccountNo><PaidAmount>" + request.amount().toPlainString()
                + "</PaidAmount><TransRef>" + HttpCalls.escapeXml(request.reference()) + "</TransRef></PaymentRequest>";
        try {
            HttpCalls.Reply reply = http.post(url, "text/xml", xml, Map.of());
            if (reply.body().contains("<Fault>")) {
                return BillerResult.refused(HttpCalls.xml(reply.body(), "Code"), HttpCalls.xml(reply.body(), "Message"));
            }
            return "OK".equals(HttpCalls.xml(reply.body(), "Status"))
                    ? BillerResult.confirmed()
                    : BillerResult.refused("AQ-UNKNOWN", "Unexpected AquaCo answer");
        } catch (HttpTimeoutException e) {
            return BillerResult.timeout();
        }
    }

    @Override
    public BillerResult queryStatus(String reference) {
        String xml = "<StatusRequest><TransRef>" + HttpCalls.escapeXml(reference) + "</TransRef></StatusRequest>";
        try {
            HttpCalls.Reply reply = http.post(url, "text/xml", xml, Map.of());
            return "OK".equals(HttpCalls.xml(reply.body(), "Status")) ? BillerResult.confirmed() : BillerResult.notFound();
        } catch (HttpTimeoutException e) {
            return BillerResult.timeout();
        }
    }
}
