# Pattern note — State (payment life cycle)

**Folder:** `src/paylink-api/src/main/java/com/paylink/paylink_api/payment/state/`
**Tests:** `payment/state/*Test.java`, `payment/PaymentServiceTest.java`, `hardcases/HardCase3*`, `HardCase4*`

## Problem

Brief 2.5 allows only these transitions: Initiated → FundsHeld | Rejected; FundsHeld →
SentToBiller; SentToBiller → Completed | Failed | Unknown; Unknown → Completed | Failed;
Failed → Refunded. Completed, Rejected and Refunded are final, and an Unknown payment is never
refunded automatically. Checking this with `if (status == ...)` in every service method spreads the
rule across the code base and lets a new caller skip it.

## Code before

```java
public void refund(Payment p) {
    if (p.getStatus() != PaymentStatus.FAILED) throw new IllegalStateException("...");
    p.setStatus(PaymentStatus.REFUNDED);
}
// ... the same kind of check repeated in complete(), markFailed(), markUnknown(), ...
```

## AI refactoring prompt

> ✍️ **Owner of this module: paste the prompt you used for the State refactoring (see prompt-log.md).**

## AI answer (summary)

One class per state (`InitiatedState`, `FundsHeldState`, `SentToBillerState`, `UnknownState`,
`CompletedState`, `FailedState`, `RefundedState`, `RejectedState`). `AbstractPaymentState`
throws `IllegalPaymentStateException` for every transition; each state overrides only the ones
it allows. `PaymentStateMachine` holds the current state; `PaymentStateFactory` rebuilds it from a
stored status.

## Critique of the AI answer

### 1. Extra transition Unknown → Unknown
- **Issue:** `UnknownState.markUnknown()` returns a new `UnknownState`; the brief has no such
  transition.
- **Example:** a re-query that still gets no answer marks the payment Unknown again.
- **Fix:** harmless, but it should be documented in the state diagram or removed.

### 2. Thread safety depends on the caller
- **Issue:** `Payment` itself is not thread-safe.
- **Example:** two threads changing the same payment without a lock could both move its state.
- **Fix:** `BillPaymentService` and `PaymentFundsService` lock before changing a payment; every new
  caller must do the same.

### 3. Wrong transitions are blocked (kept)
- **Issue:** none; the AI got this right.
- **Example:** Completed → Refunded throws `IllegalPaymentStateException` instead of changing state.
- **Fix:** kept; refunding a completed payment is a separate flow (a refund request that support
  approves).

## Final code

```java
public abstract class AbstractPaymentState implements PaymentState {
    @Override public PaymentState refund()   { throw illegal(PaymentStatus.REFUNDED); }
    @Override public PaymentState complete() { throw illegal(PaymentStatus.COMPLETED); }
    // ... every transition is illegal unless a state overrides it
}

public class FailedState extends AbstractPaymentState {
    @Override public PaymentState refund() { return new RefundedState(); }
}
```
