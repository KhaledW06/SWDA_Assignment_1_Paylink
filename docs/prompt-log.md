header prompt for diagrams (0)
PROJECT CONTEXT (shared by all prompts)

PayLink is a bill-payment and wallet backend in Egypt (like Fawry or Vodafone Cash).
Customers pay utility bills from an EGP wallet; agents (shops with a PayLink terminal)
can pay on behalf of customers. The system holds customers' money, so correctness
with money matters most.

Modules (use these exact names): Accounts and Wallet, Biller Catalog, Payment
Processing, Biller Integration, Fees and Commissions, Notifications, Fraud Checks,
Reconciliation.

Actors: Customer, Agent, Support Employee, Admin, External Billers, Scheduler.
Billers: ElectroCo (electricity, REST JSON, fast), AquaCo (water, SOAP-style XML,
2-4 s, rejects amounts above the bill), TopUpNet (mobile top-up, REST JSON,
asynchronous: replies "accepted", then calls a callback later), NetCo (internet,
daily batch CSV, optional).

Payment states (exactly 8): Initiated, FundsHeld, Rejected, SentToBiller, Completed,
Failed, Unknown, Refunded.

Key terms: Wallet has an availableBalance and a heldBalance. Every money movement
is an immutable LedgerEntry; a balance is the SUM of ledger entries and is never
overwritten. A Hold reserves money not yet confirmed. Idempotency key = same request
sent twice has the effect of once. Settlement file = biller's daily list of payments.
Reconciliation = comparing PayLink records with the settlement file.

Money rules: all money uses exact decimal types, NEVER float or double. Currency is
EGP. Business values (limits, fees, timeouts) live in configuration, not in code.

Tooling: output PlantUML source only (@startuml ... @enduml) that compiles without
errors. No images, no draw.io.

---------------------------------------------------------------------------------------------------------------

prompt(1) use case diagram prompt:

ROLE: You are a software architect drawing the use-case view of PayLink.

TASK: Produce one PlantUML use-case diagram of the PayLink backend.

INPUT:
Actors: Customer, Agent, Support Employee, Admin, External Billers (secondary
actor), Scheduler (triggers nightly jobs).
Capabilities and their requirement IDs:
- Register and get basic verification level (FR-1); upgrade to verified (FR-2)
- View wallet balance (available and held) and transaction history (FR-3)
- Top up wallet by simulated card or agent cash (FR-4)
- View billers and required input fields (FR-7); run bill inquiry (FR-8)
- Pay a bill from wallet (FR-9); agent pays on behalf of customer and earns
  commission (FR-17)
- Receive SMS/push notification on completion or failure (FR-22, FR-23)
- Request a refund of a completed payment (FR-27, Could)
- Support: search payment by reference and see full history (FR-20); block/unblock
  account (FR-21); approve refund (FR-27)
- Admin: add/edit/disable billers and services (FR-6); edit fee and limit values
  without redeploying (FR-24); view daily totals (FR-28)
- Scheduler: nightly reconciliation report from settlement file (FR-26)
- Every money movement and admin action is audit-logged (FR-25)

CONSTRAINTS:
- Use "left to right direction" and one system boundary named "PayLink Backend".
- Put the FR id in each use-case label, e.g. "Pay a bill (FR-9)".
- Use <<include>> only for steps that always happen (e.g. Pay a bill includes Run
  fraud checks, Hold funds, Notify customer) and <<extend>> only for optional
  behaviour. Do not invent use cases that are not listed above.
- Billers appear on the right as secondary actors connected only to the use cases
  that really call or are called by them (pay, inquiry, callback, settlement).
- Mark Must / Should / Could using a stereotype or a short note.
- No more than about 25 use cases; keep the layout readable.

EXPECTED OUTPUT:
1. A single PlantUML code block.
2. A table: Use case | FR id | Actor(s) | Priority.
3. A list of assumptions you made.

------------------------------------------------------------------------------------------------------------

prompt (2) sequence diagram : 

ROLE: You are an architect documenting the "pay a bill" runtime flow.

TASK: Write a PlantUML sequence diagram for Sara paying her electricity bill from
her wallet, covering all 9 steps below.

INPUT (the flow):
1. Login and limits: identify the customer and check verification level (basic max
   5,000 EGP/day).
2. Bill inquiry: customer enters meter number; PayLink asks ElectroCo; shows 350.00 EGP.
3. Fee and total: after the inquiry, PayLink calculates the fee and RETURNS
   amount 350.00, fee 2.50 and total 352.50 to the customer BEFORE any pay request.
   The pay request is a separate later message carrying the idempotency key, and the
   server recalculates the fee when paying.
4. Fraud checks: daily limit, number of payments in last minute, blocked account.
5. Hold the money: 352.50 EGP moves from available to held balance (not spent).
6. Call the biller with a unique reference (and the idempotency key).
7. Confirmation: biller says paid; hold becomes final charge; fee income credited;
   agent commission recorded if an agent paid.
8. Receipt: SMS and push notification.
9. Night reconciliation: biller sends settlement file; PayLink compares and reports
   differences (a short closing group started by the Scheduler).
Failure branches that MUST appear as alt/opt fragments: duplicate idempotency key
(return first result); fraud check fails or insufficient funds (state Rejected, no
hold); biller refuses (Failed); no answer within 10 s (Unknown, money stays held,
customer told "being processed"; retry 1/5/15 min is shown only as a note).

CONSTRAINTS:
- Participants use the module/class names from the header and class diagram:
  Customer, Payment API, Payment Processing, Fraud Checks (rule chain), Fees and
  Commissions (FeeStrategy), Accounts and Wallet (Wallet/Ledger), BillerAdapter
  (ElectroCoAdapter), ElectroCo, Notifications, AuditLog.
- Show payment state names exactly (Initiated, FundsHeld, SentToBiller, Completed,
  Failed, Unknown, Rejected) at the moments they change. No other transitions.
- Show each ledger entry created (HOLD, CHARGE, FEE_INCOME, COMMISSION) and an
  audit record for each money movement.
- Notification failure must not roll back a completed payment (use async message
  or a note).
- Use autonumber, activate/deactivate, and a note for the wallet lock that stops two
  simultaneous payments overdrawing the balance.
- Do not add queues, caches or services not listed.

EXPECTED OUTPUT: 1) one PlantUML block; 2) a table mapping each of the 9 steps to
the message numbers in the diagram; 3) assumptions.

------------------------------------------------------------------------------------------------------------------------------------------------------------
3A : classes reviewable table

ROLE: You are designing the domain model for PayLink.

TASK: Propose the MINIMUM set of domain classes needed, grouped by module.

INPUT: Requirements FR-1 to FR-28 (summarised in the header), the 8 payment states,
the fee rules (fixed 2.50 EGP for electricity/water; 1.5% min 1 EGP for mobile; tiered
2 EGP up to 200 EGP, 4 EGP above for internet; promotion = fee 0 for one chosen biller
between configurable dates), agent commission 40% of fee, fraud rules (daily limit
5,000 EGP basic / 30,000 verified, more than 5 payments in 60 s blocks the account
for 10 minutes, blocked account), notification retry 3 times then "undelivered",
reconciliation difference report, audit log.
Completed, Rejected and Refunded are final states. Failed is NOT final: its only
transition is Failed -> Refunded. Each concrete state class may only allow the
transitions in this list:Initiated,FundsHeld,Rejected,SentToBiller,Completed,Failed,Unknown,Refunded.
(customer-requested refund of a completed payment) must NOT be a payment
state transition. Model it as a separate RefundRequest class plus a REFUND ledger
entry; the Payment stays Completed.

CONSTRAINTS:
- Do not create a class unless you can state its responsibility in one sentence.
- No UI, controller, database or framework classes.
- Required pattern hooks: State (payment), Strategy (fees), Adapter (billers),
  Chain of Responsibility (fraud checks). Optional only if tied to a requirement:
  Factory (create biller adapter), Observer (notifications), Command (retries).
- Wallet must have SEPARATE availableBalance and heldBalance as DERIVED values
  computed from immutable LedgerEntry objects. Never a settable balance field.
- All amounts use a Money type wrapping an exact decimal.

EXPECTED OUTPUT: Table: Module | Class | Responsibility | Key attributes | Key
operations | Requirement ids. Then up to 12 key relationships with multiplicities.
Then assumptions, and any class you were unsure about.

3B : puml class diagram : 

Using the table you just produced (apply my corrections: [list them]), write the
PlantUML class diagram.

CONSTRAINTS:
- One package per module using the exact module names.
- Show visibility, types and multiplicities. Money attributes use type Money (exact
  decimal), never float/double.
- Wallet: show /availableBalance and /heldBalance as derived (UML "/" notation).
  LedgerEntry: <<immutable>>, no setters, with type (e.g. TOPUP, HOLD, RELEASE,
  CHARGE, FEE_INCOME, COMMISSION, REFUND), amount, createdAt, reason, paymentId.
- Payment holds a reference to a PaymentState interface with one concrete class per
  state (8). Do not show methods that allow transitions not in the state diagram.
- FeeStrategy interface with Fixed, Percentage, Tiered and Promotion implementations.
- BillerAdapter interface (inquire, pay, queryStatus) with ElectroCoAdapter,
  AquaCoAdapter, TopUpNetAdapter, NetCoAdapter (mark NetCo optional).
- FraudRule abstract class with next-rule link and check(); concrete rules for daily
  limit, velocity, blocked account (and single-payment limit, say where you put it).
- Include IdempotencyRecord, PaymentStateHistory, Notification (channel, attempts,
  status), SettlementFile, ReconciliationReport, AuditLog, SystemConfig.
- Mark patterns with stereotypes, e.g. <<Strategy>>, <<Adapter>>.
EXPECTED OUTPUT: One PlantUML block, then a checklist stating where each of the 28
FRs is represented.

------------------------------------------------------------------------------------------------------------------------------------------------------------
prompt (4) sequence refund payment : 

ROLE: You are an architect documenting how PayLink returns held money.

TASK: Write ONE PlantUML sequence diagram with two clearly labelled scenarios.

INPUT:
Scenario A, immediate refusal: Payment is SentToBiller; biller refuses (e.g. AquaCo
error code). Payment -> Failed. The hold is released to the wallet through a ledger
entry (RELEASE) and the state becomes Refunded. Customer gets an SMS with a clear
reason.
Scenario B, delayed failure after Unknown: no answer within 10 s -> Unknown, money
stays held. Payment is re-queried after 1, 5 and 15 minutes (Retry). Then it waits for
reconciliation. It becomes Failed ONLY when (a) the biller later refuses (callback or
retry), or (b) reconciliation finds no payment at the biller. Only then is the hold
released and the payment Refunded. Show the opposite branch too: the biller later
confirms (callback, retry or settlement file) -> Completed, no refund.

CONSTRAINTS:
- Unknown must NEVER go directly to Refunded and is never refunded automatically.
  The path is always Unknown -> Failed -> Refunded. State this in a note.
- Use the exact state names and only the transitions of the state diagram.
- Show the ledger entry that returns money from heldBalance to availableBalance, the
  audit log record, and the notification (with retry 3 times then "undelivered" shown
  as an opt/note).
- Participants: Payment Processing, BillerAdapter, Biller, Retry scheduler, Accounts
  and Wallet (Ledger), Reconciliation, Notifications, AuditLog.
- Use alt fragments labelled "Scenario A" and "Scenario B"; use autonumber.
- Do not model customer-requested refunds of Completed payments (FR-27); the
  payment state machine treats Completed as final.

EXPECTED OUTPUT: one PlantUML block, a table of which messages cause which state
change, and assumptions.

------------------------------------------------------------------------------------------------------------------------------------------------------------

prompt 5 (payment state diagrams) : 
ROLE: You are an architect modelling a payment life cycle that will be implemented
with the State pattern.

TASK: Write a PlantUML state diagram of a Payment.

INPUT: Exactly these 9 transitions:
1. Initiated -> FundsHeld: fraud checks pass and wallet has enough funds
2. Initiated -> Rejected: fraud check fails or funds insufficient
3. FundsHeld -> SentToBiller: request sent to biller
4. SentToBiller -> Completed: biller confirms
5. SentToBiller -> Failed: biller refuses
6. SentToBiller -> Unknown: no answer within timeout (10 s)
7. Unknown -> Completed: biller later confirms (callback, retry or settlement file)
8. Unknown -> Failed: biller later refuses, or reconciliation finds no payment
9. Failed -> Refunded: hold released to the wallet
Final states: Completed, Rejected, Refunded.

CONSTRAINTS:
- Exactly 8 states and exactly 9 transitions, spelled exactly as above. The only
  extra arrow allowed is the initial [*] --> Initiated.
- Completed, Rejected and Refunded each have an arrow to [*]. Failed is NOT final.
- No Unknown -> Refunded transition. Add a note explaining why: money is only
  returned once the system is sure the biller did not receive it.
- The retries (re-query after 1, 5 and 15 minutes) are NOT transitions: put them in a
  note on Unknown, not as a self-loop.
- Label every transition with its trigger and guard. Add a short note on each state
  about where the money is (e.g. FundsHeld: in heldBalance).
- Nothing else: no extra states such as Cancelled or Pending.

EXPECTED OUTPUT: one PlantUML block, then a table From | Event | To marking each
row as matching or not matching the list above, then assumptions.

------------------------------------------------------------------------------------------------------------------------------------------------------------

prompt 6 (ER diagram):

ROLE: You are a database designer for a financial backend.

TASK: Write a PlantUML entity-relationship diagram (IE/crow's-foot notation) for a
relational database with AT LEAST 10 tables.

INPUT: Start from these tables and justify any you add or remove: users, wallets,
ledger_entries, billers, biller_services, payments, payment_state_history,
idempotency_keys, notifications, audit_logs, reconciliation_reports, system_configs.
Likely additions (keep only if tied to a requirement): biller_service_fields
(required input fields), reconciliation_items (individual differences),
promotions (biller, start and end dates).

CONSTRAINTS:
- Every table: primary key, foreign keys, column names and types, NOT NULL and UNIQUE
  marks, plus created_at where relevant.
- All money columns are DECIMAL/NUMERIC with fixed precision (e.g. NUMERIC(19,2)).
  No FLOAT, DOUBLE or REAL anywhere.
- No overwritable balance as source of truth: wallet balances come from
  ledger_entries. ledger_entries are append-only (no updated_at). Fee income and
  commissions are ledger entries on the PayLink or agent wallet.
- UNIQUE constraint for the idempotency key; UNIQUE payment reference; a way to
  detect duplicate callbacks.
- payment_state_history stores from_state, to_state, reason, timestamp, using the 8
  exact state names.
- Fee/limit values and promotions are data/config rows, not hard-coded.
- audit_logs has who, when, what, why for every money movement and admin action.
- Use cardinalities on every relationship. No unnecessary join tables.

EXPECTED OUTPUT: one PlantUML block, a table Table | Purpose | Requirement ids, and
assumptions.






### Prompt 1 (Functional Requirements):

**ROLE:** You are a business analyst experienced in digital payment systems.

**TASK:** Convert the PayLink functional requirements into clear user stories with acceptance criteria.

**INPUT:** Use the PayLink Student Brief as the main source of requirements.

**CONSTRAINTS:**
- Do not invent requirements or business rules.
- Cover all functional requirements from FR-1 to FR-28.
- Keep the original meaning of each requirement.
- Identify unclear requirements instead of making assumptions.

**EXPECTED OUTPUT:**
For each requirement, provide:
- Requirement ID
- User Story
- Priority
- Acceptance Criteria using Given/When/Then format.

---

### Prompt 2 (Payment Timeout and Retry Handling):

**ROLE:** You are a backend engineer experienced in payment processing systems.

**TASK:** Explain how PayLink handles payment timeouts and retry attempts.

**INPUT:** The Student Brief specifies a 10-second biller timeout. If no response is received, the payment status becomes `Unknown`, with retries after 1, 5, and 15 minutes.

**CONSTRAINTS:**
- Do not treat retries as new payment requests.
- Do not assume that an `Unknown` payment has failed.
- Explain what happens to the customer's held funds.
- Follow the retry rules in the Student Brief.

**EXPECTED OUTPUT:**
A simple step-by-step explanation covering:
- What happens after the 10-second timeout.
- What happens to the held funds.
- When retry attempts happen.
- What happens after the third retry.

---

### Prompt 3 (Daily and Single Payment Limits):

**ROLE:** You are a business analyst experienced in digital wallet systems.

**TASK:** Explain the difference between daily transaction limits and single-payment limits in PayLink.

**INPUT:** The Student Brief defines:
- Basic user daily limit: 5,000 EGP.
- Verified user daily limit: 30,000 EGP.
- Minimum single payment: 5 EGP.
- Maximum single payment: 10,000 EGP.

**CONSTRAINTS:**
- Do not confuse daily limits with single-payment limits.
- Use only the values provided in the Student Brief.
- Do not introduce additional limits.

**EXPECTED OUTPUT:**
- Explain each limit clearly.
- Show the difference between the two types of limits.
- Provide a simple numerical example for a Basic user and a Verified user.



---

## Phase 2 — Abdelrahman (Architecture Lead)

Prompts below are restated in structured form (role, context, constraints, output format, example where useful); the requests were first written informally in Arabic in the chat.

| Date | Author | Stage | Tool and model | Prompt | Summary of answer | Verdict (accepted, fixed, rejected) and why |
|---|---|---|---|---|---|---|
| 2026-12-18 | Abdelrahman | Implementation (hard case #3) | Claude Code desktop app, Claude Opus 5.5 | **Role:** backend engineer on a payment system. **Context:** PayLink, Java 21 / Spring Boot; brief 2.5: a Failed payment's hold is released and the payment becomes Refunded; refunds are allowed only from Failed (FR-27 covers Completed separately). **Constraints:** money as `BigDecimal`; no state change outside the State pattern; reject illegal requests before any money moves. **Output:** the refund method in `BillPaymentService` plus a JUnit test for AquaCo refusing a payment. | Working refund, but for a non-Failed payment it called `payment.refund()` only to make the state machine throw, as a side-effect check. | **Fixed** (caught in review): replaced by an explicit state check that throws `IllegalPaymentStateException` before any ledger entry. |
| 2026-12-18 | Abdelrahman | Biller Integration (Adapter) | Claude Code desktop app, Claude Opus 5.5 | **Role:** integration engineer. **Context:** three billers with different protocols: ElectroCo REST/JSON, AquaCo SOAP-style XML (2–4 s), TopUpNet asynchronous with a callback; 10 s timeout. **Constraints:** one adapter per biller behind one `BillerAdapter` interface; a timeout becomes a result (Unknown), never an exception; Payment Processing must not change when a biller is added. **Output:** the interface, three adapters, a factory and a shared HTTP helper. | Adapters and factory as asked; the shared helper had one `escape()` used for both JSON and XML, so `<` became `&lt;` inside JSON bodies. | **Fixed**: split into `escapeJson` and `escapeXml`; a JSON body must not carry XML entities. |
| 2026-12-18 | Abdelrahman | Retries (Command) | Claude Code desktop app, Claude Opus 5.5 | **Role:** backend engineer. **Context:** a payment is Unknown after the 10 s timeout; brief 2.6: re-query after 1, 5 and 15 min, then leave it to reconciliation, never refund automatically. **Constraints:** each retry is a queued command object; testable without waiting 21 minutes. **Output:** `RetryCommand`, `RetryScheduler` and the handling of each re-query answer. **Example answer to handle:** the biller replies `NOT_FOUND`. | Retry commands as asked, and an option to treat `NOT_FOUND` as a refusal and refund the customer. | **Rejected**: brief 2.5 refunds an Unknown payment only when the system is sure; "not found" can be a delay at the biller, so only reconciliation may fail it. |
| 2026-12-18 | Abdelrahman | CI lint step | Claude Code desktop app, Claude Opus 5.5 | **Role:** DevOps engineer. **Context:** GitHub Actions workflow `.github/workflows/ci.yml`, Maven build. **Constraints:** every compiler warning must fail the build (brief: build, lint, test on every push); do not weaken existing checks. **Output:** the workflow change and proof that it passes on the current code. | Added `-Xlint:all -Werror`; "proved" it on an incremental local build that compiled nothing and so showed no warnings. CI then failed on an existing warning. | **Fixed**: added the missing `serialVersionUID`; lint is now checked on a clean build before pushing. |
| 5 | 2026-12-18 | Khaled | Local build environment (`JAVA_HOME`) | Locate a JDK with `javac.exe` and configure `JAVA_HOME` in PowerShell | Initially searched default vendor paths while `$env:JAVA_HOME` still held an unexpanded wildcard (`jdk-21*`) | **Fixed**: ran a broader scan for `javac.exe`, pointed `JAVA_HOME` to a real JDK 21 folder without wildcards, and confirmed compilation |
| 6 | 2026-12-18 | Khaled | Maven / PowerShell execution | Run targeted Surefire tests with `.\mvnw.cmd -Dtest=com.paylink.paylink_api.fees.CappedPercentageFeeStrategyTest test` | Left `-Dtest=...` unquoted in PowerShell, causing dots to be split into an invalid Maven lifecycle phase error | **Fixed**: quoted the selector (`'-Dtest=...'`) so Maven parsed the class name properly instead of treating package segments as goals |
| 7 | 2026-12-18 | Khaled | Documentation formatting | Write the final `CappedPercentageFeeStrategy` evidence summary | Initial write-up included extra Markdown table/structured formatting instead of plain prose, requiring a follow-up correction | **Fixed**: removed the table and filler to deliver clean, paste-ready plain text matching the requested format |

JSON converter crashed the Spring context (17 Dec)

Karim: Reword the RabbitMQ JSON converter failure into a reviewable prompt-log entry.

INPUT: I asked for RabbitMQ JSON publishing in a Spring Boot 4.2 project. The AI gave me a RabbitConfig with a Jackson2JsonMessageConverter bean, which crashed the app on startup with a NoClassDefFoundError for JsonMapper.

CRITIQUE (What AI did wrong): The AI relied on outdated framework knowledge and assumed the project was using the older Jackson 2. In reality, Spring Boot 4 uses Jackson 3 (tools.jackson), so the AI's bean broke the entire application context instead of working with what Boot already provides.

CONSTRAINTS: Don't keep patching a broken converter bean or blindly retry the AI's guess. Always double-check what framework version the project actually uses before trusting config code, and read the real CI stack trace to see what actually broke.

EXPECTED OUTPUT: After checking the failed CI log and spotting JsonMapper as the culprit, I deleted the custom converter bean and its imports completely. Spring Boot auto-configured its own JSON converter automatically, and all tests passed afterwards.

Wrong Maven starter for RabbitMQ (17 Dec)

Karim: Document the RabbitMQ starter mismatch for Spring Boot 4.2.

INPUT: The build failed with package org.springframework.amqp.rabbit.core does not exist. When I asked why, the AI first told me to add spring-boot-starter-amqp—which was already in my pom.xml—before eventually identifying the real cause after I pasted the full compile log.

CRITIQUE (What AI did wrong): The AI missed that in Spring Boot 4.2, spring-boot-starter-amqp is just a generic AMQP 1.0 client without RabbitTemplate or @RabbitListener. Worse, its first reply blindly repeated the exact starter that was already failing, costing several wasted CI runs.

CONSTRAINTS: Don't repeat dependencies that are already there, and never push straight to CI hoping it works. Always run the full build locally first because waiting on CI to fail is way too slow for quick feedback.

EXPECTED OUTPUT: After pasting the full compile log so the real cause stood out, I swapped spring-boot-starter-amqp out for spring-boot-starter-rabbitmq. I then ran ./mvnw verify locally to confirm everything built cleanly before pushing.

Package line did not match the folder (17 Dec)

Karim: Document the package/folder mismatch in the messaging module.

INPUT: I asked where to put the messaging classes, and my files lived inside a messaging subfolder. Using the base package declaration at the top of those files triggered confusing "duplicate class" and "file does not contain class" compile errors.

CRITIQUE (What AI did wrong): The AI gave generic advice telling me to use the base package without matching the actual folder structure I was using. That conflict between the package line and the subfolder path broke compilation and created duplicate-class headaches.

CONSTRAINTS: Always make sure the package line at the top of a file matches the exact folder path it lives in, and keep only one single copy of each class so the compiler doesn't get confused.

EXPECTED OUTPUT: I updated the declaration to package com.paylink.paylink_api.messaging; across every file inside that subfolder and cleaned out the duplicate copies. The project compiled cleanly right after.
