# Change request: ElectroCo API v2

**Request (brief 2.4):** ElectroCo moves to API v2. Field names change, amounts move from pounds to
piasters, and every request must be signed. PayLink must absorb this by changing only the
ElectroCo integration.

## What changed in ElectroCo's API

| | v1 | v2 |
|---|---|---|
| Inquiry | `GET /v1/bills/{meter}` → `amountDue: "350.00"` | `GET /v2/bills/{meter}` → `due_piasters: 35000` |
| Payment body | `meterNumber`, `amount: "350.00"`, `reference` | `meter_id`, `amount_piasters: 35000`, `payment_ref` |
| Answer | `status: PAID` / `error`, `message` | `result: SUCCESS` / `error_code`, `error_text` |
| Security | none | `X-Signature`: HMAC-SHA256 of the body (POST) or path (GET) |

The mock billers serve both versions side by side (`mock-billers/MockBillers.java`). A v2 request
without a valid signature gets `401 BAD_SIGNATURE`.

## Files changed (the whole change is one commit on the `billers` package)

| File | Module | Change |
|---|---|---|
| `src/paylink-api/src/main/java/com/paylink/paylink_api/billers/ElectroCoAdapter.java` | Biller Integration | v2 paths and field names, pounds ↔ piasters conversion, HMAC signing |
| `src/paylink-api/src/test/java/com/paylink/paylink_api/billers/BillerAdaptersTest.java` | Biller Integration (tests) | v2 inquiry, payment body + signature, refusal codes, exact piaster conversion |
| `src/paylink-api/src/main/resources/application.properties` | configuration | `paylink.billers.electroco-secret` (from `ELECTROCO_V2_SECRET`) |
| `docker-compose.yml` | configuration | passes `ELECTROCO_V2_SECRET` to the API container |

`git diff --stat` of the change commit: 4 files changed, 86 insertions(+), 28 deletions(-).

## What did not change

No file in `billpay/`, `payment/`, `wallet/`, `fees/`, `fraud/`, `catalog/`, `accounts/`, `funds/`,
`messaging/`, `reconciliation/` or `migrations/` was touched. You can check this with:

```bash
git log --oneline --grep="ElectroCo API v2"   # find the change commit
git show --stat <that-commit>                   # the four files above plus this document
```

Why it stayed inside one class:

- Payment Processing talks to billers only through `BillerAdapter` (Adapter pattern) and gets
  the adapter from `BillerAdapterFactory` by biller code (Factory pattern).
- Inside PayLink every amount is `BigDecimal` pounds with 2 decimals. Piasters exist only inside
  `ElectroCoAdapter.toPiasters/toPounds`.
- Every biller answer is normalised to `BillerResult` (CONFIRMED, REFUSED with code and message,
  PENDING, TIMEOUT, NOT_FOUND). ElectroCo's new error fields map to the same `code`/`message`,
  so refunds and SMS texts did not change.
- The signing secret is configuration (`ELECTROCO_V2_SECRET`), not code, and is never logged.

## Evidence

- `BillerAdaptersTest`: 13 tests green, including `electroCoV2PaymentUsesNewFieldsPiastersAndASignature`
  and `piasterConversionIsExact`.
- The rest of the suite (payments, hard cases, wallet, fees, fraud, reconciliation) passes
  unchanged: 173 tests, 0 failures.
