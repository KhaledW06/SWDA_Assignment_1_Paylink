# PayLink — Phase 2 final report

*Draft generated from the repository. Sections marked ✍️ need the team's own words before the PDF
is exported (maximum 15 pages).*

## 1. Team and roles

| Member | Phase 2 role | Led |
|---|---|---|
| Abdelrahman | Architecture lead | Migrations, Accounts and Wallet, Biller Catalog, Fees (Strategy), Fraud (Chain), ADRs, quality analysis, hard cases #3 and #4 |
| Khaled | Quality and DevOps lead | GitHub Actions pipeline (first version), Dockerfile and docker compose, `/health` endpoint, compiler linting, payment states and idempotency keys |
| Karim | Requirements and product lead | Notifications (`NotificationService`, `NotificationConsumer`, `HttpSmsGateway`, 3 retries then UNDELIVERED), mock SMS server with admin switches, hard case #5 (`SmsOutageTest`), notification filtering by TDD, `PaymentStateFactory` and payment service tests, UML diagrams (use case, ER, sequence, state), database init script |

## 2. Architecture overview

A **modular monolith** (ADR 0001) in one Spring Boot application, one package per module, with
ports where one module needs another (`AccountBlockLookup`, `RefundNotifier`, `PaymentEventSink`,
`PaymentRecords`). **Notifications** and **Reconciliation** are event-driven over RabbitMQ
(ADR 0002): Payment Processing publishes `PaymentFinishedEvent` to the topic exchange
`paylink.events`; each module consumes from its own queue. Each module owns its tables (ADR 0003).

```
Customer/Agent ──HTTP──▶ BillPaymentController
                           │
                  BillPaymentService (orchestration, State machine)
      ┌──────────┬─────────┼──────────────┬──────────────────┐
  Catalog    Fees (Strategy)  Fraud (Chain)  Wallet hold/capture  BillerAdapterFactory
  validate   fee + total      4 rules        append-only ledger   ├ ElectroCo v2 (REST, HMAC)
                                                                  ├ AquaCo (SOAP-style XML)
                                                                  └ TopUpNet (async + callback)
                           │ PaymentFinishedEvent
                     RabbitMQ  paylink.events  (payment.*)
                ┌──────────┴───────────┐
       notifications.queue      reconciliation.queue
       SMS + push, 3 retries    EventJournal → daily totals; nightly settlement comparison
```

Payment life cycle (brief 2.5) is enforced by the State pattern; an Unknown payment is re-queried
after 1, 5 and 15 minutes (Command pattern) and never refunded automatically.

Deployment: `docker compose up --build` starts SQL Server (+ init job), RabbitMQ, mock SMS, mock
billers and the API; Flyway applies `migrations/` (V1–V3, 17 tables).

**Known limits** (ADR 0001): wallets, payments and retries are held in memory inside the API
(the JDBC tables exist and are migrated, but the services do not read them yet), and events are
published without a transactional outbox. Both are listed as the next step before any real
deployment (see the deployment comparison).

## 3. Pattern catalogue

Seven patterns; see [patterns/README.md](patterns/README.md) for the folder map, the five notes
(problem, code before, AI prompt and answer, critique, final code) and the Observer design note.

| Pattern | Where | Why |
|---|---|---|
| Strategy | `fees/strategy` | four fee rules + promotion without a growing switch |
| Chain of Responsibility | `fraud/chain` | ordered fraud rules, first failure wins |
| State | `payment/state` | only the allowed transitions are possible |
| Adapter | `billers` | one class per biller protocol |
| Factory | `billers/BillerAdapterFactory` | adapter chosen by biller code |
| Command | `billpay/RetryCommand`, `RetryScheduler` | timed re-queries of Unknown payments |
| Observer | `messaging`, `reconciliation`, `billpay/AsyncPaymentEventSink` | consumers react to payment events without slowing the payment ([note](patterns/observer-payment-events.md)) |

## 4. Change request: ElectroCo API v2

Field names, piasters and HMAC signatures changed **only** `billers/ElectroCoAdapter.java`, its
test, and two configuration lines. Evidence and file list:
[change-request-electroco-v2.md](change-request-electroco-v2.md).

## 5. Tests and coverage

| | Result |
|---|---|
| Automated tests | **192**, 0 failures (`./mvnw verify`) |
| Line coverage, domain logic | **90.3%** (gate: 70%, enforced by JaCoCo in the build) |
| TDD evidence | Fees: `0f15740` red → `e6c99d0` green → `85674c4` refactor; Fraud: `1c77f02` → `239bf0d` → `71230ea`; Refunds of completed payments (FR-27): `af53a15` red → `6598c6c` green → `30dfa6d` refactor; notification filtering (FR-22): `36ec7fe` red → `65724de` green → `38576bf` refactor (details below); capped percentage fee: `d4e765c` red → `f1aae2a` green (the green commit deleted the test; restored); payment events reach RabbitMQ as JSON: `770ebd2` red → `6738d6e` green; events published off the request thread: `b6650ed` red → `8f60792` green |
| Concurrency | `HardCase4`: 50 repeated two-thread races + a 20-thread race; removing the wallet lock makes 47 of 51 runs fail |

### TDD evidence: notification filtering (FR-22)

A customer is notified only when a payment reaches a final state: Completed, Rejected or Refunded. Events for any other state (for example Initiated or Funds Held) must produce no SMS, no push message and no notification_log row. This stops customers from receiving messages about intermediate steps.

The feature was built test-first, in the red, green, refactor cycle, with one commit per step.

| Step | Commit | What changed |
|---|---|---|
| Red | 36ec7fe "Add tests for NotificationService handling states" | Added the test ignoresStatesThatAreNotFinished to NotificationServiceTest. It sends an event in the Initiated state and verifies that the SMS gateway and the database are never touched. It failed, because the service notified on every state. |
| Green | 65724de "Update NotificationService.java" | Added the set NOTIFY_STATES (Completed, Rejected, Refunded) and an early return at the start of notifyCustomer. This is the smallest change that makes the test pass. |
| Refactor | 38576bf "Update NotificationService.java" and 7b8ee43 "Add test for unexpected state in NotificationService" | textFor no longer returns a generic fallback for unexpected states. It throws IllegalStateException, and the test textForUnexpectedStateFailsLoudly covers it. All other tests stayed green. |

Between red and green, a few commits fixed mistakes unrelated to the logic. The test file was first placed in a wrong folder, and a duplicate CHANNELS declaration broke compilation (a956052). They changed no behaviour.

Seeing the test fail first showed that it can detect the bug. A test written after the code might pass for the wrong reason.

The notification tests now cover three behaviours: the state filter (this feature), the retry rule (one attempt plus three retries per channel, then UNDELIVERED), and the SMS-outage case from hard case #5, where the payment stays Completed. The CI pipeline runs all of them on every push and enforces at least 70% line coverage on the domain logic.

Hard cases (brief 2.7), one automated test each:

| # | Test |
|---|---|
| 1 duplicate request | `hardcases/HardCase1DuplicateRequestTest` (incl. 8 concurrent copies) |
| 2 biller takes 12 s | `hardcases/HardCase2SlowBillerUnknownTest` + `BillerAdaptersTest#slowBillerBecomesTimeoutNotAnException` |
| 3 AquaCo refuses | `hardcases/HardCase3BillerRefusalRefundTest`, `NotificationServiceTest#refundSmsTellsTheCustomerWhy` |
| 4 concurrent payments | `hardcases/HardCase4ConcurrentPaymentsTest` |
| 5 SMS provider down | `messaging/SmsOutageTest` |
| 6 duplicate callback | `hardcases/HardCase6DuplicateCallbackTest` |
| 7 settlement mismatch | `hardcases/HardCase7SettlementMismatchTest` |
| 8 new biller | `hardcases/HardCase8NewBillerTest` |

Performance (100 payments/s for 1 minute), details in [load-test.md](load-test.md): the rate was
sustained in all six follow-up runs with every payment completed (median 2–5 ms). Two earlier runs
had 6–8 s stalls that did not come back and whose cause is not proven. The follow-up runs found
that no payment event had ever reached RabbitMQ (missing JSON converter) and that, once fixed, a
down broker slowed every payment to a 564 ms median; both are fixed test-first (Section 5, TDD row).
Measured on one laptop without Docker or RabbitMQ.

## 6. Pipeline

`.github/workflows/ci.yml` runs on every push:

1. Lint: `javac -Xlint:all` with warnings as errors; `docker compose config` validation.
2. `mvn verify`: all tests + JaCoCo report + 70% gate; coverage table in the job summary;
   JaCoCo and Surefire reports uploaded as artifacts.
3. Build images for the API and the mock billers.
4. On `main` only: deploy the full stack with compose, health-check `/health`, run a smoke payment
   through the ElectroCo mock, and on failure roll the API back to the previous commit's image
   (`scripts/rollback.sh`). A rollback drill then runs on every deploy: it rolls the API back to
   the previous image, health-checks and smoke-tests it, rolls forward again and checks again, so
   the documented rollback is proven to work. Logs are printed and the stack is stopped at the end.

Deployment options are compared in [deployment-comparison.md](deployment-comparison.md).

## 7. Lessons about AI

Numbers from [prompt-log.md](prompt-log.md), Phase 2, architecture track (Abdelrahman):

| | Count |
|---|---|
| Phase 2 prompt-log entries | 4 |
| AI outputs fixed | 3 (#1 refund on a non-Failed payment, #2 one escape for JSON and XML, #4 lint checked on an incremental build) |
| AI suggestions rejected | 1 (#3 refunding an Unknown payment when the biller says "not found") |

Where AI helped: boilerplate-heavy code with clear rules (adapters, ledger, tests for every hard
case), and keeping documents consistent with the code. Where it failed: details that only show up
on a clean build (lint warnings), and business rules it did not weigh on its own (it offered to
refund an Unknown payment, which the brief forbids).
What worked: giving it the brief's exact rules as constraints, and checking every claim with a test.

✍️ Team: add your own entries and numbers from Phase 1 and the other Phase 2 tracks.
