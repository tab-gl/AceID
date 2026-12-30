# Ace ID for Android

The native Android application for **Ace ID**, The Ace Base identity service. It
signs people in with the existing Ace ID backend over OpenID Connect
(Authorization Code + PKCE) using the official Ace ID Android SDK, and shows the
account surfaces the backend actually exposes.

Kotlin · Jetpack Compose · Material 3 Expressive (monochrome Ace ID palette) ·
Liquid glass surfaces (Kyant0/AndroidLiquidGlass) · Navigation Compose ·
Coroutines/Flow · Retrofit + Kotlin Serialization · DataStore · Android Keystore
(via the SDK).

---

## What it does

| Surface | Source of truth | Behaviour |
| --- | --- | --- |
| Sign-in / sign-out | Ace ID SDK (`tab.aid.sdk`), OIDC Authorization Code + PKCE | Custom Tab handoff, encrypted session in the Keystore, silent refresh, best-effort RFC 7009 revocation on sign-out. The page's three social providers open the identity login they belong to |
| Overview | `GET /api/me`, `GET /api/me/connected-apps`, `/health/live`, `/health/ready`, `/api/health` | Account, service health and connected applications in one editorial dashboard |
| Profile | OIDC UserInfo (verified by the SDK), `GET /api/me` | The claim set the session was issued for |
| Security | Session state, `GET /api/me/devices`, public health probes | Verifiable signals only, the account's devices with last-seen and the server's own flags, **Sign in again** (a fresh factor assertion in the browser) and a link to the account surface; factors themselves, and device revocation, are still managed by the service |
| Applications | `GET /api/me/connected-apps` | Grants this account allowed: client, scopes, expiry, with copyable client and grant ids |
| Activity | `GET /api/me/logs` | The sign-in/security log, newest first, paged by the server's own cursor and page number; sensitive metadata is stripped by the service, and search/export links to the web page that has them |
| Settings | Per-device preferences | Theme, haptics, biometric app lock, environment inspection, and links to the documented privacy, terms and delete-my-ID pages |

What it deliberately **does not** do: fake passkey/TOTP/device management,
invent endpoints or URLs the product does not serve, duplicate the backend's
business logic, keep a second token store, or embed a WebView of the web app.

## Design

The app runs on **Material 3 Expressive** — Google's official `androidx.compose.material3`
package (`MaterialExpressiveTheme`, the expressive motion scheme, the rounded shape
scale, `ShortNavigationBar`, `LoadingIndicator`, `SegmentedButton`) — in Ace ID's
monochrome paper-and-ink palette: Geist Pixel for UI with CS Asena Pixel for display
headings, the Solar Icon Set (linear and bold cuts), and floating surfaces (the navigation bar, the
Settings affordance) made of liquid glass with Kyant0/AndroidLiquidGlass. Every value is
traced to its source in **[docs/design-system.md](docs/design-system.md)**, and the
static lane fails the build if the system drifts.

## Quick start

```bash
# 1. JDK 17 and the Android SDK (compileSdk 36, minSdk 26) are required.
# 2. Fetch and verify the Ace ID SDK AAR.
./tools/fetch-ace-id-sdk.sh

# 3. Point the build at your registered public client id.
#    Create/see it in AIDC (https://console.ace-base.cc) for an application whose
#    redirect URI is tab.aid.app:/oauth/callback
echo "aceid.clientId=your-public-client-id" >> local.properties

# 4. Run the checks that need no JVM, then the build.
./tools/verify-build.sh --static
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Without a client id the app still builds and opens, and shows a clear
configuration state instead of attempting an authorization request it cannot
complete.

Full instructions, environment configuration, and the exact list of checks run in
CI are in **[docs/build.md](docs/build.md)**.

## Documentation

- **[docs/architecture.md](docs/architecture.md)** — reconnaissance findings,
  the verified API/authentication model, module boundaries and the security posture.
- **[docs/design-system.md](docs/design-system.md)** — every colour, typeface,
  shape, spacing and icon traced to its source file, plus the Android adaptations.
- **[docs/backend-integration.md](docs/backend-integration.md)** — endpoint by
  endpoint: contract, evidence, error handling, and what is intentionally absent.
- **[docs/localisation.md](docs/localisation.md)** — the five shipped locales, how the
  resource files are generated, what the translation checks do and do not prove, and the
  device checklist for a language pass.
- **[docs/oauth-lifecycle.md](docs/oauth-lifecycle.md)** — the authentication ledger:
  which OAuth guarantees the app verifies itself, which are delegated to the SDK, and the
  on-device checklist that has to close the rest.
- **[docs/build.md](docs/build.md)** — setup, configuration, testing, CI,
  verification record and troubleshooting.
- **[CHANGELOG.md](CHANGELOG.md)** — significant implementation decisions.

## Repository layout

```
app/            Compose UI, navigation, ViewModels, composition root
domain/         Pure Kotlin: models, repository interfaces, use cases, error mapping
data/           Retrofit account API, Ace ID SDK session gateway, DataStore
designsystem/   Ace ID tokens, theme, shapes, typography, icon pack, components
docs/           Architecture, design system, backend integration, build guide
tools/          SDK fetch/verify, static verification
gradle/         Version catalog + wrapper
```

## Licence and notices

Application code is part of The Ace Base's Ace ID product. Bundled third-party
assets keep their own licences — see
[designsystem/src/main/assets/font-licences/FIGTREE-OFL.txt]
(designsystem/src/main/assets/font-licences/FIGTREE-OFL.txt)
(Geist Pixel — SIL OFL 1.1 — and the CS Asena Pixel demo cut) and
[docs/design-system.md § Icon licence](docs/design-system.md#icon-licence)
(Ace ID icon pack — first-party artwork).
