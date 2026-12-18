import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Mock billers for PayLink (brief section 2.4). Run with: java MockBillers.java
 *
 * ElectroCo v1  REST JSON, fast           GET  /electroco/v1/bills/{meter}
 *                                          POST /electroco/v1/payments
 *                                          GET  /electroco/v1/payments/{reference}
 * ElectroCo v2  REST JSON, piasters, HMAC  GET  /electroco/v2/bills/{meter}
 *                                          POST /electroco/v2/payments          (header X-Signature)
 *                                          GET  /electroco/v2/payments/{ref}
 * AquaCo        SOAP-style XML, 2-4 s      POST /aquaco/soap  (InquiryRequest | PaymentRequest | StatusRequest)
 * TopUpNet      async REST JSON            POST /topupnet/topups -> 202 ACCEPTED, then calls callbackUrl
 * Settlement    CSV of received payments   GET  /settlement/{biller}
 *
 * Failure switches (per biller): POST /admin/{biller}?delayMs=12000&fail=true&duplicateCallback=true
 * Reset: POST /admin/{biller}/reset      State: GET /admin/state
 */
public class MockBillers {

    record Behaviour(long delayMs, boolean fail, boolean duplicateCallback, String callbackStatus) { }

    record Received(String reference, BigDecimal amount, String status) { }

    static final Map<String, Behaviour> behaviours = new ConcurrentHashMap<>();
    static final Map<String, Map<String, Received>> received = new ConcurrentHashMap<>();
    static final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    static final HttpClient http = HttpClient.newHttpClient();
    static final String SECRET = System.getenv().getOrDefault("ELECTROCO_V2_SECRET", "electroco-demo-secret");
    static final long CALLBACK_DELAY_MS = Long.parseLong(System.getenv().getOrDefault("TOPUPNET_CALLBACK_DELAY_MS", "3000"));

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "9000"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newFixedThreadPool(32));
        server.createContext("/electroco/v1", MockBillers::electroV1);
        server.createContext("/electroco/v2", MockBillers::electroV2);
        server.createContext("/aquaco/soap", MockBillers::aqua);
        server.createContext("/topupnet/topups", MockBillers::topUp);
        server.createContext("/settlement", MockBillers::settlement);
        server.createContext("/admin", MockBillers::admin);
        server.createContext("/health", ex -> send(ex, 200, "text/plain", "UP"));
        server.start();
        System.out.println("Mock billers listening on " + port);
    }

    // ---------------------------------------------------------------- ElectroCo v1

    static void electroV1(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        Behaviour b = behaviour("electroco");
        sleep(b.delayMs());
        if (path.startsWith("/electroco/v1/bills/")) {
            String meter = path.substring("/electroco/v1/bills/".length());
            send(ex, 200, "application/json",
                    "{\"meterNumber\":\"" + meter + "\",\"amountDue\":\"350.00\",\"customerName\":\"Sara\"}");
        } else if (path.equals("/electroco/v1/payments") && "POST".equals(ex.getRequestMethod())) {
            String body = body(ex);
            String reference = json(body, "reference");
            BigDecimal amount = new BigDecimal(json(body, "amount"));
            if (b.fail()) {
                send(ex, 422, "application/json", "{\"status\":\"REFUSED\",\"error\":\"EC-500\",\"message\":\"Meter is closed\"}");
                return;
            }
            record("electroco", new Received(reference, amount, "PAID"));
            send(ex, 200, "application/json", "{\"status\":\"PAID\",\"receipt\":\"EC-" + shortId() + "\"}");
        } else if (path.startsWith("/electroco/v1/payments/")) {
            statusJson(ex, "electroco", path.substring("/electroco/v1/payments/".length()), "status", "PAID", "NOT_FOUND");
        } else {
            send(ex, 404, "text/plain", "not found");
        }
    }

    // ---------------------------------------------------------------- ElectroCo v2 (change request)

    static void electroV2(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        Behaviour b = behaviour("electroco");
        sleep(b.delayMs());
        String body = body(ex);
        String signed = "POST".equals(ex.getRequestMethod()) ? body : path;
        String signature = ex.getRequestHeaders().getFirst("X-Signature");
        if (signature == null || !signature.equalsIgnoreCase(hmac(signed))) {
            send(ex, 401, "application/json", "{\"result\":\"ERROR\",\"error_code\":\"BAD_SIGNATURE\"}");
            return;
        }
        if (path.startsWith("/electroco/v2/bills/")) {
            String meter = path.substring("/electroco/v2/bills/".length());
            send(ex, 200, "application/json", "{\"meter_id\":\"" + meter + "\",\"due_piasters\":35000}");
        } else if (path.equals("/electroco/v2/payments")) {
            String reference = json(body, "payment_ref");
            long piasters = Long.parseLong(json(body, "amount_piasters"));
            if (b.fail()) {
                send(ex, 422, "application/json", "{\"result\":\"REFUSED\",\"error_code\":\"EC-500\",\"error_text\":\"Meter is closed\"}");
                return;
            }
            record("electroco", new Received(reference, BigDecimal.valueOf(piasters, 2), "PAID"));
            send(ex, 200, "application/json", "{\"result\":\"SUCCESS\",\"receipt_no\":\"EC2-" + shortId() + "\"}");
        } else if (path.startsWith("/electroco/v2/payments/")) {
            statusJson(ex, "electroco", path.substring("/electroco/v2/payments/".length()), "result", "SUCCESS", "NOT_FOUND");
        } else {
            send(ex, 404, "text/plain", "not found");
        }
    }

    // ---------------------------------------------------------------- AquaCo (SOAP-style XML, slow)

    static final BigDecimal AQUA_BILL = new BigDecimal("120.00");

    static void aqua(HttpExchange ex) throws IOException {
        Behaviour b = behaviour("aquaco");
        sleep(b.delayMs() > 0 ? b.delayMs() : 2000 + (long) (Math.random() * 2000));
        String xml = body(ex);
        if (xml.contains("<InquiryRequest>")) {
            String account = xml(xml, "AccountNo");
            send(ex, 200, "text/xml", "<InquiryResponse><AccountNo>" + account + "</AccountNo><DueAmount>"
                    + AQUA_BILL + "</DueAmount></InquiryResponse>");
        } else if (xml.contains("<PaymentRequest>")) {
            String ref = xml(xml, "TransRef");
            BigDecimal paid = new BigDecimal(xml(xml, "PaidAmount"));
            if (b.fail()) {
                send(ex, 200, "text/xml", fault("AQ-503", "Account is suspended"));
            } else if (paid.compareTo(AQUA_BILL) > 0) {
                send(ex, 200, "text/xml", fault("AQ-422", "Amount is above the bill amount"));
            } else {
                record("aquaco", new Received(ref, paid, "PAID"));
                send(ex, 200, "text/xml", "<PaymentResponse><TransRef>" + ref + "</TransRef><Status>OK</Status></PaymentResponse>");
            }
        } else if (xml.contains("<StatusRequest>")) {
            String ref = xml(xml, "TransRef");
            Received r = received.getOrDefault("aquaco", Map.of()).get(ref);
            send(ex, 200, "text/xml", "<StatusResponse><TransRef>" + ref + "</TransRef><Status>"
                    + (r == null ? "NOT_FOUND" : "OK") + "</Status></StatusResponse>");
        } else {
            send(ex, 400, "text/xml", fault("AQ-400", "Unknown request"));
        }
    }

    static String fault(String code, String message) {
        return "<Fault><Code>" + code + "</Code><Message>" + message + "</Message></Fault>";
    }

    // ---------------------------------------------------------------- TopUpNet (async with callback)

    static void topUp(HttpExchange ex) throws IOException {
        Behaviour b = behaviour("topupnet");
        sleep(b.delayMs());
        String body = body(ex);
        String reference = json(body, "reference");
        BigDecimal amount = new BigDecimal(json(body, "amount"));
        String callbackUrl = json(body, "callbackUrl");
        send(ex, 202, "application/json", "{\"status\":\"ACCEPTED\",\"reference\":\"" + reference + "\"}");

        String result = b.fail() ? "FAILED" : (b.callbackStatus() == null ? "SUCCESS" : b.callbackStatus());
        if ("SUCCESS".equals(result)) {
            record("topupnet", new Received(reference, amount, "PAID"));
        }
        String payload = "{\"reference\":\"" + reference + "\",\"status\":\"" + result + "\"}";
        int times = b.duplicateCallback() ? 2 : 1;
        for (int i = 0; i < times; i++) {
            scheduler.schedule(() -> postCallback(callbackUrl, payload), CALLBACK_DELAY_MS + i * 500L, TimeUnit.MILLISECONDS);
        }
    }

    static void postCallback(String url, String payload) {
        try {
            http.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(5)).POST(HttpRequest.BodyPublishers.ofString(payload)).build(),
                    HttpResponse.BodyHandlers.discarding());
        } catch (Exception e) {
            System.out.println("Callback to " + url + " failed: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- settlement file and admin

    static void settlement(HttpExchange ex) throws IOException {
        String biller = ex.getRequestURI().getPath().substring("/settlement/".length()).toLowerCase();
        StringBuilder csv = new StringBuilder("reference,amount,status\n");
        received.getOrDefault(biller, Map.of()).values()
                .forEach(r -> csv.append(r.reference()).append(',').append(r.amount()).append(',').append(r.status()).append('\n'));
        send(ex, 200, "text/csv", csv.toString());
    }

    static void admin(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (path.equals("/admin/state")) {
            send(ex, 200, "text/plain", "behaviours=" + behaviours + "\nreceived=" + received);
            return;
        }
        String biller = path.substring("/admin/".length()).toLowerCase();
        if (biller.endsWith("/reset")) {
            behaviours.remove(biller.substring(0, biller.length() - "/reset".length()));
            send(ex, 200, "text/plain", "reset");
            return;
        }
        Map<String, String> q = query(ex.getRequestURI().getRawQuery());
        // settlement-only entry, used to demo hard case #7 (biller has a payment PayLink marked Failed)
        if (q.containsKey("settle")) {
            record(biller, new Received(q.get("settle"), new BigDecimal(q.getOrDefault("amount", "0.00")), "PAID"));
        }
        Behaviour b = new Behaviour(Long.parseLong(q.getOrDefault("delayMs", "0")),
                Boolean.parseBoolean(q.getOrDefault("fail", "false")),
                Boolean.parseBoolean(q.getOrDefault("duplicateCallback", "false")),
                q.get("callbackStatus"));
        behaviours.put(biller, b);
        send(ex, 200, "text/plain", biller + " -> " + b);
    }

    // ---------------------------------------------------------------- helpers

    static Behaviour behaviour(String biller) {
        return behaviours.getOrDefault(biller, new Behaviour(0, false, false, null));
    }

    static void record(String biller, Received r) {
        received.computeIfAbsent(biller, k -> new ConcurrentHashMap<>()).put(r.reference(), r);
    }

    static void statusJson(HttpExchange ex, String biller, String ref, String field, String found, String missing)
            throws IOException {
        boolean known = received.getOrDefault(biller, Map.of()).containsKey(ref);
        send(ex, 200, "application/json", "{\"" + field + "\":\"" + (known ? found : missing) + "\"}");
    }

    static String hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String body(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    static String json(String body, String field) {
        Matcher m = Pattern.compile("\"" + field + "\"\\s*:\\s*\"?([^\",}]*)\"?").matcher(body);
        return m.find() ? m.group(1).trim() : "";
    }

    static String xml(String body, String tag) {
        Matcher m = Pattern.compile("<" + tag + ">([^<]*)</" + tag + ">").matcher(body);
        return m.find() ? m.group(1).trim() : "";
    }

    static Map<String, String> query(String raw) {
        Map<String, String> map = new ConcurrentHashMap<>();
        if (raw != null) {
            for (String pair : raw.split("&")) {
                String[] kv = pair.split("=", 2);
                if (kv.length == 2) {
                    map.put(kv[0], kv[1]);
                }
            }
        }
        return map;
    }

    static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    static void sleep(long ms) {
        if (ms > 0) {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    static void send(HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
