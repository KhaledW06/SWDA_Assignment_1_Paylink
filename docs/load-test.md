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

**Next step:** rerun against `docker compose up` (with RabbitMQ present) on a second machine,
and take a thread dump while a stall is happening.
