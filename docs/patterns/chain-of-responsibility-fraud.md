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

1. **The order of the rules matters.** The speed rule (5 payments in 60 seconds) is the last one. So a payment rejected by an earlier rule is not counted. The AI did not tell me this.
2. **Memory keeps growing.** The speed rule saves the payment times of every account and never deletes old ones by itself.
3. **The order is fixed in the code.** To turn a rule off, we must change the code.
4. **Works on one server only.** Blocks are saved in memory. With two servers, each one counts alone.
5. **What I checked:** no rule can skip the next one, and every rejection gives the customer a clear reason.

## Final code

- `fraud/chain/FraudRule.java`, `BlockedAccountRule.java`, `PaymentAmountRule.java`, `DailyLimitRule.java`, `VelocityRule.java`, `VelocityBlockRegistry.java`
- `fraud/FraudCheckService.java`. `accounts/AccountService` implements `fraud.AccountBlockLookup` for support blocks (FR-21).
