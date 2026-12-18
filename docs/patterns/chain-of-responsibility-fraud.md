# Pattern note — Chain of Responsibility (Fraud Checks)

**Folder:** `src/paylink-api/src/main/java/com/paylink/paylink_api/fraud/chain/`
**Tests:** `src/paylink-api/src/test/java/com/paylink/paylink_api/fraud/FraudCheckServiceTest.java`
**TDD history:** `1c77f02` red (tests) → `239bf0d` green (if-sequence) → `71230ea` refactor (Chain)

## Problem

Before money is held, a payment must pass several independent checks (brief 2.2 step 4 and 2.6):
blocked account, single-payment bounds (5–10,000 EGP), daily limit (5,000 basic / 30,000
verified) and velocity (more than 5 payments in 60 s blocks the account for 10 minutes). The first
failing check must stop the payment with a clear reason. The rule list will grow, and the order matters.

## Code before (commit `239bf0d`)

`FraudCheckService.check` was one method with four `if` blocks in a row. Each block returned
early on failure. The velocity state (`recentPayments`, `blockedUntil`) lived in the same class,
mixed with the limit checks.

## AI refactoring prompt

*Honesty note: the actual request in the Claude Code session was a short instruction (do the missing Phase 2 work of my track: core money domain, patterns and ADRs; see prompt log). The structured prompt below states the role, context and constraints the AI actually worked under. It was written afterwards, so it is not a copy of a typed prompt.*

> **Role:** senior Java developer. **Context:** `FraudCheckService.check` runs four checks in one
> method; 10 tests in `FraudCheckServiceTest` define behaviour, including that a blocked account
> is reported as `BLOCKED_ACCOUNT` even when the amount is also invalid. **Task:** refactor to Chain
> of Responsibility. **Constraints:** same public API and rule names; first failure stops the
> chain; limits from `FraudProperties`; velocity blocks must be visible to the blocked-account
> rule; thread-safe. **Output:** abstract handler, one class per rule, the new service.

## AI answer (summary)

An abstract `FraudRule` with `linkWith(next)` and a final template method `check()` that calls
`evaluate()` and forwards only on approval. Four rules: `BlockedAccountRule` → `PaymentAmountRule`
→ `DailyLimitRule` → `VelocityRule`. A `VelocityBlockRegistry` is shared between the velocity rule
(writes blocks) and the blocked-account rule (reads them). `FraudCheckService` builds the chain once.

## Critique of the AI answer

1. **The AI did not tell me the order matters.** Velocity is the last rule, so a payment that is already rejected for amount or daily limit is not counted in "5 payments in 60 seconds". I understood the brief as counting payments, not attempts, so I kept it, but the AI never mentioned this choice.
2. **Memory keeps growing.** `VelocityRule` keeps a list of times for every account and only cleans it when the same account pays again. With millions of accounts this is a memory leak. It needs a cleanup job or a cache that expires.
3. **The order is written in code.** The chain is built in the `FraudCheckService` constructor. If the admin wants to turn a rule off, we must change code. We did not need that, so I left it.
4. **Works on one server only.** The velocity blocks are in memory. If we run two API containers, each one counts alone. They should be saved in the `account_blocks` table (V3).
5. **What I checked myself:** `check()` is `final`, so no rule can skip passing to the next one, and every rule gives the customer a clear reason (FR-18).

## Final code

- `fraud/chain/FraudRule.java`, `BlockedAccountRule.java`, `PaymentAmountRule.java`, `DailyLimitRule.java`, `VelocityRule.java`, `VelocityBlockRegistry.java`
- `fraud/FraudCheckService.java`. `accounts/AccountService` implements `fraud.AccountBlockLookup` for support blocks (FR-21).
