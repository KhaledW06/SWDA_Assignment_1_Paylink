# ADR 0001 — Architecture style: modular monolith with hexagonal ports

- **Status:** Accepted
- **Date:** 2026-12-18
- **Owner:** Abdelrahman (Architecture Lead, Phase 2)

## Context

PayLink has eight modules (Accounts and Wallet, Biller Catalog, Payment Processing, Biller
Integration, Fees and Commissions, Notifications, Fraud Checks, Reconciliation). The brief asks
for a layered or hexagonal modular monolith first, then an evolution of Notifications and
Reconciliation to an event-driven style. The team is three students with three weeks, one
deployable on a laptop, and the hardest quality is **correctness with money** (no double charge,
no negative balance).

## Options considered

| | A. Modular monolith (chosen) | B. Microservices from day one | C. Classic layered monolith (no module boundaries) |
|---|---|---|---|
| Deployment | One Spring Boot JAR + DB + broker | ~8 services, each with its own container and DB | One JAR |
| Money consistency | Hold + ledger write in one process, one lock / one DB transaction | Needs sagas or 2-phase commit between Wallet and Payment services | Same as A |
| Effort for 3 people | Low | Very high (service discovery, contracts, distributed tracing) | Lowest |
| Modifiability | Good if module boundaries are enforced | Best isolation | Poor: any class can call any other |
| Performance | In-process calls (µs) | Network hop per step (ms) | Same as A |
| Path to evolve | Extract a module behind its port later | Already split | Hard: no seams |

## Decision

Use **option A**: one deployable, one package per module, and each module has a single public entry point:

| Module | Package | Public entry point |
|---|---|---|
| Accounts and Wallet | `accounts`, `wallet` | `AccountService`, `WalletService` |
| Biller Catalog | `catalog` | `BillerCatalogService` |
| Fees and Commissions | `fees` | `FeeCalculator` |
| Fraud Checks | `fraud` | `FraudCheckService` |
| Payment Processing | `payment` | `PaymentService` |
| Notifications | `messaging` | `NotificationService` (via RabbitMQ) |
| Audit (cross-cutting) | `audit` | `AuditLog` |

Modules depend on each other through small **ports** (hexagonal style) instead of concrete classes:

- `fraud.AccountBlockLookup` is implemented by `AccountService`. Fraud does not know about accounts storage.
- `funds.RefundNotifier` is implemented by an adapter over `PaymentEventPublisher`. The money code does not know about RabbitMQ.
- Domain classes have no Spring annotations; they are assembled in `config.CoreModulesConfig`.

Notifications and Reconciliation are the two modules that move to an event-driven style (ADR 0002).

## Consequences

- ✅ A hold and its ledger entry happen under one lock (today) or one DB transaction (with persistence). No saga needed for the money path.
- ✅ Unit tests build modules with plain constructors (e.g. `new WalletService(auditLog, clock, zone)`). This keeps coverage of domain logic cheap.
- ✅ A module can later be extracted as a service behind its existing port.
- ⚠️ One process means one failure domain. A crash stops every module. Mitigated by Docker restart policy and the health check in CI/CD.
- ⚠️ Boundaries are enforced by convention only. A future step is an ArchUnit test that forbids, e.g., `fraud` importing `wallet`.
- ⚠️ In Phase 2 the services keep state in memory (`ConcurrentHashMap`) while the SQL Server schema (V1–V3) is defined. Wiring JDBC repositories behind the same service APIs is the next step. A restart currently loses wallets and payments.
