# Backend integration

The Ace ID backend is authoritative. This document lists **every** network call
the app makes, the contract it relies on, and the calls that were deliberately
not implemented because no public contract exists.

> **Verified against `aceyash-dev/ace-id` on 2026-12-23.** The wire shapes below for
> `/api/me/logs` and `/api/me/devices` were corrected on that date to match the service
> source (`src/server.js`, `src/trusted-devices.js`) — the previous text described the
> doc the DTOs were written from, which had drifted from the server. The captured
> fixtures in `data/src/test/resources/contract/` are the contract of record for tests.

## Authentication: OpenID Connect, Authorization Code + PKCE

| Item | Value | Evidence |
| --- | --- | --- |
| Issuer (default) | `https://identity.ace-base.cc` | `aid-cli/src/config/mod.rs` `DEFAULT_ISSUER`; every SDK sample |
| Discovery | `GET <issuer>/.well-known/openid-configuration` | Ace ID product guide; SDK `OidcDiscovery` |
| Client type | Public (no secret), PKCE `S256` | SDK `createAuthorizationRequest` requires `S256` when advertised |
| Scopes | `openid profile email offline_access` | The guide's common scopes; `offline_access` per the CLI's authorize URL |
| Redirect | `tab.aid.app:/oauth/callback` (debug: `tab.aid.app.debug:/oauth/callback`) | SDK `validateRedirectUri` rules; SDK example |
| Browser handoff | Chrome Custom Tabs, falls back to a browser intent | SDK `startAuthorization` |
| Token exchange | `POST <token_endpoint>`, `grant_type=authorization_code` | SDK `AidTokenClient` |
| Refresh | `POST <token_endpoint>`, `grant_type=refresh_token` | SDK `AidTokenClient`, serialised by one mutex |
| ID token | Verified against JWKS (RS256/384/512), `aud`/`azp`/`iat` checked | SDK `AidJwtVerifier` |
| Session storage | AES-256-GCM in `SharedPreferences`, key in Android Keystore | SDK `AidSecureStorage` |
| Revocation | `POST <revocation_endpoint token=…&token_type_hint=refresh_token>` | RFC 7009; endpoint from discovery |
| Sign-out | SDK `signOut()` clears session, transaction and cached profile | SDK `AceID.signOut` |

The app does **not** implement any of this itself: it configures the official
SDK, forwards the redirect from the Activity, and maps the SDK's four session
states onto UI states. That is the smallest correct integration and the only one
that stays compatible when the SDK changes.

### SDK surface, verified against source

Every SDK member this app calls was checked against the pinned tag — `0.2.8`, the
version named in `gradle/libs.versions.toml` and fetched by
`tools/fetch-ace-id-sdk.sh` — at `android/library/src/main/java/tab/aid/sdk/`,
rather than against memory of its documentation, because the app ships against
the AAR and a wrong signature is a compile error, not a runtime surprise. The same
check against `main` shows identical signatures for every member listed here, so
the app is not written against an unreleased API:

| Member | Signature as the SDK declares it |
| --- | --- |
| `AceID` | `(issuer, clientId, redirectUri, scope, discoveryCacheTtlMs, accountCacheTtlMs, tokenLeewaySeconds, networkPolicy)`; validates client id and redirect in `init` |
| `restoreSession` | `suspend fun restoreSession(context): AidSessionState` |
| `sessionState` | `val sessionState: StateFlow<AidSessionState>` with `Unauthenticated`, `Authenticated(account)`, `Expired`, `RefreshFailed(error)` |
| `login` | `suspend fun login(context, options: AidAuthorizationOptions): AidSession`; `AidSession(tokens, user)`, `AidUser(subject, claims)` |
| `handleCallbackAsync` | `suspend fun handleCallbackAsync(context, callbackUri: Uri): AidSession` |
| `getProfile` / `getAccount` | `suspend fun …(context, cache: Boolean = true): AidUser?` |
| `getValidAccessTokenAsync` | `suspend fun …(context): String?` |
| `hasPendingAuthorization` / `cancelLogin` / `signOut` | `(context)` / `()` / `(context)`; the first reads the persisted transaction, the second only the in-memory callback |
| `AidBiometricUnlock` | `isSupported(activity)`, `suspend unlock(activity, AidBiometricOptions): AidBiometricResult` |

Three consequences are encoded in the app because of how the SDK behaves, not because
of how it is documented: `AceID` validates in its constructor, so it is built lazily
and its construction failure is caught where a screen can report it; `getProfile(cache
= true)` is served from an SDK-side account cache (30 s by default), which is why the
app passes `cache = false` when it means "re-read"; and an abandoned Custom Tab handoff
cannot be detected at all — `cancelLogin()` does not resume the suspended `login()` and
the transaction survives for `DEFAULT_TRANSACTION_TTL_MS` — so the app puts a two-minute
deadline on the wait instead of claiming to know. See `docs/architecture.md`.

### Session states and what the UI does

| SDK state | Domain state | UI |
| --- | --- | --- |
| `Unauthenticated` | `SignedOut` | Sign-in screen |
| `Authenticated(user)` | `SignedIn(account)` | App shell |
| `Expired` | `NeedsRefresh` | `AppViewModel` attempts a profile refresh; success → `SignedIn`, `invalid_grant` → `SignedOut`, transport failure → stay (banner) |
| `RefreshFailed(error)` | `RefreshFailed` | Same recovery path; the session is *not* discarded for transient errors |

Preserving that distinction is the difference between a temporary outage and a
real sign-out: the app never treats "the issuer is unreachable" as "you are
logged out".

### When the API — not the SDK — ends the session

The account API is the other place a session can end: a `401` from `GET /api/me` or
`GET /api/me/connected-apps` means the bearer token was rejected even though the SDK still holds
it. Findings and behaviour:

- Every ViewModel maps that `401` to `AceFailure.SessionExpired`, not to a
  generic error, and never retries it (`AceAccountRepository.execute` only retries
  transport failures, `5xx`, `429` and `408`).
- Overview and Applications surface it as `state.sessionEnded`; the shell
  responds by calling `AppViewModel.signOutLocally()`, which clears the SDK's
  stored session and returns to sign-in without a second network round trip
  (the token is already dead, so revoking it would be pointless).
- Overview also shows a notice first, so the return to sign-in is explained
  rather than sudden.
- Security shows the failure inline and keeps the shell open: a rejected token
  is still visible as a degraded session there, and the user can sign out
  deliberately. Profile does the same — the claim set is the thing they came to
  inspect, and it stays readable from the session that is still loaded."

## Account API (bearer token, base URL = issuer)

The `main` branch of this repository carries `docs/backend-integration.md`, written
against the backend for native clients. It is the contract this app follows. Where an
earlier web-style reading of the API (the `/me` and `/apps` paths, offset paging)
disagreed with it, the guide wins: those paths are the legacy `/api/account` namespace,
which the server rewrites for old clients only, and the guide says new Android code must
not depend on it.

| Call | Contract | Where it is used |
| --- | --- | --- |
| `GET /api/me` | Account object; `sub`, `name`, `preferred_username`/`username`, `email`, `email_verified`, `picture`, `zoneinfo`, `locale`. Unknown fields ignored. | Overview, Profile, Security |
| `GET /api/me/connected-apps` | `{ "connectedApps": [...] }`, each entry `grantId`, `clientId`, `clientName`, `clientUri`, `scopes`, `expiresAt`. These are **grants**, not registrations: an entry can be revoked, and its id is per-grant. | Overview, Applications |
| `GET /api/me/devices` | `{ "devices": [...] }`. Each entry uses **snake_case** keys the app maps onto its model: `device_id`, `session_name`, `ip_address`, `user_agent`, `created_at`, `last_seen_at`, `expires_at`, `current`, `trusted`, `trusted_label`, `trustable`, `trusted_at`, `trusted_expires_at`. The camelCase names are tolerated as aliases. A device is identified by `device_id` and shown by `session_name`; a missing `last_seen_at` renders as "not seen recently". | Security |
| `GET /api/me/logs` | Activity log, newest first, **keyset cursor** pagination. The response envelope uses the key **`log`** (not `logs`) for the rows, alongside `total`, `limit`, `page`, `has_more`, `next_cursor`. Query `limit` (default 25, maximum 100), `page` (default 0, depth capped at 500) and `cursor` (opaque, returned verbatim as `nextCursor`). Each row: `id`, `category`, `event_type`, `name`, `icon`, `ip_address`, `browser`, `os`, `device_type`, `location`, `description`, `metadata` (object), `created_at`. The app derives the title from `name` and the detail from `description`; the camelCase aliases (`action`/`event`/`type`/`title`/`detail`) are tolerated for older shapes. The server strips sensitive metadata before returning a row. | Activity |
| `GET /health/live`, `GET /health/ready` | Liveness and readiness; status code only. Public. | Overview, Security |
| `GET /api/health` | Application health object (`ok`). Public. | Overview, Security |

### Sign in with a code (device authorization grant, RFC 8628)

The `aid-app` client's `grant_types` in `aceid_clients` includes
`urn:ietf:params:oauth:grant-type:device_code` (added 2027-01-01). Without it the
provider's `POST /device/auth` answers `unauthorized_client`. The SDK does the exchange:
`AceID.requestDeviceAuthorization(context)` → `POST /device/auth` (`device_code`,
`user_code`, `verification_uri`, `verification_uri_complete`, `expires_in`, `interval`),
then `AceID.pollDeviceToken(context, authorization)` → `POST /token` with
`grant_type=urn:ietf:params:oauth:grant-type:device_code` until `access_token` arrives;
`authorization_pending` is the normal wait, `slow_down` adds five seconds to the interval,
`access_denied` and `expired_token` end the flow. The provider also offers GitHub-style
mobile verification: the code entered on the web page can be approved from the signed-in
app with a number match (the same approval the QR sign-in uses).

Headers: `Authorization: Bearer <access token>`, `Accept: application/json`,
`Cache-Control: no-store`. The token comes from the SDK's `getValidAccessTokenAsync`,
so a refresh happens inside the call rather than in the app. Native requests send no
cookies and no `Origin`/`Sec-Fetch-Site`, because the guide asks native clients not to
look like browser requests and because identity is the bearer token alone. No request
carries a user id: the server resolves the account from the token and nothing else.

`DELETE /api/me/connected-apps/:grantId` exists, but revoking a grant is a destructive
account change and the guide requires such operations to use a token no more than eight
hours old. The app does not offer it yet, rather than offer it and fail the step-up.

### Error mapping

Implemented once in `domain/AceErrorMapper` and reused by both the account API
and the SDK gateway:

| Condition | Mapped failure | User copy |
| --- | --- | --- |
| 401 | `SessionExpired` | "Your session has ended. Sign in to continue." |
| 403 | `NotPermitted` | "Your Ace ID does not have access to this." |
| 404 | `NotFound` | "We couldn't find that." |
| 408 / socket timeout | `Timeout` | "Ace ID took too long to respond. Try again." |
| 429 | `RateLimited` | "Too many requests. Wait a moment and try again." |
| 5xx | `ServerError` | "Ace ID is having trouble right now…" — **body never shown** |
| 4xx with `{"error": "…"}` | keep the message if it is ≤200 chars, single-line and URL-free | as written (developer-facing) |
| `UnknownHostException` / `ConnectException` | `Offline` | "You're offline. Check your connection…" |
| `SSLHandshakeException` / `SSLException` | `SecureConnection` | "We can't establish a secure connection to Ace ID. Check the time and date on this device and your network, then try again." |
| `ProtocolException` (bad HTTP framing) | `ServerError` | "Ace ID is having trouble right now…" |
| Unparseable JSON (`SerializationException`) | `ResponseRejected` | "Ace ID returned a response this app couldn't read." |
| Body over 512 KiB (`ResponseBodyTooLargeException`) | `ResponseRejected` | refused before parsing, matching the SDK's `DEFAULT_MAX_RESPONSE_BYTES` |

Retry policy: authenticated GETs only, two retries, 400 ms then 1200 ms, honouring
`Retry-After` up to 2 s, and **only** for 408, 425, 429 and 5xx except 501 and 505 — the
exact set the official SDK retries (`src/core/http.ts`, `isRetryableStatus`). A 4xx is a refusal that the same
request will receive again, and a dropped connection means the device has no usable
network — retrying either only delays the honest error by the length of the backoff.
Nothing else is retried; in particular the token exchange and refresh are **never**
retried (single-use code, rotating refresh token), which is the SDK's documented rule.

### Activity log mapping

The service contract for `GET /api/me/logs` is now published and captured in
`data/src/test/resources/contract/logs.json`. The client still tolerates older aliases,
but the authoritative shape is:

- the rows arrive under the envelope key **`log`** (not `logs`), with `total`, `limit`,
  `page`, `has_more` and `next_cursor`. `next_cursor` is the opaque cursor; its absence
  (or `has_more: false`) ends the log;
- each row carries `id`, `category`, `event_type`, `name`, `description`, `metadata`,
  `created_at` plus optional `icon`, `ip_address`, `browser`, `os`, `device_type`,
  `location`. The title is the row's `name`; the detail is its `description`. The
  server strips sensitive metadata before returning a row;
- every field is optional; a row with only a category still renders;
- timestamps accept RFC 3339, epoch seconds or epoch milliseconds, and an unparseable
  value becomes `null` — the row then says "Time not reported" instead of inventing one;
- a missing `id` is synthesised from the row's own position and content, so the list has
  stable keys without the client pretending the server sent an identifier;
- paging is keyset cursor: `nextCursor` is passed back byte for byte, and its absence ends
  the log. Nothing is derived from a page size, because the server may serve a different
  number of rows than requested and an offset reconstructed from that skips or repeats
  rows;
- the page number travels with the cursor and increments per page, because the contract
  documents a page depth cap — a cap that cannot be honoured by a client that never says
  which page it is on. The app stops at the documented depth (page 499, the last page
  under a cap of 500) rather than waiting for the server to refuse;
- the requested page size is clamped to the guide's maximum of 100 before the call, so a
  silently clamped response can never be mistaken for the end of the log;
- rows overlapping a later page are still de-duplicated by id.

The Activity screen prints one line saying the service removes sensitive metadata, so
the list never implies it is the complete audit record.

### Pages the app links to

Only paths the product documents are opened externally (`identity.ace-base.cc/llms.txt`):

| Intent | URL |
| --- | --- |
| Account / profile surface | `https://identity.ace-base.cc/me` |
| Activity (search, filters, export) | `https://identity.ace-base.cc/me/activity` |
| Privacy policy | `https://identity.ace-base.cc/privacy` |
| Terms of service | `https://identity.ace-base.cc/terms` |
| Delete my Ace ID | `https://identity.ace-base.cc/delete-my-id` |
| Create an Ace ID | `https://identity.ace-base.cc/register` |

There is **no** documented per-factor management page (`/id/security` and similar were
invented in an earlier pass and have been removed). The Security screen therefore links
to `/me`, and its own "Sign in again" action is what performs a fresh factor assertion.

## What "ID management" means on this client

Ace ID's identifiers and factors live on the identity service; the app is the
device-side half of that relationship. The split is deliberate and visible in the UI:

| Managed here (the app is authoritative) | Managed by the service (the app reads, links or re-authenticates) |
| --- | --- |
| The session: start, restore, refresh, re-authenticate, sign out | Passkeys, TOTP enrolment, recovery codes |
| Copying an identifier (subject, username, email, an application's client id) | The identifier values themselves |
| Theme, haptics, biometric app lock | Trusted devices and the session list |
| Which environment this build talks to (issuer, client id, redirect) | Consent grants for connected apps |
| Links out to the documented legal pages and to deletion | Completing deletion (browser flow with its own confirmation) |
| Reading the activity log | Profile editing, avatar, ID binds, freeze/delete |
| — | New-device approval (QR · matching number) |

Two behaviours are worth naming because they are easy to get wrong:

- **Re-authenticate is not "refresh".** A silent refresh reuses the stored grant; a
  fresh assertion of a factor has to happen in the browser. The Security screen's
  "Sign in again" therefore asks the SDK for a `login` prompt and replaces the
  session when it returns, and a failed attempt leaves the existing session usable
  (an unreachable issuer is not a sign-out).
- **Identifiers are copyable, not editable.** The app never posts a claim back to
  `/me`; copying is the only local action, and the copy confirms in place.

## Deliberately not implemented

These exist in the Ace ID product but have **no public API contract**. Shipping
invented endpoints or optimistic fake UI would have violated the brief, so the app
links to the identity service for them and says so on screen:

| Product capability | Why absent |
| --- | --- |
| Passkey / TOTP enrolment, recovery codes | No public endpoint; managed on `identity.ace-base.cc` |
| Trusted devices, session list, per-session revocation | No public endpoint |
| Connected-app consent grants and revocation | No public endpoint |
| Activity search/export (advance filters, download) | `GET /api/me/logs` is used for the list, but its search/export affordances are a browser feature; the app shows the log and does not offer a filter UI it cannot map onto documented parameters |
| Profile editing, avatar upload, ID binds | No public endpoint |
| Freeze / restore / delete ID | No public endpoint; the deletion flow lives at `/delete-my-id` |
| Sign-in approval (new-device QR) | Backend flow; requires the browser session |

The Security screen states this explicitly rather than offering dead controls.

## Environment configuration

| Value | Source | Notes |
| --- | --- | --- |
| `aceid.issuer` | `gradle.properties`, `local.properties`, `-Paceid.issuer` | Default `https://identity.ace-base.cc` |
| `aceid.clientId` | same | Public client id from AIDC; blank → configuration state |
| Redirect URI | `BuildConfig.ACE_ID_REDIRECT_URI` (per build type) | Must match the manifest `oauthScheme` placeholder and the AIDC registration |

Cleartext HTTP is disabled by `network_security_config.xml`. There is no client
secret, service-role key or privileged token anywhere in the source or resources —
and the build does not read one.
