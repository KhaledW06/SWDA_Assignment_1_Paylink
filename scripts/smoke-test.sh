#!/usr/bin/env bash
# Usage: smoke-test.sh <base-url>
# Registers a customer, tops up, pays an ElectroCo bill and expects COMPLETED.
set -euo pipefail
base="${1:-http://localhost:8080}"
phone="010$(date +%s | tail -c 9)"
customer=$(curl -fsS -X POST "$base/api/accounts" -H 'Content-Type: application/json' \
  -d "{\"fullName\":\"Smoke Test\",\"phone\":\"$phone\"}" | python3 -c 'import sys,json;print(json.load(sys.stdin)["id"])')
curl -fsS -X POST "$base/api/accounts/$customer/wallet/top-up" -H 'Content-Type: application/json' \
  -d '{"amount":"500.00","source":"CARD"}' >/dev/null
status=$(curl -fsS -X POST "$base/api/bill-payments" -H 'Content-Type: application/json' -H "Idempotency-Key: smoke-$phone" \
  -d "{\"customerId\":\"$customer\",\"billerCode\":\"ELECTROCO\",\"serviceCode\":\"ELEC_BILL\",\"inputs\":{\"meterNumber\":\"123456789\"},\"amount\":\"350.00\"}" \
  | python3 -c 'import sys,json;print(json.load(sys.stdin)["status"])')
echo "Smoke payment status: $status"
[ "$status" = "COMPLETED" ]
