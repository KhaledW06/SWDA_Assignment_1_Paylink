# Quality analysis: performance, availability, modifiability

*One-page analysis of the architecture chosen in ADR 0001–0003 (modular monolith, synchronous
money path, events for notifications and reconciliation, one database with per-module ownership).*

## Performance — target: 100 payments/second for 1 minute (NFR Performance)

| Factor | Effect on throughput | Evidence / mitigation |
|---|---|---|
| In-process calls for fraud, fee, hold | Microseconds per call; no network hop between modules | ADR 0001 |
| Wallet lock is **per wallet**, not global | 100 payments/s from different customers do not wait for each other. Only payments on the *same* wallet are serialised, which is required for correctness. | `WalletService.hold`, `HardCase4ConcurrentPaymentsTest` (20 threads) |
| Notifications are async | `POST /payments` does not wait for SMS (3 retries × 1 s would otherwise add up to ~4 s) | ADR 0002 |
| Biller latency | AquaCo takes 2–4 s per call. With a blocking thread per request, 100 req/s × 4 s ≈ 400 threads busy. Needs a large enough Tomcat pool or virtual threads (Java 21: `spring.threads.virtual.enabled=true`). | Load test: ElectroCo mock path measured; AquaCo's 2–4 s path not load-tested yet |
| Balance = sum of the ledger | Cost grows with the number of entries per wallet. Fine for a demo; production would add a periodic balance snapshot and sum only newer entries. | Known limit |

**Status:** measured with `loadtest/LoadTest.java` (see `load-test.md`): 100 payments/s were sustained for 60 s in all six follow-up runs, every payment completed, median latency 2–5 ms, also with the broker down.

## Availability — "a biller outage does not stop payments to other billers" (NFR Resilience)

- **Biller isolation:** each biller sits behind its own adapter with a 10 s timeout. A dead AquaCo turns AquaCo payments into `Unknown` (money stays held, never auto-refunded). ElectroCo payments use other threads and other adapters.
- **Notification outage:** an SMS provider failure never undoes a payment. Refunds stand even if the event cannot be queued (tested in hard case #3).
- **Single points of failure:** one API container, one SQL Server, one RabbitMQ, all on one laptop. A crash of the API stops everything until Docker restarts it.
- **State in memory (Phase 2 limitation):** wallets and payments live in memory. A restart loses them. Moving the services onto the V1–V3 tables is the most important availability fix.

## Modifiability — "adding a biller touches only Biller Integration and configuration" (NFR Modifiability)

| Change | What changes | What does *not* change |
|---|---|---|
| New biller (hard case #8) | New adapter class + `BillerCatalogService.addBiller/putService` (data) | Payment, Wallet, Fees, Fraud |
| New fee rule (e.g. "percentage with a cap") | New `FeeStrategy` class + one line in `FeeCalculator.apply` | Every other strategy, all callers |
| Change fee values or promotion dates | `application.properties` or `PUT /api/admin/fees` at runtime (FR-24) | Code |
| New fraud rule (e.g. "max 3 billers per hour") | New `FraudRule` subclass + one `linkWith` | Other rules, Payment Processing |
| ElectroCo v2 (change request) | ElectroCo adapter + its config | Core modules (they only see the adapter interface) |
| New notification channel | New consumer of `PaymentFinishedEvent` | Payment and Wallet code |

**Known weak spot:** `FeeProperties` has one field per category. Adding a fifth category means
editing the record and `FeeCalculator.apply`. Loading strategies from the `fee_rules` table would
remove that edit.
