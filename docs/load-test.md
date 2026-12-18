# Load test: 100 payments per second for 1 minute

**NFR (brief 3.3):** 100 payments per second sustained for 1 minute against the mock billers.
**Tool:** `loadtest/LoadTest.java` (plain JDK, no install). Open loop: one request is started every
10 ms whatever happens to earlier ones, so a slow server shows up as latency, not as a lower rate.
Each payment is a real `POST /api/bill-payments` (validation, fee, fraud chain, wallet hold,
ElectroCo v2 call with HMAC, capture, fee income). Customers rotate so no account passes the
velocity rule (5 in 60 s).

```bash
java loadtest/LoadTest.java http://localhost:8080 100 60
```

## Setup used (2026-12-18)

One Windows laptop, 8 logical cores, running everything at once: the API (`-Xmx1g`, H2 in memory,
no RabbitMQ), the mock billers, and the load generator. This is **not** the docker compose stack:
Docker is not installed on that machine. Without a broker, each completed payment's event publish
fails and is logged (by design it never blocks the payment, hard case #5).

## Results (every run, none left out)

| Run | Server | Completed | Throughput | p50 | p95 | p99 | max |
|---|---|---|---|---|---|---|---|
| 1 | after a warm-up | 5860 / 6000 | 100.0/s | 3 ms | 6 ms | 16 ms | 235 ms |
| 2 | same server | **6000 / 6000** | 100.0/s | 2 ms | 6 ms | 449 ms | 1129 ms |
| 3 | same server (3rd run) | 5939 / 6000 | 91.5/s | 2 ms | 6634 ms | 7130 ms | 8055 ms |
| 4 | fresh restart | **6000 / 6000** | 99.0/s | 5 ms | 6304 ms | 7742 ms | 8264 ms |
| 5 (30 s) | same server | **3000 / 3000** | 100.0/s | 2 ms | 10 ms | 54 ms | 171 ms |

- Run 1's 140 failures were a **bug in the load tool**: phone numbers repeated between runs, so
  registration was correctly refused (409) and those customers' payments failed validation. Fixed
  (random start per run; the tool now stops if setup is incomplete).
- Run 3's 61 failures were client-side connection errors while the server stalled.
- No run produced a double charge, a negative balance, or a wrong state.

## Verdict

**Throughput target met; latency is not stable.** The system sustained 100 payments/s for 60 s
with all payments completed in 3 of the 4 valid full runs. Median latency stays at 2–5 ms, but in
two runs some requests stalled for 6–8 s. The cause was not found today: heap was far from full
(225 MB of 1 GB), and closed connections (TIME_WAIT) stayed under 25, which rules out memory and
port exhaustion. Remaining suspects: the failing RabbitMQ connection attempts (on Windows a
refused localhost connection can take about 2 s, and Spring serialises connection creation),
and the load generator sharing the CPU with the server.

## Follow-up runs with thread dumps (2026-12-18, evening)

Same laptop and setup, with `jcmd Thread.print` taken every second during each run.

| Run | Code | Completed | Throughput | p50 | p95 | p99 | max |
|---|---|---|---|---|---|---|---|
| 6 | as above, fresh start | **6000 / 6000** | 100.0/s | 5 ms | 9 ms | 104 ms | 706 ms |
| 7 | same server | **6000 / 6000** | 99.8/s | 4 ms | 10 ms | 52 ms | 171 ms |
| 8 | same server | **6000 / 6000** | 100.0/s | 2 ms | 5 ms | 9 ms | 26 ms |
| 9 | JSON converter restored, no broker | **6000 / 6000** | 96.1/s | **564 ms** | 1533 ms | 2271 ms | 2493 ms |
| 10 | + events sent from a background thread, no broker | **6000 / 6000** | 100.0/s | 2 ms | 5 ms | 13 ms | 378 ms |
| 11 | same server | **6000 / 6000** | 100.0/s | 4 ms | 6 ms | 15 ms | 59 ms |

What the dumps and logs showed:

1. **The 6–8 s stalls did not come back** in runs 6–8. The only moment with many blocked request
   threads (run 6, first second) was one-time class loading for the first JSON responses.
2. **No event had ever left the API.** All 18,000 publishes in runs 6–8 failed with
   `SimpleMessageConverter only supports String, byte[] and Serializable payloads`: the JSON
   message converter had been removed from `RabbitConfig` (commit `e973c6f`). Payments still
   completed, because a failed publish is only logged, so no test noticed. Fixed test-first
   (`PaymentEventSerializationTest`, red `770ebd2` → green `6738d6e`).
3. **With events really sent, a down broker slowed every payment** (run 9): each publish waited
   for a RabbitMQ connection on the request thread. Events are now handed to one background
   thread with a bounded queue (`AsyncPaymentEventSink`, red `b6650ed` → green `8f60792`), and
   latency is back to 2–4 ms with the broker down (runs 10–11; no event dropped).

**Verdict (updated):** the 100 payments/s target was met in all six follow-up runs, and a broker
outage no longer affects payment latency. The cause of the two earlier 6–8 s stalls is still not
proven: they did not reappear in six runs. Still to do: a run against the full `docker compose`
stack with RabbitMQ on a second machine.
