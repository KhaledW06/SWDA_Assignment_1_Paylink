# ADR 0003 — Who owns which data: one database, tables owned per module

- **Status:** Accepted
- **Date:** 2026-12-18
- **Owner:** Abdelrahman (Architecture Lead, Phase 2)

## Context

Money correctness needs the hold, the ledger entry and the payment state change to be
consistent. The brief requires at least 10 tables with migrations in the repository; we have 17
(`migrations/V1`–`V3`). We still want each module to be replaceable without other modules
reading its tables.

## Options considered

| | A. Shared SQL Server database, tables owned per module (chosen) | B. Database per module/service |
|---|---|---|
| Atomic hold + ledger + state change | One local transaction | Distributed transaction or saga with compensations |
| Concurrency control on a wallet | Row lock: `SELECT … FROM wallets WITH (UPDLOCK, ROWLOCK)` | Same, but cross-service calls need idempotent retries |
| Operational cost | One container in docker compose | One DB container per service, more memory on a laptop |
| Coupling risk | Another module could query a table directly | Impossible by construction |
| Reporting (FR-28 daily totals) | Simple SQL joins | Needs a reporting copy or events |

## Decision

**Option A.** We keep one SQL Server database and give every table exactly one owning module.
Only that module's code writes to the table. Other modules go through the owner's public service
or consume its events.

| Owner module | Tables |
|---|---|
| Accounts and Wallet | `users`, `wallets`, `ledger_entries` (append-only), `account_blocks` |
| Biller Catalog | `billers`, `biller_services`, `biller_service_fields` |
| Fees and Commissions | `fee_rules`, `promotions` |
| Payment Processing | `payments`, `payment_state_history`, `idempotency_keys` |
| Biller Integration | `biller_callbacks` |
| Notifications | `notification_log` |
| Reconciliation | `reconciliation_reports`, `reconciliation_items` |
| Platform (shared, read-only for modules) | `system_configs`, `audit_logs` (insert-only for everyone) |

Rules:

- Every money column is `DECIMAL(18,2)`; percentages are `DECIMAL(9,6)`. No `FLOAT` or `REAL`.
- `ledger_entries` has no `updated_at` and is never updated or deleted. Balances are `SUM(amount)` and `SUM(held_amount)` per wallet (FR-5).
- `wallets.available_balance` and `wallets.held_balance` from V1 are kept only as a cache with `CHECK (>= 0)` as a last safety net. The ledger is the source of truth.

## Consequences

- ✅ The money path stays one ACID transaction. Negative balances are prevented by the lock in code and by the CHECK constraint in the database.
- ✅ Ownership is written down, so the discussion question "who owns X?" has one answer.
- ⚠️ Nothing technical stops a module from reading another's table. This depends on code review (every PR has a reviewer) and a future ArchUnit check.
- ⚠️ If a module is ever extracted, its tables move to a new database. The ownership table above is the migration plan.
