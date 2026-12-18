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

It gave two methods the same name (`describe`), so the code did not compile. I renamed the helper
to `reasonOf`.

The AI suggested refunding when the biller says "not found". I rejected it: the biller may still
process the payment, so the customer could get the service and the money back. The brief says only
reconciliation decides.

Retry commands are kept in memory, so a restart loses them. It is still safe: the money stays held
and reconciliation settles the payment later. The fix is to save the commands in the database; they
are plain objects, which is exactly why Command makes this easy.

`runDue(Instant)` lets the test move a fake clock to 1, 5 and 15 minutes and check exactly 3
re-queries, without waiting 15 real minutes.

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
