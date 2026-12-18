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

## AI refactoring prompt (restated in structured form)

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

### 1. Name clash
- **Issue:** the AI gave the command method and a private helper the same name, `describe`.
- **Example:** the inner class did not compile.
- **Fix:** renamed the helper to `reasonOf`.

### 2. Refunding when the biller says "not found" (rejected)
- **Issue:** the AI suggested treating `NOT_FOUND` on re-query as a refusal and refunding.
- **Example:** the biller may still be processing the payment; the customer would get the service
  and the money back.
- **Fix:** rejected; `NOT_FOUND` means "try again", and only reconciliation can fail an Unknown
  payment (brief 2.5).

### 3. Commands kept in memory
- **Issue:** scheduled re-queries live only in memory.
- **Example:** if the app restarts, the 5- and 15-minute retries are lost.
- **Fix:** accepted for now, because it is still safe: the money stays held and reconciliation
  settles the payment. The real fix is saving the commands in the database (they are plain objects).

### 4. Testing without waiting (kept)
- **Issue:** none; the AI got this right.
- **Example:** `runDue(Instant)` lets the test move a fake clock to 1, 5 and 15 minutes.
- **Fix:** kept; the test checks exactly 3 re-queries without waiting 15 real minutes.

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
