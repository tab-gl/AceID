# Ace ID for Android — Architecture & Integration Assessment

Status: written before implementation, from the sources listed under **Evidence**.
Last reviewed: 2026-12-07.

## 1. What was inspected

| Source | Access | What it establishes |
| --- | --- | --- |
| [`tab-gl/aid-sdk`](https://github.com/tab-gl/aid-sdk) (public) | full source, release artifacts, docs | The official Android SDK (`tab.aid.sdk`, artifact `cc.ace-base:ace-id-android`, v0.2.7). This is the supported mobile integration path: OIDC Authorization Code + PKCE, Custom Tab handoff, Keystore-encrypted session storage, JWT verification, refresh coordination, optional biometric unlock. |
| [`tab-gl/ace-docs`](https://github.com/tab-gl/ace-docs) (public) | full source + built site | The published product guide for Ace ID: features, issuer, scopes, terminology, session/security model. Also the Ace Base design tokens (`docs/.vitepress/theme/styles/tokens.css`, `typography.css`). |
| `identity.ace-base.cc` (the Ace ID product) | visual + behavioural reference | Tokens (`public/css/tokens.css` values, recorded in `docs/design-system.md`), Figtree + Instrument Serif pairing, the square/hairline surface system, and the sign-in flow. Read live; the `aceyash-dev/ace-id` source repo is private, so its rendered CSS is the reference. |
| [`tab-gl/aid-cli`](https://github.com/tab-gl/aid-cli) (public) | full source + docs | A first-party bearer-token client of the identity backend. Establishes the non-OIDC account API as the CLI sees it: `GET /me`, `GET /apps`, `POST /apps`, `GET/PATCH/DELETE /apps/{id}`, `GET/POST/DELETE /clients`, base URL = issuer, `Authorization: Bearer <token>`, `Accept: application/json`. The `/me` and `/apps` paths are the legacy `/api/account` namespace; the native contract in `docs/backend-integration.md` supersedes them for this app. Also documents discovery, `/health/*`, refresh and error semantics. |
| Ace ID backend | **not accessible** (private) | Treated as opaque and authoritative. No endpoint, schema or behaviour in this app is invented; every call traces to one of the contracts above. |
| Ace ID web frontend (`aceyash-dev/ace-id`) | **source not accessible** — HTTP 403 for the configured identity (private repo) | The rendered product at `https://identity.ace-base.cc` was read instead, in full for the sign-in surface. Its inline CSS establishes the design system: paper/ink palette, `border-radius: 0`, 1px `--ace-line` borders, hard offset shadows, Figtree UI + Instrument Serif display type, and the Ace ID icon pack. Recorded token-by-token in `docs/design-system.md`, which is now the contract the Android module is tested against. |
| Live issuer `identity.ace-base.cc` | discovery **readable**, token/session endpoints **not exercised here** | `/.well-known/openid-configuration` was fetched and every endpoint it advertises is recorded in `docs/backend-integration.md`; the app nevertheless discovers endpoints at runtime rather than hard-coding them. Interactive flows (login, consent, token exchange) require a real browser and device, so they are covered by instrumented tests that run against the issuer, not by the unit suite. |

## 2. Identity and authentication model (verified)

- **Issuer:** `https://identity.ace-base.cc` (default in `aid-cli/src/config/mod.rs` and every SDK sample).
- **Protocol:** OpenID Connect on OAuth 2.0, **Authorization Code + PKCE (S256)**, public client (no client secret).
- **Discovery:** `/.well-known/openid-configuration`; the SDK requires the document to advertise `S256` when `code_challenge_methods_supported` is present, and requires `refresh_token` in `grant_types_supported` before refreshing.
- **Scopes:** `openid profile email` (identity profile); `offline_access` is used by the CLI to receive a refresh token.
- **Tokens:** access token (Bearer), ID token (RS256/384/512, verified against cached JWKS, `sub` must match UserInfo `sub`), refresh token (rotating; refresh is serialised by a mutex so a rotated token is never submitted twice).
- **Session storage:** AES-256-GCM in `SharedPreferences`, key in the Android Keystore, scoped per `issuer|clientId`. Session, in-flight authorization transaction and cached profile live there. This app does **not** keep a second token store.
- **States:** `Authenticated`, `Unauthenticated`, `Expired`, `RefreshFailed` — deliberately distinct, and the app renders each differently.
- **Redirect:** custom scheme (`<applicationId>:/oauth/callback`, per SDK validation: scheme required, no fragment, HTTPS requires a host) delivered to the single Activity via `onNewIntent`/`onCreate`.

### Account API contracts used by this app

Every endpoint below is taken from a first-party client (CLI or AIDC), with base URL = issuer and `Authorization: Bearer <access token>`:

| Call | Evidence | Response used |
| --- | --- | --- |
| `GET /me` | `aid-cli/src/cli/commands/whoami.rs` | account object: `sub`, `name`, `email`, `preferred_username`, `picture`. **Legacy namespace** — the server rewrites it to `/api/me`, which the app calls |
| `GET /apps` | `aid-cli/src/cli/commands/apps.rs` (`expect_object_array`) | **superseded** — the CLI's own listing; the native contract is `GET /api/me/connected-apps`, see `docs/backend-integration.md` |
| `GET /health/live`, `GET /health/ready`, `GET /api/health` | `ace-docs` → `docs/projects/ace-id.md` | public service-status signals |
| `GET /api/me/logs` | `docs/backend-integration.md`, `identity.ace-base.cc/llms.txt` | the account activity log; native clients use keyset cursor paging (`limit` + `page` + `cursor`, the cursor returned verbatim), the public product page describes offset filters, and the native contract governs. Sensitive metadata is stripped server-side and the response schema is undocumented |
| `POST <revocation_endpoint>` | `revocation_endpoint` in OIDC discovery (RFC 7009) | best-effort refresh-token revocation at sign-out; skipped when discovery does not advertise it |

Read surfaces are separate from account-management actions. The app reads account claims, connected-app grants, device records (`/api/me/devices`), and activity; it deliberately offers no passkey/TOTP management, device or session revocation, grant revocation (the documented destructive call requires a recently authenticated token), activity mutation, profile editing, freeze, or delete. Where the service owns those actions, the app links to its browser experience rather than inventing controls. The contract and step-up requirements are recorded in `docs/backend-integration.md`.

## 3. Android architecture

Four Gradle modules, one direction of dependency (`app → data → domain`, `app → designsystem`):

```
:domain        pure Kotlin/JVM — models, repository interfaces, use cases, typed failures.
:data          Android library — Retrofit API + DTOs, Ace ID SDK session gateway,
               DataStore preferences, repository implementations, error mapping.
:designsystem  Android library — Ace ID tokens, theme, shapes, typography, icons,
               reusable components. No business logic, no network.
:app           Compose UI, Navigation Compose, ViewModels, manual composition root.
```

- **UI/domain/data separation:** ViewModels depend on `domain` interfaces only. `:data` implements them; nothing in `:app` imports Retrofit or the SDK facade except the composition root.
- **DI:** a hand-written `AppContainer` (constructor injection everywhere, one place that wires concrete types). Justification: one app graph, no annotation processing, no build-time codegen, trivially substitutable in tests. Adding Hilt here would be ceremony, not clarity.
- **Concurrency:** suspend functions on `Dispatchers.IO` (delegated to the SDK for auth), `StateFlow` for UI state, `SupervisorJob` scopes in ViewModels, collected with `repeatOnLifecycle`.
- **Session lifecycle edge case:** a Custom Tab handoff can be abandoned with Back, and in the pinned SDK that is not observable — the transaction stays valid for ten minutes, `hasPendingAuthorization()` keeps returning true, and `cancelLogin()` only nulls the in-memory callback without resuming the suspended `login()`. So the app bounds it instead: returning to the foreground after `SIGN_IN_PATIENCE_MILLIS` (two minutes) retires the attempt with a message and re-enables the button. Before this, the primary button stayed on "Waiting for Ace ID…" for the life of the process.
- **Uninstall is a sign-out:** the session is stored in the SDK's Keystore-backed store with no cloud backup (`allowBackup="false"`, plus explicit extraction rules for both cloud backup and device transfer). `hasFragileUserData="true"` keeps the app in the system's "are you sure?" path on uninstall, so a fingerprint-only session cannot be lost to a stray tap.
- **Claim cache (`domain/ClaimCache.kt`):** one process-wide store for the account projection, so a tab switch or a pull-to-refresh does not re-fetch what the SDK already returned. Reads coalesce: concurrent callers join a single in-flight fetch rather than each starting one. Entries live `120_000` ms; `me(fresh = true)` and `refreshProfile()` bypass freshness but still join an in-flight request. Failures are never cached. Session restore seeds it with `putIfAbsent` (the SDK's stored projection can lag a refresh that already landed), and a sign-in that returns a different subject replaces it atomically, because the browser has its own session and the person who comes back need not be the one who was cached. `invalidate()` synchronously clears and detaches in-flight work, then emits; the original caller can finish, but its old generation cannot repopulate the cache. Account replacement cancels the previous fetch without letting its cleanup erase the new entry. Both operations are called at session boundaries — a cache that outlives the session it describes is how one account's name appears under another's.
- **Name projection matches the cross-platform SDK:** `name`, else `given_name middle_name family_name`; username from `preferred_username`, `username`, then `nickname`. The rule lives in `domain/ProfileProjector.kt` so UserInfo, `/me` and the cached profile cannot disagree, and it mirrors `src/core/claims.ts` in the JS SDK rather than inventing a house style.
- **Wire tolerance for activity:** `/api/me/logs` has no published schema, so the response is accepted either as a bare array or as an object carrying `logs`/`items`/`data`/`results`/`entries`. Paging is the native contract's keyset cursor: `next_cursor` (or its camelCase form) is sent back verbatim with the `page` number it belongs to, and its absence ends the log. The page number is clamped to the documented depth of 500. The page size is clamped to the documented maximum of 100 before the request, so a server-clamped page cannot be mistaken for exhaustion.
- **Navigation:** Navigation Compose, four primary destinations (Home, Identity, Security, Applications) plus two sub-screens reached from Home, never from the bar: Settings (device preferences) and Activity (`GET /api/me/logs`). Typed routes as constants, callback deep link handled at the Activity level and forwarded once to the ViewModel.
- **Edge-to-edge:** `enableEdgeToEdge()`, `WindowInsets` consumed per screen; no manual status-bar colour hacks.
- **Theme:** `isSystemInDarkTheme()` by default, overridable to Light/Dark in Settings (persisted with DataStore), plus biometric app-lock and reduced-motion respects.

## 4. Security posture

- Tokens: only in the SDK's Keystore-encrypted store. Never in DataStore, never in logs, never in Compose state that outlives the screen.
- `FLAG_SECURE` on the identity/security surfaces (screenshot + recents protection) for sensitive account data.
- HTTPS-only: `networkSecurityConfig` with `cleartextTrafficPermitted="false"`; no certificate pinning (documented trade-off: the issuer controls rotation; pinning without an owned pin set causes outages).
- No secrets in the APK: the OIDC client id is public by definition; there is no client secret, service-role key or privileged API key anywhere in source or resources.
- Sign-out: SDK `signOut()` (session, transaction and cached profile) + best-effort RFC 7009 revocation + clearing local caches. If the provider rejects the refresh token the SDK drops the session and the app returns to sign-in.
- Safe errors: status-mapped, user-facing messages; server bodies are not surfaced for 5xx (they can leak internals), 4xx messages are shown as written for developers.
- Environment configuration lives in `gradle.properties`/`local.properties` and `BuildConfig`, not in code.

## 5. Verification plan

| Check | Where |
| --- | --- |
| Domain use-case unit tests | `:domain` `src/test` |
| API contract + error mapping tests against `MockWebServer` | `:data` `src/test` |
| Session gateway mapping, sign-out/revocation behaviour | `:data` `src/test` |
| ViewModel tests (loading/success/error/retry, auth states) | `:app` `src/test` |
| Compose UI tests (design system + screens, accessibility descriptions) | `:designsystem`, `:app` via Robolectric |
| Authentication-flow tests (pending callback, expired session, refresh failure, sign-out) | `:app` |
| Lint + build | `./gradlew :app:lintDebug :data:lintDebug :designsystem:lintDebug :domain:lint assembleDebug assembleRelease` (CI; `:domain` needs `com.android.lint` to be analyzed at all) |
| Live issuer integration | `:data` `LiveIssuerTest`, opt-in with `ACE_ID_LIVE_TESTS=1`; the CI job fails on a skip rather than passing |

What runs where — and the checks that still need a device — is in `docs/build.md` § Verification, with the exact commands.
