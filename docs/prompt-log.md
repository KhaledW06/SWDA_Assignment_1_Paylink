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
[Paste the shared header above]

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
[Paste the shared header]

ROLE: You are an architect documenting the "pay a bill" runtime flow.

TASK: Write a PlantUML sequence diagram for Sara paying her electricity bill from
her wallet, covering all 9 steps below.

INPUT (the flow):
1. Login and limits: identify the customer and check verification level (basic max
   5,000 EGP/day).
2. Bill inquiry: customer enters meter number; PayLink asks ElectroCo; shows 350.00 EGP.
3. Fee and total: add 2.50 EGP service fee, total 352.50 EGP.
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










