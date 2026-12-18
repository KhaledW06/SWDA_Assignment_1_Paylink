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

1. **It had a warning I had to fix.** The AI called `apply(...)` inside the constructor, and the class was not `final`. The compiler (`-Xlint:all`) warned that `this` can escape before the object is ready. I made `FeeCalculator` `final` and the warning went away.
2. **The promotion part is a bit too much.** The AI wrapped every strategy inside `PromotionFeeStrategy`. One `if` in the calculator would also work. I kept the wrapper because it keeps all the fee rules out of `FeeCalculator`, but it is more classes than we really need.
3. **It is not fully open/closed.** If we add a fifth category, we still have to edit `FeeProperties` and `apply(...)`. So "add a class and done" is not 100% true. Reading the rules from the `fee_rules` table would fix this.
4. **Small timing risk when the admin changes fees.** `apply` updates the strategies first and the properties second. For a very short moment a payment could use the new fee with the old commission rate. It is rare and only happens on an admin edit, but putting both in one object would be safer.
5. **What I checked myself:** there is no `double` anywhere, and rounding happens in one place only (`FeeCalculator.money`), not inside each strategy.

## Final code

- `fees/strategy/FeeStrategy.java`, `FixedFeeStrategy.java`, `PercentageFeeStrategy.java`, `TieredFeeStrategy.java`, `PromotionFeeStrategy.java`
- `fees/FeeCalculator.java` (strategy map, runtime `apply`), `fees/FeeController.java` (`POST /api/fees/quote`, `GET|PUT /api/admin/fees`)
