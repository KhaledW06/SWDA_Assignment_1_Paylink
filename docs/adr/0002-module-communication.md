# ADR 0002 — How modules communicate: synchronous on the money path, events after it

- **Status:** Accepted
- **Date:** 2026-12-18
- **Owner:** Abdelrahman (Architecture Lead, Phase 2)

## Context

A payment touches fraud checks, fees, the wallet, the biller and notifications. Some of these
steps must succeed **before** the customer gets an answer (fraud, fee, hold). Others must **not**
block or undo the payment when they fail: the brief's hard case #5 says a completed payment stays
completed even when the SMS provider is down. Reconciliation runs nightly and is batch by nature.

## Options considered

| | A. Everything synchronous (method calls) | B. Everything through events | C. Hybrid (chosen) |
|---|---|---|---|
| Hold before calling biller (FR-12) | Natural | Needs a saga; the customer waits on async replies | Synchronous |
| SMS down (hard case #5) | Payment thread blocks on retries (3 × delay) and may time out | Isolated | Isolated: event queued, retried by the consumer |
| Latency of `POST /payments` | Includes SMS time | Low but complex | Low |
| Debugging | One stack trace | Correlation IDs across queues | Stack trace for money, IDs for events |
| Ordering / duplicates | Not an issue | Must handle duplicate delivery everywhere | Only in Notifications and Reconciliation |

## Decision

**Option C.**

1. **Synchronous, in-process** for the money path: `FraudCheckService.check` → `FeeCalculator.quote`
   → `PaymentFundsService.reserve` (wallet hold) → biller adapter → capture or release. Each call
   returns a result the payment state machine acts on immediately.
2. **Asynchronous events over RabbitMQ** once a payment reaches an outcome. `PaymentEventPublisher`
   sends a `PaymentFinishedEvent` to the topic exchange with routing key `payment.<state>`.
   `NotificationConsumer` sends SMS and push with 3 retries, then marks the message undelivered.
   `ReconciliationConsumer` reads the same events from its own `reconciliation.queue` into an
   `EventJournal` (its own view, used for daily totals, FR-28). The nightly job compares each
   biller's settlement file with PayLink's payments through the `PaymentRecords` port and flags
   differences for support; it can only settle `Unknown` payments, never change a final state.
3. The money code reaches the broker only through the `RefundNotifier` port. If publishing throws,
   the refund still stands and a warning is logged (tested in `HardCase3BillerRefusalRefundTest`).

## Consequences

- ✅ Failure of Notifications cannot roll back or delay money movements.
- ✅ Adding a new consumer means a new queue binding; the publisher does not change (Observer style). Reconciliation's daily totals (FR-28) were added this way.
- ⚠️ Events are published after the state change but outside a DB transaction, so an event can be lost if the process dies in between. A transactional outbox table is the known fix. It is not built yet.
- ⚠️ Consumers must be idempotent, because RabbitMQ delivers at least once. `notification_log` stores the payment id, so duplicates can be detected; `EventJournal` keys events by reference, so a redelivered event is counted once.
