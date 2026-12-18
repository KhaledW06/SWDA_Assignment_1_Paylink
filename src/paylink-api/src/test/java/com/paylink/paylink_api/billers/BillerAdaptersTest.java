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

    private static final String SECRET = "test-secret";

    private HttpServer server;
    private final AtomicReference<String> lastSignature = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String reply = "";
    private volatile long delayMs = 0;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", ex -> {
            lastBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            lastSignature.set(ex.getRequestHeaders().getFirst("X-Signature"));
            lastPath.set(ex.getRequestURI().getPath());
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
    void electroCoV2InquiryConvertsPiastersToPounds() {
        reply = "{\"meter_id\":\"123456789\",\"due_piasters\":35000}";

        BillInquiry bill = new ElectroCoAdapter(props(Duration.ofSeconds(2)), SECRET).inquire("123456789");

        assertEquals(new BigDecimal("350.00"), bill.amountDue());
        assertEquals("/electroco/v2/bills/123456789", lastPath.get());
    }

    @Test
    void electroCoV2PaymentUsesNewFieldsPiastersAndASignature() {
        reply = "{\"result\":\"SUCCESS\",\"receipt_no\":\"EC2-1\"}";
        ElectroCoAdapter adapter = new ElectroCoAdapter(props(Duration.ofSeconds(2)), SECRET);

        BillerResult result = adapter.pay(request("350.00"));

        assertEquals(BillerResult.Outcome.CONFIRMED, result.outcome());
        assertEquals("{\"meter_id\":\"123456789\",\"amount_piasters\":35000,\"payment_ref\":\"PAY-1\"}", lastBody.get());
        assertEquals(adapter.sign(lastBody.get()), lastSignature.get());
        assertEquals(64, lastSignature.get().length(), "hex HMAC-SHA256");
    }

    @Test
    void electroCoV2RefusalKeepsTheBillersErrorCode() {
        status = 422;
        reply = "{\"result\":\"REFUSED\",\"error_code\":\"EC-500\",\"error_text\":\"Meter is closed\"}";

        BillerResult result = new ElectroCoAdapter(props(Duration.ofSeconds(2)), SECRET).pay(request("350.00"));

        assertEquals(BillerResult.Outcome.REFUSED, result.outcome());
        assertEquals("EC-500", result.code());
        assertEquals("Meter is closed", result.message());
    }

    @Test
    void piasterConversionIsExact() {
        assertEquals(1, ElectroCoAdapter.toPiasters(new BigDecimal("0.01")));
        assertEquals(35050, ElectroCoAdapter.toPiasters(new BigDecimal("350.5")));
        assertEquals(new BigDecimal("0.05"), ElectroCoAdapter.toPounds(5));
    }

    @Test
    void slowBillerBecomesTimeoutNotAnException() {
        delayMs = 1500;
        reply = "{\"result\":\"SUCCESS\"}";

        BillerResult result = new ElectroCoAdapter(props(Duration.ofMillis(300)), SECRET).pay(request("350.00"));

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
        ElectroCoAdapter electro = new ElectroCoAdapter(p, SECRET);
        BillerAdapterFactory factory = new BillerAdapterFactory(List.of(electro, new AquaCoAdapter(p), new TopUpNetAdapter(p)));

        assertSame(electro, factory.forBiller("electroco"));
        assertTrue(factory.supports("AQUACO"));
        assertThrows(NoSuchElementException.class, () -> factory.forBiller("GASCO"));
    }

    @Test
    void unreachableBillerInquiryFailsClearly() {
        server.stop(0);

        assertThrows(BillerUnavailableException.class,
                () -> new ElectroCoAdapter(props(Duration.ofSeconds(1)), SECRET).inquire("123456789"));
    }
}
