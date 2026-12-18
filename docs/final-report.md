# PayLink — Phase 2 final report

*Draft generated from the repository. Sections marked ✍️ need the team's own words before the PDF
is exported (maximum 15 pages).*

## 1. Team and roles

| Member | Phase 2 role | Led |
|---|---|---|
| Abdelrahman | Architecture lead | Migrations, Accounts and Wallet, Biller Catalog, Fees (Strategy), Fraud (Chain), ADRs, quality analysis, hard cases #3 and #4 |
| Khaled | Quality and DevOps lead | ✍️ what Khaled led |
| Karim | Requirements and product lead | ✍️ what Karim led |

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

Seven patterns; see [patterns/README.md](patterns/README.md) for the folder map and the five notes
(problem, code before, AI prompt and answer, critique, final code).

| Pattern | Where | Why |
|---|---|---|
| Strategy | `fees/strategy` | four fee rules + promotion without a growing switch |
| Chain of Responsibility | `fraud/chain` | ordered fraud rules, first failure wins |
| State | `payment/state` | only the allowed transitions are possible |
| Adapter | `billers` | one class per biller protocol |
| Factory | `billers/BillerAdapterFactory` | adapter chosen by biller code |
| Command | `billpay/RetryCommand`, `RetryScheduler` | timed re-queries of Unknown payments |
| Observer | `messaging`, `reconciliation` | consumers react to payment events |

## 4. Change request: ElectroCo API v2

Field names, piasters and HMAC signatures changed **only** `billers/ElectroCoAdapter.java`, its
test, and two configuration lines. Evidence and file list:
[change-request-electroco-v2.md](change-request-electroco-v2.md).

## 5. Tests and coverage

| | Result |
|---|---|
| Automated tests | **184**, 0 failures (`./mvnw verify`) |
| Line coverage, domain logic | **90.3%** (gate: 70%, enforced by JaCoCo in the build) |
| TDD evidence | Fees: `0f15740` red → `e6c99d0` green → `85674c4` refactor; Fraud: `1c77f02` → `239bf0d` → `71230ea`; Refunds of completed payments (FR-27): `af53a15` red → `6598c6c` green → `30dfa6d` refactor |
| Concurrency | `HardCase4`: 50 repeated two-thread races + a 20-thread race; removing the wallet lock makes 47 of 51 runs fail |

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
sustained and all 6000 payments completed in 3 of 4 valid full runs (median 2–5 ms), but two runs
had 6–8 s stalls whose cause is not yet found. Measured on one laptop without Docker or RabbitMQ.

## 6. Pipeline

`.github/workflows/ci.yml` runs on every push:

1. Lint: `javac -Xlint:all` with warnings as errors; `docker compose config` validation.
2. `mvn verify`: all tests + JaCoCo report + 70% gate; coverage table in the job summary;
   JaCoCo and Surefire reports uploaded as artifacts.
3. Build images for the API and the mock billers.
4. On `main` only: deploy the full stack with compose, health-check `/health`, run a smoke payment
   through the ElectroCo mock, and on failure roll the API back to the previous commit's image
   (`scripts/rollback.sh`). Logs are printed and the stack is stopped at the end.

Deployment options are compared in [deployment-comparison.md](deployment-comparison.md).

## 7. Lessons about AI

Numbers from [prompt-log.md](prompt-log.md), Phase 2 entries 1–13 (architecture track):

| | Count |
|---|---|
| Phase 2 prompt-log entries | 13 |
| AI outputs fixed or rejected | 9 (#2, #3, #5, #6, #7, #8, #10, #11, #12) |
| Caught by the session's own lint/tests | 3 (#2, #9, #12) |
| Accepted as is or with a note | 3 (#1 pending review, #4, #13) |

Where AI helped: boilerplate-heavy code with clear rules (adapters, ledger, tests for every hard
case), and keeping documents consistent with the code. Where it failed: details that only show up
on a clean build or a concurrent run (lint warnings, race conditions), and statements of fact
about the repository (the ADR that claimed a consumer existed; a hash that changed after amend).
What worked: giving it the brief's exact rules as constraints, and checking every claim with a test.

✍️ Team: add your own entries and numbers from Phase 1 and the other Phase 2 tracks.
