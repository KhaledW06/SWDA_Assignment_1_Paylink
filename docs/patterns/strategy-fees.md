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

1. **A compiler warning.** The AI's code gave a warning. I fixed it by making `FeeCalculator` `final`.
2. **Too many classes for the promotion.** The AI made a special class for the promotion. One `if` would also work. I kept the class because it keeps the code clean.
3. **A new category still needs edits.** To add a new type of bill, we must change two files, not only add one class.
4. **Changing fees is not 100% safe.** When the admin changes the fees, for a very short time a payment can use a mix of old and new values. This is rare.
5. **What I checked:** no `double` is used for money, and rounding is done in one place only.

## Final code

- `fees/strategy/FeeStrategy.java`, `FixedFeeStrategy.java`, `PercentageFeeStrategy.java`, `TieredFeeStrategy.java`, `PromotionFeeStrategy.java`
- `fees/FeeCalculator.java` (strategy map, runtime `apply`), `fees/FeeController.java` (`POST /api/fees/quote`, `GET|PUT /api/admin/fees`)
