# Demo video script (8 minutes)

Brief 4, item 9: pay a bill through a mock biller, show a failed payment being refunded, then show
the pipeline deploying. Record the screen with the terminal and a browser side by side.
Before recording: `docker compose up --build` and wait for `Started PaylinkApiApplication`.
All commands are in the README's "Demo" section; copy them from there.

| Time | Show | Say (one or two sentences) |
|---|---|---|
| 0:00–0:40 | README, then `docker compose ps` | "PayLink is a bill-payment wallet. One command starts the API, SQL Server, RabbitMQ, the mock SMS provider and three mock billers." |
| 0:40–1:20 | Swagger UI at `localhost:8080/swagger-ui.html` | "42 endpoints are documented in OpenAPI. Here are the payment, support and reconciliation groups." |
| 1:20–2:00 | Register Sara, top up 1000 EGP, `GET /wallet` | "Every balance change is a ledger entry; the balance is computed from the ledger." |
| 2:00–3:00 | Bill inquiry, then pay 350.00 to ElectroCo with an `Idempotency-Key` | "Inquiry shows 350 + 2.50 fee = 352.50. The payment goes Initiated, FundsHeld, SentToBiller, Completed." Show the `history` in the response. |
| 3:00–3:30 | Send the same request again with the same key | "Same key, same payment, charged once (hard case #1)." Show the wallet: 647.50. |
| 3:30–5:00 | `POST localhost:9000/admin/aquaco?fail=true`, pay a water bill, then `GET /wallet` and the mock SMS log | "AquaCo refuses with code AQ-503. The payment becomes Failed, the hold is released (Refunded) and the SMS says why (hard case #3)." |
| 5:00–5:40 | `electroco?delayMs=12000`, pay, `GET /api/admin/payments/retries` | "No answer in 10 s: the payment is Unknown, the money stays held, and re-queries are scheduled at 1, 5 and 15 minutes. It is never refunded automatically." |
| 5:40–6:20 | `POST /api/admin/reconciliation/AQUACO/run` after `aquaco?settle=<refunded reference>&amount=120.00` | "The settlement file lists a payment we have as failed: reconciliation flags it for support (hard case #7)." |
| 6:20–7:40 | GitHub Actions: a run on `main` | "Every push: lint, 192 tests, coverage gate at 70% (we have 90%), images. On main it deploys the stack, checks health, pays a bill as a smoke test, practises a rollback to the previous image and back, and rolls back for real if anything fails." Open the coverage summary. |
| 7:40–8:00 | `docs/patterns/README.md` | "Seven patterns, ADRs for the architecture decisions, and the ElectroCo v2 change touched only one adapter." |

Tips: reset the mocks between scenes with `POST localhost:9000/admin/{biller}/reset`; keep the
terminal font large; do not show `.env` or passwords.
