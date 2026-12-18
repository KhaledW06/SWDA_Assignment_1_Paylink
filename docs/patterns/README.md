# Pattern catalogue

Seven patterns, each applied for a real reason. Five have a full note (problem, code before,
AI prompt and answer, critique, final code); Observer has a design note with the two problems the
load test found in it.

| Pattern | Problem it solves in PayLink | Folder(s) | Note | Tests |
|---|---|---|---|---|
| **Strategy** | Four fee rules (fixed, percentage, tiered, promotion) without a growing switch | `fees/`, `fees/strategy/` | [strategy-fees.md](strategy-fees.md) | `FeeCalculatorTest` |
| **Chain of Responsibility** | Fraud rules (blocked, amount, daily limit, velocity) run in order and stop at the first failure | `fraud/`, `fraud/chain/` | [chain-of-responsibility-fraud.md](chain-of-responsibility-fraud.md) | `FraudCheckServiceTest` |
| **Adapter** | Each biller speaks its own protocol (REST JSON, SOAP-style XML, async callback, signed v2) | `billers/` | [adapter-factory-billers.md](adapter-factory-billers.md) | `BillerAdaptersTest`, `HardCase8NewBillerTest` |
| **Factory** | Pick the adapter for a biller code without `if (biller == ...)` in Payment Processing | `billers/BillerAdapterFactory.java` | [adapter-factory-billers.md](adapter-factory-billers.md) | `BillerAdaptersTest` |
| **Command** | Unknown payments re-queried after 1, 5, 15 min as queued objects | `billpay/RetryCommand.java`, `billpay/RetryScheduler.java` | [command-retries.md](command-retries.md) | `HardCase2SlowBillerUnknownTest` |
| **State** | Only the transitions of brief 2.5 are possible | `payment/state/` | [state-payment.md](state-payment.md) | `payment/state/*Test`, `HardCase3/4` |
| **Observer** | Notifications and Reconciliation react to finished payments without the payment code knowing them | `messaging/`, `reconciliation/ReconciliationConsumer.java`, `billpay/PaymentEventSink.java`, `billpay/AsyncPaymentEventSink.java` | [observer-payment-events.md](observer-payment-events.md), ADR 0002 | `NotificationServiceTest`, `SmsOutageTest`, `ReconciliationServiceTest`, `PaymentEventSerializationTest`, `AsyncPaymentEventSinkTest` |

All paths are under `src/paylink-api/src/main/java/com/paylink/paylink_api/`.
