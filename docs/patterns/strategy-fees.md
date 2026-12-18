# Pattern note — Strategy (Fees and Commissions)

**Folder:** `src/paylink-api/src/main/java/com/paylink/paylink_api/fees/strategy/`
**Tests:** `src/paylink-api/src/test/java/com/paylink/paylink_api/fees/FeeCalculatorTest.java`
**TDD history:** `0f15740` red (tests) → `e6c99d0` green (switch) → `85674c4` refactor (Strategy)

## Problem

PayLink prices payments in four different ways (brief 2.6): a fixed 2.50 EGP for electricity and
water, 1.5 % with a 1 EGP floor for mobile top-up, tiered 2 / 4 EGP around 200 EGP for internet,
and a 0 fee for one biller during a promotion window. New pricing rules are expected (a new biller
or a live-change task in the discussion). Every rule added to one method makes that method longer
and riskier to edit.

## Code before (commit `e6c99d0`)

```java
switch (category) {
    case ELECTRICITY: fee = properties.electricityFixedFee(); break;
    case WATER:       fee = properties.waterFixedFee(); break;
    case MOBILE_TOPUP:
        fee = amount.multiply(properties.mobilePercentage());
        if (fee.compareTo(properties.mobileMinimumFee()) < 0) fee = properties.mobileMinimumFee();
        break;
    case INTERNET:
        fee = amount.compareTo(properties.internetTierThreshold()) <= 0
              ? properties.internetFeeUpToThreshold() : properties.internetFeeAboveThreshold();
        break;
}
```

The promotion was an `if` in front of the switch. Each new rule meant editing this method.

## AI refactoring prompt

*Honesty note: the actual request in the Claude Code session was a short instruction (do the missing Phase 2 work of my track: core money domain, patterns and ADRs; see prompt log). The structured prompt below states the role, context and constraints the AI actually worked under. It was written afterwards, so it is not a copy of a typed prompt.*

> **Role:** senior Java developer. **Context:** Spring Boot 4 / Java 21 PayLink project; `FeeCalculator`
> currently uses a switch on `ServiceCategory`; 12 tests in `FeeCalculatorTest` define the behaviour.
> **Task:** refactor to the Strategy pattern. **Constraints:** keep the public API
> (`quote`, `agentCommission`) and all tests unchanged; BigDecimal only; values from `FeeProperties`,
> never literals; round once, HALF_UP to 2 decimals; promotion = 0 fee for one biller in
> [start, end). **Output:** the interface, one class per rule, and the new `FeeCalculator`.

## AI answer (summary)

A `FeeStrategy` interface taking a `FeeRequest` (biller, category, amount, instant), with
`FixedFeeStrategy`, `PercentageFeeStrategy`, `TieredFeeStrategy`, and a `PromotionFeeStrategy`
that wraps the regular strategy of every category. `FeeCalculator` builds an `EnumMap` of
strategies from `FeeProperties` and adds `apply(...)` so an admin can swap settings at runtime (FR-24).

## Critique of the AI answer

> ✍️ **Abdelrahman: review these points and rewrite them in your own words before submission.**

1. **Lint warning, fixed.** The first version called `apply(...)` from the constructor of a non-final class. `-Xlint:all` reported a possible `this` escape. Fixed by making `FeeCalculator` `final`.
2. **Promotion as a wrapper is a little heavy.** Wrapping all four strategies in `PromotionFeeStrategy` (a decorator inside a strategy) works. A single `if` in `FeeCalculator` would also work, but the wrapper keeps the calculator free of rule logic, so it was kept.
3. **Not fully open/closed.** `FeeProperties` has one field per category, and `apply(...)` maps categories by hand. A fifth category still edits two places. Building strategies from the `fee_rules` table (V3) would fix this.
4. **Two volatile fields swapped separately.** `apply` sets `strategies` then `properties`. A reader can, for a moment, see new strategies with the old commission rate. This is acceptable for an admin edit, but a single immutable holder object would be cleaner.
5. **Checked:** no `double` anywhere, and rounding happens once in `FeeCalculator.money(...)`, not in each strategy.

## Final code

- `fees/strategy/FeeStrategy.java`, `FixedFeeStrategy.java`, `PercentageFeeStrategy.java`, `TieredFeeStrategy.java`, `PromotionFeeStrategy.java`
- `fees/FeeCalculator.java` (strategy map, runtime `apply`), `fees/FeeController.java` (`POST /api/fees/quote`, `GET|PUT /api/admin/fees`)
