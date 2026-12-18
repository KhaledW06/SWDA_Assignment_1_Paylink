#!/usr/bin/env bash
# Usage: rollback.sh <image>   (default paylink-api:previous)
# Rollback step: start the API again on the last image that passed, keep the database
# and broker as they are, and health-check it.
set -euo pipefail
image="${1:-paylink-api:previous}"
if ! docker image inspect "$image" >/dev/null 2>&1; then
  echo "No rollback image $image found" >&2
  exit 1
fi
echo "Rolling back paylink-api to $image"
PAYLINK_IMAGE="$image" docker compose up -d --no-build --no-deps paylink-api
bash "$(dirname "$0")/health-check.sh" http://localhost:8080/health 60
