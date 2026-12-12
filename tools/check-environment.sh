#!/usr/bin/env bash
# What this environment can and cannot prove.
#
# A static lane is only honest if it says what it did not test. This script exists because
# "the sandbox has no JDK" is a claim a reviewer is right not to take on faith: run this and
# see the probes for yourself. It always exits 0 — it reports, it does not gate.
#
# Usage: ./tools/check-environment.sh

set -uo pipefail
cd "$(dirname "$0")/.." || exit 1

echo "== Local toolchain =="
for tool in java javac kotlinc gradle adb; do
  if command -v "$tool" >/dev/null 2>&1; then
    printf '  %-8s %s\n' "$tool" "$(command -v "$tool")"
  else
    printf '  %-8s MISSING\n' "$tool"
  fi
done
printf '  %-8s %s\n' "ANDROID_HOME" "${ANDROID_HOME:-unset}"
printf '  %-8s %s\n' "ANDROID_SDK_ROOT" "${ANDROID_SDK_ROOT:-unset}"

echo
echo "== SDK artifact =="
SDK_JAR=$(ls libs/*.aar libs/*.jar 2>/dev/null | head -1 || true)
if [ -n "$SDK_JAR" ]; then
  echo "  present: $SDK_JAR"
else
  echo "  MISSING (tools/fetch-ace-id-sdk.sh); nothing in this checkout compiles against tab.aid.sdk"
fi

echo
echo "== Network reachability (a Gradle build needs all of these) =="
for host in repo.maven.apache.org dl.google.com plugins.gradle.org services.gradle.org release-assets.githubusercontent.com; do
  code=$(curl -s -o /dev/null -w '%{http_code}' --max-time 6 "https://${host}/" 2>/dev/null)
  code=${code:-000}
  if [ "$code" = "000" ]; then
    printf '  %-40s UNREACHABLE\n' "$host"
  else
    printf '  %-40s HTTP %s\n' "$host" "$code"
  fi
done

echo
echo "== Deployed client registration (what the APK cannot prove) =="
# The APK knows the client id it was built with; it cannot know whether the server has that
# client registered with the redirect URI it uses. That is a deployment fact, so it is
# checked against the service rather than asserted in a comment.
ISSUER=$(grep -E '^aceid\.issuer=' gradle.properties | cut -d= -f2- | tr -d '[:space:]')
CLIENT_ID=$(grep -E '^aceid\.clientId=' gradle.properties | cut -d= -f2- | tr -d '[:space:]')
echo "  configured client id: ${CLIENT_ID:-<none>}"
echo "  configured issuer:    ${ISSUER:-<none>}"
if [ -z "$ISSUER" ]; then
  echo "  SKIPPED: no issuer configured"
else
  discovery=$(curl -sS --max-time 10 "${ISSUER}/.well-known/openid-configuration" 2>/dev/null || true)
  if [ -z "$discovery" ]; then
    echo "  UNREACHABLE: ${ISSUER} did not answer discovery from this environment"
    echo "  -> the deployed registration of '${CLIENT_ID}' with redirect"
    echo "     'tab.aid.app:/oauth/callback' must be confirmed against the server, or by"
    echo "     completing one sign-in from a device build. Neither can happen here."
  else
    # A conforming provider may publish the clients it supports; if it does not, say so
    # rather than pretending the absence means the client is unregistered.
    if printf '%s' "$discovery" | grep -q "$CLIENT_ID"; then
      echo "  discovery mentions ${CLIENT_ID}"
    else
      echo "  discovery does not enumerate clients; registration is not provable from here"
    fi
    echo "  issuer answered discovery: reachable"
  fi
fi

echo
echo "== Consequence =="
echo "  Without a JDK and without the artifact/Dependency hosts, ./gradlew cannot resolve a"
echo "  single dependency. Kotlin compilation, unit tests, lint and APK assembly are therefore"
echo "  not proven here — they are proven by .github/workflows/android.yml, which installs"
echo "  JDK 17, fetches the SDK, and runs testDebugUnitTest, lintDebug and both assembles."
echo "  What this lane does prove is listed in docs/build.md under 'What this sandbox could not do'."
exit 0
