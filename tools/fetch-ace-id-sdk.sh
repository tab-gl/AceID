#!/usr/bin/env bash
# Downloads the pinned Ace ID Android SDK release into libs/ and verifies it.
#
# The SDK is published by tab-gl/aid-sdk as a GitHub release artifact
# (ace-id-sdk-android-<version>.aar) with a SHA256SUMS file. Maven Central
# publication is staged but user-managed, so the release AAR is the reproducible
# channel today.
#
# When cc.ace-base:ace-id-android is on Maven Central, replace
#   implementation(libs.ace.id.sdk)
# in data/build.gradle.kts with
#   implementation("cc.ace-base:ace-id-android:<version>")
# and delete this script, the flatDir repository and libs/.
set -euo pipefail

VERSION="${ACE_ID_SDK_VERSION:-0.2.5}"
REPO="tab-gl/aid-sdk"
ASSET="ace-id-sdk-android-${VERSION}.aar"
BASE_URL="https://github.com/${REPO}/releases/download/${VERSION}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="${ROOT}/libs"
PIN_FILE="${ROOT}/gradle/ace-id-sdk-${VERSION}.sha256"

sha256_of() {
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$1" | awk '{print $1}'
  else
    shasum -a 256 "$1" | awk '{print $1}'
  fi
}

mkdir -p "${DEST}"

# Transient CDN failures should not break a build; retry a few times with backoff.
fetch() {
  local url="$1" out="$2" attempt
  for attempt in 1 2 3; do
    if curl --fail --location --proto '=https' --tlsv1.2 \
             --retry 2 --retry-delay 1 --connect-timeout 15 \
             --silent --show-error --output "${out}" "${url}"; then
      return 0
    fi
    echo "  attempt ${attempt} failed for ${url}" >&2
    sleep $((attempt * 2))
  done
  return 1
}

echo "→ Fetching ${ASSET} (${VERSION})"
# The release CDN (release-assets.githubusercontent.com) is not the API host, and some
# networks — CI sandboxes included — allow one but not the other. `gh release download`
# goes through the API with the caller's credentials, so it is tried as a fallback
# rather than making the script depend on a single host.
if ! fetch "${BASE_URL}/${ASSET}" "${DEST}/${ASSET}"; then
  if command -v gh >/dev/null 2>&1; then
    echo "  direct download failed; retrying through gh release download" >&2
    ( cd "${DEST}" && gh release download "${VERSION}" --repo "${REPO}" \
        --pattern "${ASSET}" --clobber ) || true
  fi
  if [ ! -s "${DEST}/${ASSET}" ]; then
    echo "Could not download ${ASSET}." >&2
    echo "Check that release ${VERSION} of ${REPO} exists and is public, and that both" >&2
    echo "github.com and release-assets.githubusercontent.com are reachable." >&2
    exit 1
  fi
fi

echo "→ Fetching the publisher's SHA256SUMS"
fetch "${BASE_URL}/SHA256SUMS" "${DEST}/SHA256SUMS" || echo "  (SHA256SUMS unavailable)"

ACTUAL="$(sha256_of "${DEST}/${ASSET}")"

# 1. Verify against the publisher's own manifest.
PUBLISHED="$(awk -v asset="${ASSET}" '$2 == asset || $2 == "*"asset {print $1}' "${DEST}/SHA256SUMS" | head -n1)"
if [ -n "${PUBLISHED}" ] && [ "${PUBLISHED}" != "${ACTUAL}" ]; then
  echo "✗ SHA-256 does not match the release manifest for ${ASSET}" >&2
  rm -f "${DEST}/${ASSET}"
  exit 1
fi

# 2. Verify against the repository pin when one is committed. The pin is the
#    stronger check: it pins the artifact to this repository rather than to
#    whatever the release page served. Create it once, after verifying the
#    artifact through an out-of-band channel, with:
#        tools/fetch-ace-id-sdk.sh --pin
if [ -f "${PIN_FILE}" ]; then
  PINNED="$(tr -d '[:space:]' < "${PIN_FILE}")"
  if [ "${PINNED}" != "${ACTUAL}" ]; then
    echo "✗ SHA-256 does not match the repository pin in ${PIN_FILE}" >&2
    echo "  pinned:  ${PINNED}" >&2
    echo "  actual:  ${ACTUAL}" >&2
    rm -f "${DEST}/${ASSET}"
    exit 1
  fi
  echo "✓ ${ASSET} matches the repository pin"
else
  echo "! No repository pin at gradle/ace-id-sdk-${VERSION}.sha256 — verified against the" \
       "release manifest only. Run with --pin to record ${ACTUAL}."
fi

if [ "${1:-}" = "--pin" ]; then
  printf '%s\n' "${ACTUAL}" > "${PIN_FILE}"
  echo "✓ Wrote pin to ${PIN_FILE}"
fi

echo "✓ ${ASSET} ready in libs/ (sha256 ${ACTUAL})"
