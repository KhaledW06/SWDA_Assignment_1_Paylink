package com.paylink.paylink_api.billers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Adapters against a tiny in-process HTTP stub, so protocol mapping and timeouts are tested without Docker. */
class BillerAdaptersTest {

    private HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String reply = "";
    private volatile long delayMs = 0;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", ex -> {
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private BillerProperties props(Duration timeout) {
        String base = "http://localhost:" + server.getAddress().getPort();
        return new BillerProperties(base + "/electroco", base + "/aquaco", base + "/topupnet", "http://paylink:8080", timeout);
    }

    private static BillerPaymentRequest request(String amount) {
        return new BillerPaymentRequest("PAY-1", "123456789", new BigDecimal(amount));
    }

    @Test
    void electroCoInquiryReadsAmountDue() {
        reply = "{\"meterNumber\":\"123456789\",\"amountDue\":\"350.00\"}";

        BillInquiry bill = new ElectroCoAdapter(props(Duration.ofSeconds(2))).inquire("123456789");

        assertEquals(new BigDecimal("350.00"), bill.amountDue());
    }

    @Test
    void electroCoPaidIsConfirmedAndSendsTheReference() {
        reply = "{\"status\":\"PAID\",\"receipt\":\"EC-1\"}";

        BillerResult result = new ElectroCoAdapter(props(Duration.ofSeconds(2))).pay(request("350.00"));

        assertEquals(BillerResult.Outcome.CONFIRMED, result.outcome());
        assertTrue(lastBody.get().contains("\"reference\":\"PAY-1\""));
        assertTrue(lastBody.get().contains("\"amount\":\"350.00\""));
    }

    @Test
    void electroCoRefusalKeepsTheBillersErrorCode() {
        status = 422;
        reply = "{\"status\":\"REFUSED\",\"error\":\"EC-500\",\"message\":\"Meter is closed\"}";

        BillerResult result = new ElectroCoAdapter(props(Duration.ofSeconds(2))).pay(request("350.00"));

        assertEquals(BillerResult.Outcome.REFUSED, result.outcome());
        assertEquals("EC-500", result.code());
        assertEquals("Meter is closed", result.message());
    }

    @Test
    void slowBillerBecomesTimeoutNotAnException() {
        delayMs = 1500;
        reply = "{\"status\":\"PAID\"}";

        BillerResult result = new ElectroCoAdapter(props(Duration.ofMillis(300))).pay(request("350.00"));

        assertEquals(BillerResult.Outcome.TIMEOUT, result.outcome());
    }

    @Test
    void aquaCoSpeaksXmlWithItsOwnFieldNames() {
        reply = "<PaymentResponse><TransRef>PAY-1</TransRef><Status>OK</Status></PaymentResponse>";

        BillerResult result = new AquaCoAdapter(props(Duration.ofSeconds(2))).pay(request("120.00"));

        assertEquals(BillerResult.Outcome.CONFIRMED, result.outcome());
        assertTrue(lastBody.get().contains("<PaidAmount>120.00</PaidAmount>"));
        assertTrue(lastBody.get().contains("<TransRef>PAY-1</TransRef>"));
    }

    @Test
    void aquaCoFaultBecomesRefusedWithCodeAndMessage() {
        reply = "<Fault><Code>AQ-422</Code><Message>Amount is above the bill amount</Message></Fault>";

        BillerResult result = new AquaCoAdapter(props(Duration.ofSeconds(2))).pay(request("200.00"));

        assertEquals(BillerResult.Outcome.REFUSED, result.outcome());
        assertEquals("AQ-422", result.code());
        assertEquals("Amount is above the bill amount", result.message());
    }

    @Test
    void aquaCoInquiryParsesDueAmount() {
        reply = "<InquiryResponse><AccountNo>123456</AccountNo><DueAmount>120.00</DueAmount></InquiryResponse>";

        assertEquals(new BigDecimal("120.00"), new AquaCoAdapter(props(Duration.ofSeconds(2))).inquire("123456").amountDue());
    }

    @Test
    void topUpNetAcceptedIsPendingAndTellsTheCallbackUrl() {
        status = 202;
        reply = "{\"status\":\"ACCEPTED\"}";

        BillerResult result = new TopUpNetAdapter(props(Duration.ofSeconds(2))).pay(request("50.00"));

        assertEquals(BillerResult.Outcome.PENDING, result.outcome());
        assertTrue(lastBody.get().contains("\"callbackUrl\":\"http://paylink:8080/api/callbacks/topupnet\""));
    }

    @Test
    void factoryFindsAdaptersByBillerCodeIgnoringCase() {
        BillerProperties p = props(Duration.ofSeconds(1));
        ElectroCoAdapter electro = new ElectroCoAdapter(p);
        BillerAdapterFactory factory = new BillerAdapterFactory(List.of(electro, new AquaCoAdapter(p), new TopUpNetAdapter(p)));

        assertSame(electro, factory.forBiller("electroco"));
        assertTrue(factory.supports("AQUACO"));
        assertThrows(NoSuchElementException.class, () -> factory.forBiller("GASCO"));
    }

    @Test
    void unreachableBillerInquiryFailsClearly() {
        server.stop(0);

        assertThrows(BillerUnavailableException.class,
                () -> new ElectroCoAdapter(props(Duration.ofSeconds(1))).inquire("123456789"));
    }
}
