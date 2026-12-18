#!/usr/bin/env bash
# Usage: health-check.sh <url> <timeout-seconds>
# Waits until the URL answers 200 with "UP", or fails after the timeout.
set -euo pipefail
url="${1:-http://localhost:8080/health}"
timeout="${2:-60}"
for ((i = 0; i < timeout; i += 2)); do
  if body=$(curl -fsS "$url" 2>/dev/null) && grep -q '"UP"' <<<"$body"; then
    echo "Healthy after ${i}s: $body"
    exit 0
  fi
  sleep 2
done
echo "Health check failed: $url did not report UP within ${timeout}s" >&2
exit 1
