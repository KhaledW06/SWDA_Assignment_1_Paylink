# Pattern note — Command (retries of Unknown payments)

**Folder:** `src/paylink-api/src/main/java/com/paylink/paylink_api/billpay/` (`RetryCommand`, `RetryScheduler`, `BillPaymentService.RequeryCommand`)
**Tests:** `hardcases/HardCase2SlowBillerUnknownTest.java`

## Problem

A payment whose biller did not answer within 10 s becomes Unknown. Brief 2.6: re-query it up to
3 times, after 1, 5 and 15 minutes, then wait for reconciliation, and never refund automatically.
The retry has to remember *which* payment, *which* attempt and *when*, survive many payments at
once, and be testable without waiting 21 minutes.

## Code before (the design that was rejected)

```java
@Scheduled(fixedDelay = 60_000)
void retryUnknown() {
    for (Payment p : payments.findByStatus(UNKNOWN)) {
        // when was the last try? how many so far? -> extra columns and date maths in this loop
        BillerResult r = adapterFor(p).queryStatus(p.reference());
        ...
    }
}
```

## AI refactoring prompt

*Honesty note: written afterwards to state the constraints the AI worked under.*

> **Role:** senior Java developer. **Task:** schedule re-queries of Unknown payments as objects.
> **Constraints:** delays from configuration (`paylink.payments.retry-delays=1m,5m,15m`); a
> confirmed answer completes the payment, a refusal fails and refunds it, anything else schedules
> the next attempt; after the last one record "waiting for reconciliation"; a test clock must be
> able to drive it. **Output:** command interface, scheduler (invoker), concrete command.

## AI answer (summary)

`RetryCommand` (`dueAt`, `describe`, `execute`). `RetryScheduler` keeps commands in a priority
queue ordered by `dueAt`; `runDue(now)` runs every due command, and a `@Scheduled` tick calls it
with the real clock. `RequeryCommand` re-queries one payment and either finishes it or schedules
the next attempt. `GET /api/admin/payments/retries` lists the pending commands.

## Critique of the AI answer

> ✍️ **Owner of this module: review these points and rewrite them in your own words before submission.**

1. **Commands live in memory.** A restart loses scheduled retries; Unknown payments then wait for
   reconciliation (still safe, because nothing is refunded automatically). Persisting commands
   (they are plain objects, which is the point of the pattern) is the fix.
2. **Compile error, fixed:** the first draft gave the command and a private helper the same name
   (`describe`), which clashed inside the inner class.
3. **`NOT_FOUND` does not fail the payment.** The AI considered treating "biller has no record" as a
   refusal; that would refund money the biller might still process. Kept as "try again", matching
   the brief's rule that only reconciliation decides.
4. **Testability is real:** `runDue(Instant)` lets the test move a fake clock 1, 5, 15 minutes and
   count exactly 3 re-queries.

## Final code

```java
public interface RetryCommand {
    Instant dueAt();
    String describe();
    void execute();
}

public int runDue(Instant now) {           // RetryScheduler (invoker)
    RetryCommand next;
    while ((next = queue.peek()) != null && !next.dueAt().isAfter(now)) {
        queue.poll().execute();
    }
}
```
