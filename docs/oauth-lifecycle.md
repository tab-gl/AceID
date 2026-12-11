# OAuth/OIDC lifecycle: what is verified, what is not, and how to close it

This is the verification ledger for the app's authentication path. It exists because
"OAuth works" is a claim that is easy to make and hard to check: most of the flow happens
in a browser the app does not control, and the part that does not is inside a binary
dependency. Each row says what was checked, **how**, and what would falsify it.

Nothing here is a substitute for the on-device checklist at the end. A static audit can
show that the app asks for the right thing and handles the answers it is given; it cannot
show that the server gives those answers.

## The split of responsibility

The app does not implement OIDC. It configures `tab-gl/aid-sdk` and forwards one intent.
That is deliberate — a hand-rolled PKCE implementation is a liability — but it means each
guarantee below is only as strong as the SDK's, and the SDK is a release binary that is
not vendored in this repository. Where the app can check something itself, it does; where
it cannot, the row says so rather than implying coverage.

| Guarantee | Where it lives | State |
| --- | --- | --- |
| Authorization Code + PKCE (S256) | SDK `AceID.login` → `createAuthorizationRequest` | **Delegated, not verified in-tree.** The app requests the scope set and the SDK builds the request. `docs/backend-integration.md` records the SDK signature this depends on. Falsified by: a device capture showing no `code_challenge`/`code_challenge_method=S256` in the authorization URL. |
| `state` validation | SDK `handleCallbackAsync` against the persisted transaction | **Delegated.** The app never reads `state`; see the note below on why it must not. |
| `nonce` validation | SDK, inside ID-token verification | **Delegated.** |
| ID-token signature and claims | SDK `AidJwtVerifier` (JWKS, `aud`, `azp`, `iat`) | **Delegated.** The app never parses an ID token. |
| Redirect URI matching | `OAuthRedirect.matches`, **this repo** | **Verified.** `RedirectGuardTest` exercises the production function, not a copy of it: scheme is compared case-insensitively, the path must match exactly, an authority form (`//host/…`) is refused, a suffixed path is refused, and the debug scheme is not accepted by a release build. |
| Redirect replay | `MainActivity.consumeRedirect` sets `intent.data = null` | **Verified structurally** (`aConsumedIntentHasNoData`); the `singleTask` launch mode means one Activity instance receives every callback. |
| Redirect URI registration (`aid-app`) | Deployment, not the app | **Unproven.** See `docs/build.md`: configuration is not registration. |
| Token storage | SDK `AidSecureStorage` (AES-256-GCM, Android Keystore) | **Delegated; asserted not to be bypassed.** `SdkGatewaySourceTest` fails if the gateway touches `SharedPreferences`, `DataStore` or `File(`, so the app cannot quietly keep a second copy of a token. |
| Tokens in logs | `ApiFactory` (debug-only `BASIC`, `Authorization` and `Cookie` redacted) + `SdkGatewaySourceTest` (gateway contains no `Log.`/`println`) | **Verified.** There is no `Level.BODY` anywhere and no logging in the token-owning class. |
| Refresh serialisation | SDK (single mutex) | **Delegated.** |
| Revocation on sign-out | `AceIdSdkSessionRepository.signOut` → RFC 7009 before clearing | **Verified by source order** (`signOutRevokesBeforeClearingTheSession`): revoking after the session is gone would have nothing to revoke. Best-effort by design — a failed revoke must not strand the user signed in. |
| Sign-in that is never completed | `AppViewModel.onReturnedToForeground` | **Verified by behaviour:** a 2-minute deadline, because the SDK cannot detect abandonment (`cancelLogin()` does not resume the suspended `login()`). |
| A rejected callback | `AppViewModel.handleRedirect` → `AppEvent.RedirectRejected` | **Verified.** It used to emit onto a flow nothing collected, so the user saw nothing at all. |
| Account switching | `claims.replace(...)` on both sign-in paths | **Verified** — `aSignInReplacesTheCacheAtomically`. Replace, never invalidate-then-put, so a fetch in flight for the previous identity cannot land after the new one. |

## Why the app does not validate `state` itself

It looks like a missing check and is not one. `state` is meaningful only against the
transaction that produced it, and that transaction is the SDK's: it generated the value,
persisted it, and compares it before exchanging the code. A second comparison in the app
would need the app to hold a copy of the same secret, which widens the surface for no
gain and risks disagreeing with a correct SDK. What the app *does* own is the boundary
that decides whether an inbound URI is its callback at all — and that is where the tests
are, because that is the part nobody else can check for it.

## The on-device checklist (cannot be done in this sandbox)

Ordered so each step fails fast. Every step needs a build with a real JDK and the SDK
artifact — neither is available in the authoring environment (`./tools/check-environment.sh`
proves it) — plus a registered `aid-app` client and a device.

1. **Discovery and the authorization request.** Start sign-in, capture the Custom Tab URL.
   It must be the `authorization_endpoint`, carry `response_type=code`, the configured
   `client_id`, the exact registered `redirect_uri`, a `state`, a `nonce`, and
   `code_challenge` + `code_challenge_method=S256`.
2. **Happy path.** Complete sign-in; the app must accept the callback once and land on the
   shell. A second delivery of the same URI must not sign in again.
3. **Denied consent.** Cancel at the provider. The app must show the "wasn't completed"
   notice and stay signed out — not a spinner, not a generic error.
4. **Forged callback.** From a shell, fire
   `adb shell am start -a android.intent.action.VIEW -d "tab.aid.app:/oauth/callback?code=forged&state=forged"`.
   The app must reject it (state mismatch) and say so.
5. **Wrong-app callback.** Repeat with `tab.aid.app://evil.example/oauth/callback`; must be
   ignored entirely.
6. **Expired access token.** Wait out the token lifetime, then use a screen. The SDK must
   refresh silently; the user must not be returned to sign-in.
7. **Rejected refresh.** Revoke the refresh token server-side, then act. The app must reach
   a safe signed-out state and explain it, not loop.
8. **Logout.** Sign out; confirm the revocation request in a proxy, and that no token
   remains in the app's storage.
9. **Account switch.** Sign in as A, sign out, sign in as B. No screen may show A's data —
   including the activity log and the connected-app list.
10. **Process death mid-flow.** Start sign-in, kill the app from the browser, reopen. The
    deadline must fire rather than leaving the button waiting forever.

## What a green CI run does and does not mean

`android.yml` runs the static gates, `testDebugUnitTest`, lint, and both assembles. That
proves the app compiles and its JVM-level tests pass. It does **not** prove any row above
marked *delegated*: those live in the SDK binary and in the server's configuration. The
distinction is the same one `docs/build.md` draws between configured and registered.
