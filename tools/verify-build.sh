#!/usr/bin/env bash
# Pre-flight checks for a change to this repository.
#
# Runs the checks that need no JVM, so it works on a bare checkout, then hands over to
# Gradle for the checks that do. CI runs the static part before Gradle.
#
# Usage:
#   tools/verify-build.sh            # structural checks + gradle test/lint/build
#   tools/verify-build.sh --static   # structural checks only
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "${ROOT}"
fail=0

report() { printf '%-58s %s\n' "$1" "$2"; }

# 1. The SDK artifact must be present (and match its pin) before Gradle can resolve it.
if ls libs/ace-id-sdk-android-*.aar >/dev/null 2>&1; then
  report "Ace ID SDK AAR present" "ok"
else
  report "Ace ID SDK AAR present" "MISSING (run tools/fetch-ace-id-sdk.sh)"
fi

# 2. Every drawable referenced by AceSymbols must exist.
missing=""
for name in $(grep -oE 'R\.drawable\.[a-z_]+' designsystem/src/main/kotlin/tab/aid/design/AceSymbol.kt \
              | sed 's/R\.drawable\.//' | sort -u); do
  [ -f "designsystem/src/main/res/drawable/${name}.xml" ] || missing="${missing} ${name}"
done
if [ -z "${missing}" ]; then
  report "Icon drawables referenced by AceSymbols" "ok"
else
  report "Icon drawables referenced by AceSymbols" "MISSING:${missing}"
  fail=1
fi

# 3. The icon pack must be tintable and every glyph must define a paint colour,
#    otherwise a vector renders black in dark mode.
untintable=0
for f in designsystem/src/main/res/drawable/ic_ace_*.xml; do
  grep -qE '(fillColor|strokeColor)="\?attr/currentColor"' "$f" || untintable=$((untintable+1))
done
if [ "${untintable}" -eq 0 ]; then
  report "Icon pack bound to currentColor" "ok"
else
  report "Icon pack bound to currentColor" "${untintable} glyph(s) use a fixed colour"
  fail=1
fi

# 4. Fonts required by AceType must exist (the product's own faces: Geist Pixel and the
#    CS Asena Pixel demo cut).
missing=""
for file in geist_pixel.ttf cs_asena_pixel.otf; do
  [ -f "designsystem/src/main/res/font/${file}" ] || missing="${missing} ${file}"
done
if [ -z "${missing}" ]; then
  report "Brand font binaries" "ok"
else
  report "Brand font binaries" "MISSING:${missing}"
  fail=1
fi

# 5. Fonts must be real binaries whose internal names and weights match the slots the
#    Kotlin registers them in, and must ship with their OFL licences.
if python3 tools/check-fonts.py >/dev/null 2>&1; then
  report "Font binaries, names and licences" "ok"
else
  report "Font binaries, names and licences" "FAILED (run tools/check-fonts.py)"
  fail=1
fi

# 6. The design system must stay square and free of Material icon substitutes.
#    --ace-radius is 0 in the product, and the product ships its own glyphs.
violations=$(grep -rn "Icons\.\(Default\|Filled\|Outlined\|Rounded\|Sharp\|TwoTone\)" \
               --include='*.kt' app designsystem 2>/dev/null || true)
if [ -z "${violations}" ]; then
  report "No Material icon substitutions" "ok"
else
  report "No Material icon substitutions" "FOUND"
  echo "${violations}" >&2
  fail=1
fi

# 6b. Geometry is the Material 3 Expressive shape scale in
#     designsystem/src/main/kotlin/tab/aid/design/AceShape.kt. A screen that writes its
#     own radius is a design-system regression, so the scale is the only place a rounded
#     shape may be written.
rounded=$(grep -rn "RoundedCornerShape(" --include='*.kt' app 2>/dev/null \
            | grep -vE ':\s*\*' || true)
if [ -z "${rounded}" ]; then
  report "Shape scale (no radii outside :designsystem)" "ok"
else
  report "Shape scale (no radii outside :designsystem)" "FOUND"
  echo "${rounded}" >&2
  fail=1
fi

# 6c. The theme must be the official Material 3 Expressive theme (MaterialExpressiveTheme,
#     with its motion scheme and shape slots), not a hand-rolled MaterialTheme call.
if grep -q "MaterialExpressiveTheme(" designsystem/src/main/kotlin/tab/aid/design/AceTheme.kt; then
  report "Material 3 Expressive theme" "ok"
else
  report "Material 3 Expressive theme" "MISSING"
  fail=1
fi

# 7. Kotlin-level structure: balanced syntax, design-system imports that resolve,
#    named arguments that match the callee, no inline fully-qualified design refs.
#    This is the compiler substitute for a JVM-less run; see tools/check-kotlin.py.
if python3 tools/check-kotlin.py >/tmp/check-kotlin.log 2>&1; then
  report "Kotlin structure, imports, call sites" "ok"
else
  report "Kotlin structure, imports, call sites" "FAILED (tools/check-kotlin.py)"
  sed 's/^/    /' /tmp/check-kotlin.log >&2
  fail=1
fi

# 7b. Release minification: R8 keeps what reflection needs, where it is declared, and
#     never logs a body. Minified builds are the ones nobody runs by hand.
if python3 tools/check-release-config.py >/tmp/check-release.log 2>&1; then
  report "Release rules and activity paging" "ok"
else
  report "Release rules and activity paging" "FAILED (tools/check-release-config.py)"
  sed 's/^/    /' /tmp/check-release.log >&2
  fail=1
fi

# 7b2. Performance checklist 08: every catalog entry is referenced by a module.
if python3 tools/check-unused-dependencies.py >/tmp/check-unused-deps.log 2>&1; then
  report "Unused dependency catalog entries" "ok"
else
  report "Unused dependency catalog entries" "FAILED (tools/check-unused-dependencies.py)"
  sed 's/^/    /' /tmp/check-unused-deps.log >&2
  fail=1
fi

# 7c. Translations: every locale has every string, placeholders match by type and position,
#     and every plural carries the forms its language requires. A missing translation falls
#     back to English silently; a mistyped placeholder crashes only in that locale, on a device.
if python3 tools/check-translations.py >/tmp/check-translations.log 2>&1; then
  report "Translations complete and well formed" "ok"
else
  report "Translations complete and well formed" "FAILED (tools/check-translations.py)"
  sed 's/^/    /' /tmp/check-translations.log >&2
  fail=1
fi

# 7b. Copy that reaches a user must come from resources, or it is English on all six
#     locales. check-translations.py only compares keys, so a sentence hardcoded in a
#     composable is invisible to it — that is how the offline banner shipped untranslated.
if python3 tools/check-user-facing-copy.py >/tmp/check-copy.log 2>&1; then
  report "User-facing copy comes from resources" "ok"
else
  report "User-facing copy comes from resources" "FAILED (tools/check-user-facing-copy.py)"
  sed 's/^/    /' /tmp/check-copy.log >&2
  fail=1
fi

# 7d. Resource XML must parse, and must declare each style/string once. A stale edit that
#     nests a <style> inside its predecessor costs a full Gradle run to discover, and a
#     silently-overriding duplicate style loses items while still building.
if python3 tools/check-resources.py >/tmp/check-resources.log 2>&1; then
  report "Resource XML well formed" "ok"
else
  report "Resource XML well formed" "FAILED (tools/check-resources.py)"
  sed 's/^/    /' /tmp/check-resources.log >&2
  fail=1
fi

# 8. Secrets must not appear in committed configuration.
if grep -rInE "(client_secret|service_role|SUPABASE_SERVICE|sk_live_|BEGIN [A-Z ]*PRIVATE KEY)" \
     --include='*.gradle.kts' --include='*.properties' --include='*.xml' --include='*.kt' \
     app data domain designsystem gradle.properties 2>/dev/null | grep -q .; then
  report "Secret scan" "FOUND a secret-like value"
  fail=1
else
  report "Secret scan" "ok"
fi

# 9. Release networking must stay HTTPS-only.
if grep -q 'cleartextTrafficPermitted="false"' app/src/main/res/xml/network_security_config.xml; then
  report "Release network security config" "ok"
else
  report "Release network security config" "cleartext not disabled"
  fail=1
fi

if [ "${1:-}" = "--static" ]; then
  exit "${fail}"
fi

if [ "${fail}" -ne 0 ]; then
  echo
  echo "Static checks failed; fix them before running Gradle." >&2
  exit 1
fi

echo
echo "→ Running Gradle verification"
./gradlew --no-daemon testDebugUnitTest \
  :app:lintDebug :data:lintDebug :designsystem:lintDebug :domain:lint \
  assembleDebug
