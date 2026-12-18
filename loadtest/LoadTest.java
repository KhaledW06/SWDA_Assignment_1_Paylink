import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Performance NFR (brief 3.3): 100 payments per second sustained for 1 minute against the mock billers.
 *
 *   java loadtest/LoadTest.java [baseUrl] [ratePerSecond] [seconds]
 *   java loadtest/LoadTest.java http://localhost:8080 100 60
 *
 * Open-loop: requests are started at a fixed rate whether or not earlier ones finished, so a slow
 * server shows up as latency and errors instead of a lower send rate. Payments rotate over enough
 * customers to stay under the velocity rule (5 per 60 s per account) and the daily limit.
 */
public class LoadTest {

    static final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .executor(Executors.newFixedThreadPool(64)).build();

    public static void main(String[] args) throws Exception {
        java.util.Locale.setDefault(java.util.Locale.ROOT); // Western digits in phone numbers and output
        String base = args.length > 0 ? args[0] : "http://localhost:8080";
        int rate = args.length > 1 ? Integer.parseInt(args[1]) : 100;
        int seconds = args.length > 2 ? Integer.parseInt(args[2]) : 60;
        int total = rate * seconds;
        int customers = total / 4 + 1; // at most 4 payments per customer, under the velocity limit of 5

        System.out.printf("Preparing %d customers...%n", customers);
        List<String> ids = Collections.synchronizedList(new ArrayList<>());
        // random start per run: phone numbers must be unique across runs against the same server
        long phoneBase = java.util.concurrent.ThreadLocalRandom.current().nextLong(0, 90_000_000L);
        List<CompletableFuture<Void>> setup = new ArrayList<>();
        for (int i = 0; i < customers; i++) {
            String phone = "011" + String.format("%08d", (phoneBase + i) % 100_000_000L);
            setup.add(post(base + "/api/accounts", "{\"fullName\":\"Load " + i + "\",\"phone\":\"" + phone + "\"}", null)
                    .thenCompose(r -> {
                        String id = field(r.body(), "id");
                        if (r.statusCode() != 201) {
                            System.out.println("Registration failed: " + r.statusCode() + " " + r.body());
                            return CompletableFuture.completedFuture((HttpResponse<String>) null);
                        }
                        ids.add(id);
                        return post(base + "/api/accounts/" + id + "/wallet/top-up",
                                "{\"amount\":\"1000.00\",\"source\":\"CARD\"}", null);
                    }).thenAccept(r -> { }));
            if (setup.size() % 200 == 0) {
                CompletableFuture.allOf(setup.toArray(CompletableFuture[]::new)).join();
            }
        }
        CompletableFuture.allOf(setup.toArray(CompletableFuture[]::new)).join();
        System.out.printf("%d of %d customers ready%n", ids.size(), customers);
        if (ids.size() != customers) {
            System.out.println("Setup incomplete; not starting the load phase.");
            System.exit(2);
        }

        System.out.printf("Sending %d payments at %d/s for %d s...%n", total, rate, seconds);
        long[] latencies = new long[total];
        Map<String, AtomicInteger> outcomes = new ConcurrentHashMap<>();
        CountDownLatch done = new CountDownLatch(total);
        AtomicInteger sent = new AtomicInteger();
        ScheduledExecutorService ticker = Executors.newSingleThreadScheduledExecutor();
        long periodNanos = 1_000_000_000L / rate;
        long start = System.nanoTime();
        ticker.scheduleAtFixedRate(() -> {
            int n = sent.getAndIncrement();
            if (n >= total) {
                return;
            }
            String customer = ids.get(n % ids.size());
            String body = "{\"customerId\":\"" + customer + "\",\"billerCode\":\"ELECTROCO\",\"serviceCode\":\"ELEC_BILL\","
                    + "\"inputs\":{\"meterNumber\":\"123456789\"},\"amount\":\"50.00\"}";
            long t0 = System.nanoTime();
            post(base + "/api/bill-payments", body, "load-" + start + "-" + n).whenComplete((r, e) -> {
                latencies[n] = System.nanoTime() - t0;
                String key = e != null ? "ERROR " + e.getClass().getSimpleName()
                        : r.statusCode() + " " + (r.statusCode() < 300 ? field(r.body(), "status") : field(r.body(), "error"));
                outcomes.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
                done.countDown();
            });
        }, 0, periodNanos, TimeUnit.NANOSECONDS);
        done.await(seconds + 120L, TimeUnit.SECONDS);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        ticker.shutdownNow();

        long[] sorted = latencies.clone();
        java.util.Arrays.sort(sorted);
        int completed = outcomes.getOrDefault("201 COMPLETED", new AtomicInteger()).get();
        System.out.println();
        System.out.println("| Metric | Value |\n|---|---|");
        System.out.printf("| Target | %d payments/s for %d s (%d payments) |%n", rate, seconds, total);
        System.out.printf("| Wall time until last answer | %.1f s |%n", elapsedMs / 1000.0);
        System.out.printf("| Achieved throughput | %.1f payments/s |%n", total * 1000.0 / elapsedMs);
        System.out.printf("| Completed | %d of %d (%.2f%%) |%n", completed, total, 100.0 * completed / total);
        System.out.printf("| Latency p50 / p95 / p99 / max | %d / %d / %d / %d ms |%n", pct(sorted, 50), pct(sorted, 95),
                pct(sorted, 99), sorted[sorted.length - 1] / 1_000_000);
        System.out.println("| Outcomes | " + outcomes + " |");
        System.exit(completed == total ? 0 : 1);
    }

    static long pct(long[] sorted, int p) {
        return sorted[Math.min(sorted.length - 1, (int) Math.ceil(p / 100.0 * sorted.length) - 1)] / 1_000_000;
    }

    static CompletableFuture<HttpResponse<String>> post(String url, String json, String idempotencyKey) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json));
        if (idempotencyKey != null) {
            b.header("Idempotency-Key", idempotencyKey);
        }
        return http.sendAsync(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    static String field(String body, String name) {
        Matcher m = Pattern.compile("\"" + name + "\":\"([^\"]*)\"").matcher(body);
        return m.find() ? m.group(1) : "?";
    }

}
