package com.paylink.paylink_api.biller;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AquaCoAdapter implements BillerAdapter {

    private final RestClient restClient;

    public AquaCoAdapter(
            @Value("${billers.aqua-co.base-url:http://localhost:8082}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    @Override
    public String billerCode() {
        return "AQUA_CO";
    }

    @Override
    public BillInquiry inquire(String accountNumber) {
        String soapEnvelope = """
                <?xml version="1.0" encoding="UTF-8"?>
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                  <soapenv:Body>
                    <GetWaterBillRequest>
                      <SubscriberCode>%s</SubscriberCode>
                    </GetWaterBillRequest>
                  </soapenv:Body>
                </soapenv:Envelope>
                """.formatted(escapeXml(accountNumber));

        String responseXml = restClient.post()
                .uri("/ws/water")
                .contentType(MediaType.TEXT_XML)
                .accept(MediaType.TEXT_XML, MediaType.APPLICATION_XML)
                .body(soapEnvelope.getBytes(StandardCharsets.UTF_8))
                .retrieve()
                .body(String.class);

        if (responseXml == null || responseXml.isBlank()) {
            throw new IllegalStateException("Empty SOAP response from AquaCo inquiry");
        }

        String subscriberCode = extractTag(responseXml, "SubscriberCode");
        String outstandingBalanceRaw = extractTag(responseXml, "OutstandingBalance");
        String currency = extractTag(responseXml, "Curr");
        boolean payable = Boolean.parseBoolean(extractTag(responseXml, "CanPay"));

        BigDecimal dueAmount = new BigDecimal(outstandingBalanceRaw.trim());
        return new BillInquiry(
                subscriberCode.isBlank() ? accountNumber : subscriberCode.trim(),
                dueAmount,
                currency.isBlank() ? "EGP" : currency.trim(),
                payable);
    }

    @Override
    public BillPaymentResult pay(String referenceId, String accountNumber, BigDecimal amount) {
        BillInquiry currentBill = inquire(accountNumber);
        if (amount.compareTo(currentBill.dueAmount()) > 0) {
            throw new IllegalArgumentException(
                    "AquaCo rejects overpayment: amount " + amount + " exceeds due balance " + currentBill.dueAmount());
        }

        String soapEnvelope = """
                <?xml version="1.0" encoding="UTF-8"?>
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
                  <soapenv:Body>
                    <SettleWaterBillRequest>
                      <PaymentRef>%s</PaymentRef>
                      <SubscriberCode>%s</SubscriberCode>
                      <SettlementAmount>%s</SettlementAmount>
                    </SettleWaterBillRequest>
                  </soapenv:Body>
                </soapenv:Envelope>
                """.formatted(escapeXml(referenceId), escapeXml(accountNumber), amount.toPlainString());

        String responseXml = restClient.post()
                .uri("/ws/water")
                .contentType(MediaType.TEXT_XML)
                .accept(MediaType.TEXT_XML, MediaType.APPLICATION_XML)
                .body(soapEnvelope.getBytes(StandardCharsets.UTF_8))
                .retrieve()
                .body(String.class);

        if (responseXml == null || responseXml.isBlank()) {
            throw new IllegalStateException("Empty SOAP response from AquaCo payment");
        }

        String status = extractTag(responseXml, "SettlementStatus");
        String receiptNo = extractTag(responseXml, "ReceiptNo");
        String detail = extractTag(responseXml, "Detail");

        return new BillPaymentResult(
                status.isBlank() ? "COMPLETED" : status.trim(),
                receiptNo.trim(),
                detail.trim());
    }

    private String extractTag(String xml, String tagName) {
        String openTag = "<" + tagName + ">";
        String closeTag = "</" + tagName + ">";
        int start = xml.indexOf(openTag);
        int end = xml.indexOf(closeTag);
        if (start < 0 || end <= start) {
            return "";
        }
        return xml.substring(start + openTag.length(), end);
    }

    private String escapeXml(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}