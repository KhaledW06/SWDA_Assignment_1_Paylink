# Pattern note — Observer (payment events for Notifications and Reconciliation)

**Folders:** `billpay/` (`PaymentEventSink`, `AsyncPaymentEventSink`), `messaging/` (`PaymentEventPublisher`, `RabbitConfig`, `NotificationConsumer`), `reconciliation/ReconciliationConsumer.java`
**Tests:** `billpay/AsyncPaymentEventSinkTest`, `messaging/PaymentEventSerializationTest`, `messaging/NotificationServiceTest`, `messaging/SmsOutageTest`, `reconciliation/ReconciliationServiceTest`, `hardcases/HardCase7SettlementMismatchTest`

## Problem

When a payment finishes (Completed, Rejected or Refunded), two other modules must react:
Notifications sends an SMS and a push message (FR-22, FR-23), and Reconciliation records the
payment for the daily totals and the nightly settlement comparison (FR-26). Neither reaction may
slow down or undo the payment: an SMS provider that is down must not roll back a completed
payment (hard case #5). New reactions (for example an e-mail receipt) should not need a change in
Payment Processing.

## Code before (the design that was rejected)

```java
// inside BillPaymentService, after the biller confirmed
payment.complete();
notificationService.sendSms(customer, "Your bill was paid ...");   // waits for the SMS provider
reconciliationService.record(payment);                            // one more direct dependency
```

Payment Processing would know every listener, wait for each one, and fail when the SMS
provider fails.

## Design

- **Subject:** `BillPaymentService` knows only the one-method port `PaymentEventSink` and calls
  `publish(PaymentFinishedEvent)` when a payment reaches a final state.
- **Event bus:** `PaymentEventPublisher` sends the event to the RabbitMQ topic exchange
  `paylink.events` with the routing key `payment.<state>`.
- **Observers:** each module has its own durable queue bound with `payment.*`:
  `notifications.queue` → `NotificationConsumer`, `reconciliation.queue` → `ReconciliationConsumer`.
  A new observer is a new queue, binding and `@RabbitListener`; the payment code does not change.
- **Never blocking the payment:** `AsyncPaymentEventSink` hands the event to one background
  thread with a bounded queue (10,000 by default). When the queue is full the event is dropped and
  counted; the payment still completes.

## Problems found during load testing and how they were fixed

### 1. No event ever reached the broker

The JSON message converter had been removed from `RabbitConfig`. Spring then used its default
converter, which refuses the `PaymentFinishedEvent` record, so every publish failed. A failed
publish is only logged, so all payment tests stayed green. The load test log showed it: 18,000
failed publishes in three runs.
**Fix (test-first):** `PaymentEventSerializationTest` sends an event through the application's
own `RabbitTemplate` converter and reads it back (red `770ebd2`). The JSON converter was restored,
trusting only the `messaging` package when a message is read back (green `6738d6e`).

### 2. A down broker slowed every payment

With events really sent, `publish` waited for a RabbitMQ connection on the request thread. With no
broker the load test median rose from 2–5 ms to 564 ms (max 2.5 s).
**Fix (test-first):** `AsyncPaymentEventSinkTest` requires `publish` to return at once while the
broker hangs, a failing publish not to throw, and a full queue to drop instead of block (red
`b6650ed`). `AsyncPaymentEventSink` makes them pass (green `8f60792`). Median latency with the
broker down is back to 2–4 ms ([load-test.md](../load-test.md), runs 10–11).

## Trade-offs

- Events queued in memory are lost if the API stops before sending them, and events are dropped
  when 10,000 are waiting. A transactional outbox (ADR 0002) removes both; it is the next step.
- Consumers may receive an event twice (broker redelivery), so they must be idempotent:
  `EventJournal` keeps one record per payment reference, so a redelivered event overwrites
  itself instead of being counted twice.
