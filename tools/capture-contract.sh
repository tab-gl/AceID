#!/usr/bin/env bash
#
# capture-contract.sh — capture the four authenticated account endpoints from a live
# (staging) Ace ID issuer and write them as test fixtures.
#
# WHY THIS EXISTS
#   The unit tests in data/src/test/kotlin/tab/aid/data/AceAccountRepositoryTest.kt parse
#   data/src/test/resources/contract/*.json. Those files are the contract: if the service
#   changes a key, the captured fixture changes, and a nightly run of this script with
#   `--check` fails loudly instead of the app silently reading an empty list.
#
#   This script is the "capture, don't author" fix for the contract drift that AND-01..03
#   describe. The committed fixtures were NOT captured from the service: they were written
#   from the audit's description of it and are UNVERIFIED until a run of this script
#   (one-off capture, then commit the output) replaces them with real responses.
#   Until then, treat any fixture-based green as a statement about the fixtures, not the service.
#
# USAGE
#   # One-off capture (writes the four fixture files):
#   ACE_ID_ISSUER=https://identity.staging.ace-base.cc \
#   ACE_ID_CONTRACT_TOKEN="$(aid-cli session token)" \
#   ./tools/capture-contract.sh
#
#   # Nightly / CI gate — fail if the live contract differs from the committed fixtures:
#   ACE_ID_ISSUER=... ACE_ID_CONTRACT_TOKEN=... ./tools/capture-contract.sh --check
#
# TOKEN
#   Provide ACE_ID_CONTRACT_TOKEN, or install tab-gl/aid-cli and let the script obtain one:
#   `aid-cli session token`. Never commit a token; the script only reads it from the env.
#
# EXIT CODES
#   0  captured (or, with --check, contract matches)
#   1  a request failed, or (--check) the live contract differs from the committed fixtures
#   2  missing prerequisite (curl / token / issuer)

set -euo pipefail

CHECK_MODE=0
for arg in "$@"; do
  case "$arg" in
    --check) CHECK_MODE=1 ;;
    -h|--help) sed -n '2,40p' "$0"; exit 0 ;;
    *) echo "unknown argument: $arg" >&2; exit 2 ;;
  esac
done

ISSUER="${ACE_ID_ISSUER:-https://identity.ace-base.cc}"
TOKEN="${ACE_ID_CONTRACT_TOKEN:-}"

if ! command -v curl >/dev/null 2>&1; then
  echo "curl is required" >&2
  exit 2
fi

if [ -z "$TOKEN" ] && command -v aid-cli >/dev/null 2>&1; then
  TOKEN="$(aid-cli session token 2>/dev/null || true)"
fi

if [ -z "$TOKEN" ]; then
  echo "no token: set ACE_ID_CONTRACT_TOKEN or install aid-cli" >&2
  exit 2
fi

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT_DIR="$ROOT/data/src/test/resources/contract"
mkdir -p "$OUT_DIR"

# Endpoints as named in data/.../api/AceIdApi.kt.
declare -A ENDPOINTS=(
  [me]=/api/me
  [logs]=/api/me/logs?limit=25\&page=0
  [devices]=/api/me/devices
  [connected-apps]=/api/me/connected-apps
)

fetch() {
  local name="$1" path="$2" target="$3"
  local body
  body="$(curl -fsS -G \
    --url "$ISSUER$path" \
    -H "Authorization: Bearer $TOKEN" \
    -H "Accept: application/json" \
    --data-urlencode "limit=25" \
    --data-urlencode "page=0" 2>/dev/null)" || {
    echo "request failed: $name ($ISSUER$path)" >&2
    return 1
  }
  # Pretty-print so diffs are stable and human-readable.
  printf '%s\n' "$body" | python3 -m json.tool > "$target" 2>/dev/null || printf '%s\n' "$body" > "$target"
  echo "captured $name -> $target"
}

RC=0
for name in me logs devices connected-apps; do
  path="${ENDPOINTS[$name]}"
  target="$OUT_DIR/$name.json"
  if [ "$CHECK_MODE" -eq 1 ]; then
    tmp="$(mktemp)"
    if fetch "$name" "$path" "$tmp"; then
      if ! diff -q "$tmp" "$target" >/dev/null 2>&1; then
        echo "CONTRACT DRIFT: $name.json differs from live $ISSUER"
        diff "$target" "$tmp" | head -40
        RC=1
      fi
    else
      RC=1
    fi
    rm -f "$tmp"
  else
    fetch "$name" "$path" "$target" || RC=1
  fi
done

if [ "$CHECK_MODE" -eq 1 ] && [ "$RC" -eq 0 ]; then
  echo "contract matches $ISSUER"
fi
exit "$RC"
