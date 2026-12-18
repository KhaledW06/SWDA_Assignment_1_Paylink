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

> ✍️ **Abdelrahman: review these points and rewrite them in your own words before submission.**

1. **Order is a business decision, not a detail.** Velocity is last, so attempts already rejected for amount or daily limit do not count towards the 5-in-60 s rule. That is our reading of the brief ("payments", not "attempts"). It is recorded here because the AI did not flag it.
2. **Memory growth.** `VelocityRule` keeps a deque per account forever. Old timestamps are trimmed only when that same account pays again. With millions of accounts this leaks. A scheduled cleanup or a cache with expiry would fix it.
3. **Chain built in code.** The order is hard-coded in the `FraudCheckService` constructor. Reading the rule list from config would let an admin disable a rule. We did not need that, so it was not added.
4. **Single instance only.** Velocity blocks are in memory. With two API containers, each would count separately. The `account_blocks` table (V3) is where they should live.
5. **Checked:** `check()` is `final`, so a subclass cannot skip the forwarding logic, and every rule returns a reason string the customer can read (FR-18).

## Final code

- `fraud/chain/FraudRule.java`, `BlockedAccountRule.java`, `PaymentAmountRule.java`, `DailyLimitRule.java`, `VelocityRule.java`, `VelocityBlockRegistry.java`
- `fraud/FraudCheckService.java`. `accounts/AccountService` implements `fraud.AccountBlockLookup` for support blocks (FR-21).
