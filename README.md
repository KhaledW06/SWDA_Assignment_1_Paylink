# PayLink

Bill payments over a wallet (electricity, water, mobile top-up, internet) with three mock billers,
fees, fraud checks, refunds, notifications and nightly reconciliation.
Java 21, Spring Boot 4.2, SQL Server, RabbitMQ, Docker Compose.

## Run it (two commands)

Needs only Docker (Docker Desktop on Windows/macOS).

```bash
git clone https://github.com/KhaledW06/SWDA_Assignment_1_Paylink.git && cd SWDA_Assignment_1_Paylink
docker compose up --build
```

When `paylink-api` logs `Started PaylinkApiApplication`:

| What | Where |
|---|---|
| Health | http://localhost:8080/health |
| API docs (Swagger UI) | http://localhost:8080/swagger-ui.html |
| OpenAPI document | http://localhost:8080/v3/api-docs (copy in `docs/openapi.json`) |
| RabbitMQ console | http://localhost:15672 (user `paylink`, password from `RABBIT_PASSWORD`, default in `docker-compose.yml`) |
| Mock billers | http://localhost:9000 (state: `GET /admin/state`) |
| Mock SMS | http://localhost:8081 (state: `GET /admin/status`) |

Compose starts: SQL Server, a one-shot `db-init` job (creates the database), RabbitMQ, the mock SMS
provider, the mock billers (ElectroCo v1+v2, AquaCo, TopUpNet) and the API. Flyway applies
`migrations/` at startup. Passwords have development defaults; override them with a `.env` file
(`DB_PASSWORD`, `RABBIT_PASSWORD`, `ELECTROCO_V2_SECRET`).

## Demo: pay a bill, then see a failed one refunded

```bash
# 1. Register Sara and top up 1000 EGP
SARA=$(curl -s -X POST localhost:8080/api/accounts -H 'Content-Type: application/json' \
  -d '{"fullName":"Sara Ahmed","phone":"01012345678"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["id"])')
curl -s -X POST localhost:8080/api/accounts/$SARA/wallet/top-up -H 'Content-Type: application/json' -d '{"amount":"1000.00","source":"CARD"}'

# 2. Bill inquiry: amount, fee and total
curl -s localhost:8080/api/billers/ELECTROCO/bills/123456789

# 3. Pay (send the same Idempotency-Key again: you get the same payment, charged once)
curl -s -X POST localhost:8080/api/bill-payments -H 'Content-Type: application/json' -H 'Idempotency-Key: demo-1' \
  -d "{\"customerId\":\"$SARA\",\"billerCode\":\"ELECTROCO\",\"serviceCode\":\"ELEC_BILL\",\"inputs\":{\"meterNumber\":\"123456789\"},\"amount\":\"350.00\"}"

# 4. Make AquaCo refuse, pay a water bill: Failed -> Refunded, SMS with the reason
curl -s -X POST 'localhost:9000/admin/aquaco?fail=true'
curl -s -X POST localhost:8080/api/bill-payments -H 'Content-Type: application/json' \
  -d "{\"customerId\":\"$SARA\",\"billerCode\":\"AQUACO\",\"serviceCode\":\"WATER_BILL\",\"inputs\":{\"accountNumber\":\"123456\"},\"amount\":\"120.00\"}"
curl -s localhost:8080/api/accounts/$SARA/wallet
```

Other switches on the mock billers (`POST /admin/{electroco|aquaco|topupnet}?...`, reset with `/admin/{biller}/reset`):

| Hard case | Switch | Then |
|---|---|---|
| #2 slow biller | `electroco?delayMs=12000` | payment is `UNKNOWN`, money held; `GET /api/admin/payments/retries` |
| #5 SMS down | `POST localhost:8081/admin/fail` | payment still completes; notification marked `UNDELIVERED` |
| #6 double callback | `topupnet?duplicateCallback=true` | top-up completes once; history shows the ignored duplicate |
| #7 settlement mismatch | `aquaco?settle=<reference>&amount=120.00` for a refunded payment | `POST /api/admin/reconciliation/AQUACO/run` flags `STATE_MISMATCH` |

Support search with full history: `GET /api/support/payments?reference=<id>`.

## Modules

| Module | Package | Patterns |
|---|---|---|
| Accounts and Wallet | `accounts`, `wallet`, `funds`, `audit` | append-only ledger, per-wallet lock |
| Biller Catalog | `catalog` | |
| Payment Processing | `billpay`, `payment` | State, Command (retries) |
| Biller Integration | `billers`, `mock-billers/` | Adapter, Factory |
| Fees and Commissions | `fees` | Strategy (+ promotion decorator) |
| Fraud Checks | `fraud` | Chain of Responsibility |
| Notifications | `messaging` | Observer over RabbitMQ |
| Reconciliation | `reconciliation` | event consumer + port |

Details: [pattern catalogue](docs/patterns/README.md), [ADRs](docs/adr/),
[quality analysis](docs/quality-analysis.md), [ElectroCo v2 change request](docs/change-request-electroco-v2.md),
[deployment comparison](docs/deployment-comparison.md), [final report](docs/final-report.md).

## Tests

```bash
cd src/paylink-api
./mvnw verify          # Windows: mvnw.cmd verify
```

Runs all tests (no Docker needed; H2 in memory, billers stubbed) and the JaCoCo gate (70% line
coverage on domain logic). Report: `src/paylink-api/target/site/jacoco/index.html`.
Each hard case from brief 2.7 has a test in `src/test/java/.../hardcases/` (#5 is
`messaging/SmsOutageTest`).

## Pipeline

`.github/workflows/ci.yml`: every push builds, lints (compiler warnings are errors, compose file
validated), runs all tests with coverage, and builds both images. On `main` it deploys the stack
with compose, health-checks it, runs a smoke payment, and rolls back on failure.

Manual rollback to the previous image:

```bash
bash scripts/rollback.sh paylink-api:previous
```
