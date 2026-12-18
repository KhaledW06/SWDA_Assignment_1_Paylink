# PayLink — Phase 2 final report

- **Course:** Software Design and Architecture, year project, Phase 2 · **Date:** 18 December 2026
- **Repository:** `github.com/KhaledW06/SWDA_Assignment_1_Paylink` · **Submission tag:** `final`
- **Team:** Abdelrahman, Karim, Khaled · **Demo video:** link to be added

## 1. Summary

PayLink is a wallet for paying bills (electricity, water, mobile top-up, internet) through three
external billers. Phase 2 turned the Phase 1 requirements and design into a running system:

| | Delivered |
|---|---|
| Modules | 8 business modules in one Spring Boot 4.2 / Java 21 application (Section 3) |
| Database | 18 tables in 3 Flyway migrations (`migrations/V1–V3`), money as `DECIMAL(12,2)` |
| API | 42 REST operations, documented with OpenAPI / Swagger UI |
| Billers | 3 mock billers with different protocols (REST/JSON, SOAP-style XML, async callback) and fault switches |
| Patterns | 7: Strategy, Chain of Responsibility, State, Adapter, Factory, Command, Observer |
| Decisions | 3 ADRs, a 1-page quality analysis, a 1-page deployment comparison |
| Tests | 192 automated tests, 0 failures; 90.3% line coverage on domain logic (gate 70%) |
| Hard cases | all 8 from brief 2.7 covered by automated tests |
| Pipeline | GitHub Actions: lint, tests, coverage gate, images, local deploy, health check, smoke test, rollback drill |
| Change request | ElectroCo API v2 absorbed by 4 files, all in the ElectroCo integration and its configuration |

Start the whole stack with two commands (Section 13).

## 2. Team and roles

Roles rotated from Phase 1, as section 7 of the brief requires.

| Member | Phase 2 role | Led |
|---|---|---|
| Abdelrahman | Architecture lead | Migrations, Accounts and Wallet, Biller Catalog, Fees (Strategy), Fraud (Chain), ADRs, quality analysis, hard cases #3 and #4 |
| Karim | Quality and DevOps lead | GitHub Actions pipeline (first version), Dockerfile and docker compose, `/health` endpoint, compiler linting, payment states and idempotency keys |
| Khaled | Requirements and product lead | Notifications (`NotificationService`, `NotificationConsumer`, `HttpSmsGateway`, 3 retries then UNDELIVERED), mock SMS server with admin switches, hard case #5 (`SmsOutageTest`), notification filtering by TDD, `PaymentStateFactory` and payment service tests, UML diagrams (use case, ER, sequence, state), database init script |

## 3. Architecture overview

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
                           │ PaymentFinishedEvent (background thread)
                     RabbitMQ  paylink.events  (payment.*)
                ┌──────────┴───────────┐
       notifications.queue      reconciliation.queue
       SMS + push, 3 retries    EventJournal → daily totals; nightly settlement comparison
```

### Modules

| Module | Package(s) | Main requirements | Pattern |
|---|---|---|---|
| Accounts and Wallet | `accounts`, `wallet`, `funds`, `audit` | FR-1 – FR-5, FR-21, FR-25 | append-only ledger, per-wallet lock |
| Biller Catalog | `catalog` | FR-6, FR-7 | |
| Payment Processing | `billpay`, `payment`, `refunds` | FR-8 – FR-13, FR-20, FR-27 | State, Command |
| Biller Integration | `billers`, `mock-billers/` | FR-14, FR-15 | Adapter, Factory |
| Fees and Commissions | `fees` | FR-16, FR-17, FR-24 | Strategy |
| Fraud Checks | `fraud` | FR-18, FR-19, FR-21 | Chain of Responsibility |
| Notifications | `messaging` | FR-22, FR-23 | Observer |
| Reconciliation | `reconciliation` | FR-26, FR-28 | Observer (consumer) |

**Payment life cycle** (brief 2.5): Initiated → Funds Held → Sent to Biller → Completed, with
Rejected, Failed, Unknown and Refunded. The State pattern makes every other transition impossible.
A Failed payment releases its hold and becomes Refunded. An Unknown payment keeps its hold, is
re-queried after 1, 5 and 15 minutes (Command pattern), and is never refunded automatically.

**Money:** every amount is `BigDecimal` with 2 decimals (`DECIMAL(12,2)` in the database). A
balance is the sum of the wallet's ledger entries; entries are only added, never changed. A hold
moves money from available to held, so two concurrent payments can never spend the same pounds
(hard case #4).

## 4. Architecture decisions (ADRs)

| ADR | Decision | Main reason | Price we accept |
|---|---|---|---|
| 0001 Architecture style | Modular monolith with hexagonal ports, not microservices | Hold, ledger entry and state change run in one process and one lock; microservices would need sagas, too much for 3 people | One failing module can stop the API; any module can later move out behind its port |
| 0002 Module communication | Synchronous calls on the money path, RabbitMQ events after it | An SMS outage cannot affect money; a new consumer needs no change in Payment Processing | An event can be lost if the API stops before sending it (fix: transactional outbox); consumers must be idempotent |
| 0003 Data ownership | One database, every table owned by one module | One local transaction for hold, ledger and state; simple SQL reports | Nothing technical stops a module reading another's table; code review enforces it |

Full text: `docs/adr/0001–0003`.

## 5. Pattern catalogue

Seven patterns; see `docs/patterns/README.md` for the folder map, the five notes (problem, code
before, AI prompt and answer, critique, final code) and the Observer design note.

| Pattern | Where | Why |
|---|---|---|
| Strategy | `fees/strategy` | four fee rules + promotion without a growing switch |
| Chain of Responsibility | `fraud/chain` | ordered fraud rules, first failure wins |
| State | `payment/state` | only the allowed transitions are possible |
| Adapter | `billers` | one class per biller protocol |
| Factory | `billers/BillerAdapterFactory` | adapter chosen by biller code |
| Command | `billpay/RetryCommand`, `RetryScheduler` | timed re-queries of Unknown payments |
| Observer | `messaging`, `reconciliation`, `billpay/AsyncPaymentEventSink` | consumers react to payment events without slowing the payment |

**AI refactoring critique (Strategy and Chain).** For both, the AI's first version was reviewed
before it was kept. Examples of what the critique caught: a possible `this` escape in
`FeeCalculator` (fixed by making the class `final`); fee categories still mapped by hand, so a
fifth category edits two places; the fraud rule order treated as a detail although it is a
business decision (velocity must count only payments that passed the other rules); and the
velocity rule keeping timestamps per account in memory forever. The full critique and final code
are in `docs/patterns/strategy-fees.md` and `docs/patterns/chain-of-responsibility-fraud.md`.

## 6. Quality attributes

Summary of `docs/quality-analysis.md`, with the measured results added.

| Attribute | Target | How the design meets it | Evidence |
|---|---|---|---|
| Performance | 100 payments/s for 1 minute | In-process calls; lock per wallet, not global; notifications off the request thread | Load test: 100 payments/s sustained in all follow-up runs, median 2–5 ms (Section 10) |
| Availability | A biller outage does not stop other billers | Each biller behind its own adapter with a 10 s timeout; an SMS or broker outage never undoes or delays a payment | Hard cases #2 and #5; load test with the broker down (median 2–4 ms) |
| Modifiability | A new biller touches only Biller Integration and configuration | Adapter + Factory; fees and fraud rules as Strategy and Chain | Hard case #8 (`GasCo` added with no change elsewhere); ElectroCo v2 (Section 7) |

**Known weak spots:** one API, one database and one broker are single points of failure; wallets,
payments and retries are still held in memory inside the API (the tables exist and are migrated,
but the services do not read them yet); `FeeProperties` needs a code change for a fifth service
category.

## 7. Change request: ElectroCo API v2

ElectroCo moved to v2: new field names, amounts in integer piasters instead of pounds, and an
HMAC-SHA256 signature on every request. The change is one commit with 4 files (86 insertions,
28 deletions):

| File | Change |
|---|---|
| `billers/ElectroCoAdapter.java` | v2 paths and field names, pounds ↔ piasters, signing |
| `billers/BillerAdaptersTest.java` | v2 inquiry, body and signature, refusal codes, exact conversion |
| `application.properties` | `paylink.billers.electroco-secret` |
| `docker-compose.yml` | passes `ELECTROCO_V2_SECRET` to the API |

No file in `billpay/`, `payment/`, `wallet/`, `fees/`, `fraud/`, `catalog/`, `accounts/`,
`messaging/`, `reconciliation/` or `migrations/` changed, and all tests stayed green. It stayed in
one class because the rest of PayLink sees billers only through `BillerAdapter`, keeps every
amount in pounds, and receives every biller answer as the same `BillerResult`. Evidence and the
`git` commands to check it: `docs/change-request-electroco-v2.md`.

## 8. Tests and coverage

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

### Hard cases (brief 2.7), one automated test each

| # | Scenario | Test | What it asserts |
|---|---|---|---|
| 1 | Same payment sent twice | `hardcases/HardCase1DuplicateRequestTest` | one payment and one ledger debit, same answer, also with 8 concurrent copies |
| 2 | Biller takes 12 s | `hardcases/HardCase2SlowBillerUnknownTest` | payment Unknown, money stays held, re-queries at 1, 5, 15 min |
| 3 | AquaCo refuses | `hardcases/HardCase3BillerRefusalRefundTest` | Sent to Biller → Failed → Refunded, hold released, SMS says why |
| 4 | Two payments, money for one | `hardcases/HardCase4ConcurrentPaymentsTest` | one succeeds, one Rejected, balance never negative |
| 5 | SMS provider down | `messaging/SmsOutageTest` | payment stays Completed; 3 retries, then UNDELIVERED |
| 6 | Duplicate callback | `hardcases/HardCase6DuplicateCallbackTest` | completes once, no duplicate fee or ledger entry |
| 7 | Settlement lists a Failed payment | `hardcases/HardCase7SettlementMismatchTest` | the difference appears in the reconciliation report |
| 8 | New biller | `hardcases/HardCase8NewBillerTest` | GasCo added and paid with no change to Payment, Wallet, Fees or Fraud |

## 9. Pipeline and deployment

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

The rollback replaces only the API container (`--no-deps`), so the database and the broker keep
their data.

### Deployment comparison (summary of `docs/deployment-comparison.md`)

| | A. Local docker compose (what we run) | B. Cloud VM with the same compose file | C. Managed containers + managed DB and broker |
|---|---|---|---|
| Cost per month (estimate) | ~0 | ~60–80 USD | ~250–450 USD |
| Scaling | none | vertical, by hand | automatic, horizontal |
| Main risk | not reachable by real users | single VM, we patch it ourselves | cost surprises, vendor lock-in |

**Recommendation:** A for this course, B for a first pilot (same scripts, small fixed cost), C for
production, once wallets and payments are read from the database so the API can scale out.

## 10. Performance

Load test `loadtest/LoadTest.java`: 100 real bill payments per second for 60 s (open loop, one
request every 10 ms) against the mock billers. Every run is listed in `docs/load-test.md`.

| Runs | Result |
|---|---|
| 1–5 (first day) | 100/s sustained in most runs; two runs had 6–8 s stalls; one tool bug fixed |
| 6–8 (with thread dumps) | 6000/6000 completed each time, 99.8–100/s, median 2–5 ms, max 26–706 ms |
| 9 (converter restored, broker down) | median **564 ms**: each payment waited for a RabbitMQ connection |
| 10–11 (events on a background thread) | 6000/6000, 100/s, median 2–4 ms with the broker down |

The follow-up runs found that no payment event had ever reached RabbitMQ: the JSON message
converter had been removed, every publish failed, and only a log line showed it. Both this and the
latency in run 9 were fixed test-first (Section 8). The cause of the two early stalls is not
proven; they did not come back in six runs. All runs used one laptop without Docker.

## 11. Lessons about AI

Numbers from `docs/prompt-log.md`, Phase 2:

| Member | Entries | AI output fixed | AI suggestion rejected |
|---|---|---|---|
| Abdelrahman | 4 | 3 (refund on a non-Failed payment; one escape for JSON and XML; lint checked on an incremental build) | 1 (refund an Unknown payment when the biller says "not found") |
| Karim | 3 | 3 (Jackson 2 converter in a Jackson 3 project; wrong RabbitMQ starter; package line not matching the folder) | 0 |
| Khaled | 3 | 3 (wildcard in `JAVA_HOME`; unquoted `-Dtest` in PowerShell; over-formatted write-up) | 0 |
| **Team** | **10** | **9** | **1** |

**Where AI helped:** code with clear rules and a lot of repetition (adapters, ledger, a test for
every hard case), explaining build errors when given the full log, and keeping documents in line
with the code.

**Where it failed:**

- It used older framework knowledge: Jackson 2 classes in a Spring Boot 4 (Jackson 3) project, and
  a RabbitMQ starter that no longer contains `RabbitTemplate`.
- It weighed no business rule on its own: it offered to refund an Unknown payment, which the
  brief forbids.
- It checked lint on an incremental build, where old warnings do not show.

**The most expensive lesson:** removing the broken converter made the build green, and the
log entry concluded that Spring would convert the events by itself. It did not. Every event
failed to publish, and nothing showed it until the load test. A green build only proves what
the tests check, so we added a test for the event's trip through the broker.

**What worked:**

- Giving the AI the brief's exact rules as constraints.
- Pasting the real error log instead of describing it.
- Checking every claim with a test or a run.

## 12. Known limits and next steps

1. **State in memory.** Wallets, payments and pending retries live in the API process; a restart
   loses them. Next: read and write them through the V1–V3 tables already migrated.
2. **No transactional outbox.** An event queued in memory is lost if the API stops before sending
   it, and events are dropped when 10,000 are waiting. Next: an outbox table written in the same
   transaction as the payment.
3. **Single instance.** Velocity blocks and locks are per process; two API containers would count
   separately. Next: use the `account_blocks` table and database row locks.
4. **Load test on one laptop.** Next: rerun against the full compose stack with RabbitMQ on a
   second machine.

## 13. How to run

Needs only Docker:

```bash
git clone https://github.com/KhaledW06/SWDA_Assignment_1_Paylink.git && cd SWDA_Assignment_1_Paylink
docker compose up --build
```

When `paylink-api` logs `Started PaylinkApiApplication`, open:

- Swagger UI: http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/health
- RabbitMQ console: http://localhost:15672

Compose starts SQL Server (with a one-shot init job), RabbitMQ, the mock SMS provider, the three
mock billers and the API. Flyway applies the migrations at startup. The README walks through a
paid bill, a failed and refunded one, and how to trigger every hard case with the mock billers'
switches.

**Without Docker** (development): start `mock-billers/MockBillers.java`, then run the API from
VS Code (F5, configuration "PayLink API") or with
`./mvnw spring-boot:run -Dspring-boot.run.useTestClasspath=true`. The API then uses H2 in memory
and runs without RabbitMQ.

**Tests:** `cd src/paylink-api && ./mvnw verify`.
