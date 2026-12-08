# Ace ID Android backend integration guide

**Applies to:** `tab-gl/AceID` (native Android client)  
**Backend:** `aceyash-dev/ace-id` (existing Ace ID identity platform)  
**Status:** Source-checked against the backend's `master` branch and its native API contract tests.

This guide defines how the Android app authenticates and calls Ace ID. The Android app is a first-party client of the existing identity platform. It must not create a second identity service, database, token format, or parallel account model.

## 1. System architecture

```text
AceID Android app
  ├─ OIDC authorization (system browser / Custom Tab)
  │    └─ Ace ID authorization server
  │         └─ Authorization Code + PKCE (S256)
  │
  └─ HTTPS API requests with an access-token Bearer header
       └─ Ace ID backend (aceyash-dev/ace-id)
            └─ private PostgreSQL database
```

The backend owns accounts, credentials, sessions, grants, devices, audit events, and authorization decisions. Android receives only the data exposed by the API. It must never connect directly to PostgreSQL or attempt to read database credentials.

**Sources of truth**

- Backend implementation: [aceyash-dev/ace-id](https://github.com/aceyash-dev/ace-id)
- Backend setup and configuration: [backend README](https://github.com/aceyash-dev/ace-id/blob/master/README.md)
- Mobile Bearer-token validation: [src/mobile-api-auth.js](https://github.com/aceyash-dev/ace-id/blob/master/src/mobile-api-auth.js)
- API routing and account resolution: [src/server.js](https://github.com/aceyash-dev/ace-id/blob/master/src/server.js)
- Native API contract tests: [frontend-api-contract.test.js](https://github.com/aceyash-dev/ace-id/blob/master/test/frontend-api-contract.test.js)

If this guide and the backend implementation disagree, the current backend source and tests win. Update this guide when that contract changes.

## 2. OIDC client configuration

The backend documents the first-party mobile client ID as `aid-app`, configured server-side with:

```env
ACEID_MOBILE_CLIENT_ID=aid-app
```

The Android app is a **public OIDC client**:

- Use Authorization Code flow with **PKCE S256**.
- Do not embed a client secret. A secret inside an APK is public information with extra steps.
- Open authorization in the system browser or an Android Custom Tab, not an embedded WebView.
- Load issuer endpoints from the issuer's `/.well-known/openid-configuration` document. Do not hard-code guessed authorization, token, or logout endpoints.
- Use the exact redirect URI registered for `aid-app`.
- Generate and validate `state` and `nonce`; validate the redirect and OIDC response before accepting a session.
- Keep the issuer URL and optional API base URL in build configuration. The backend documents `ACEID_API_BASE_URL` as an optional Android build define; when unset, the issuer URL is the default API base.
- Request `openid` and any additional scopes required by the deployed backend configuration. The server's `ACEID_MOBILE_REQUIRED_SCOPES` defaults to `openid`, but deployments can tighten it. Do not assume that every environment has identical scope requirements.

Treat the **access token** as the credential for API calls. An ID token is not an API access token. The access token may be opaque: do not assume it is a JWT, decode it to identify the user, or depend on client-side claims for authorization.

Store tokens only in appropriately protected, Keystore-backed storage. Never write access tokens, refresh tokens, authorization codes, passwords, MFA material, or secrets to logs, analytics, crash reports, screenshots, or ordinary preferences. Clear local account data and tokens on sign-out and account switch.

Use refresh or revocation endpoints only when the live discovery metadata and the registered client configuration actually advertise and support them. Do not invent a refresh-token contract.

## 3. Calling the API

Use HTTPS and send the access token on each protected request:

```http
GET /api/me HTTP/1.1
Host: <configured-ace-id-api-host>
Authorization: Bearer <access-token>
Accept: application/json
Cache-Control: no-store
```

For JSON writes, also send `Content-Type: application/json`. Centralize this behavior in one API client rather than adding token handling independently to every screen.

Native requests should not imitate browser requests:

- Do not attach browser session cookies.
- Do not fabricate an `Origin` or `Sec-Fetch-Site` header.
- The backend's same-origin guard permits native requests without an Origin header, rejects cross-site fetch metadata, and validates an Origin if one is supplied.
- Do not weaken TLS validation or allow cleartext production API traffic.

The backend resolves the account from the server-side access-token record. It checks the token's configured mobile client binding, account ID, required scopes, and expiry before authorizing account APIs. A client-supplied account ID is not an identity credential. Never send a user ID to select which account the token should access.

## 4. Supported native account API

Prefer the `/api/me` namespace. The legacy `/api/account` paths are rewritten to `/api/me`; new Android code should not depend on the legacy paths.

| Method | Endpoint | Purpose / response |
| --- | --- | --- |
| `GET` | `/api/me` | Current authenticated account. Returns the backend's account response and uses private/no-store caching. |
| `POST` | `/api/me` | Update the current account profile. Follow the server's current field allowlist and validation; do not send arbitrary account fields. |
| `GET` | `/api/me/devices` | Current account's registered devices; response shape is `{ "devices": [...] }`. |
| `GET` | `/api/me/logs` | Current account's activity/audit log with keyset cursor pagination. |
| `GET` | `/api/me/connected-apps` | Current account's connected OIDC applications; response shape is `{ "connectedApps": [...] }`. |
| `DELETE` | `/api/me/connected-apps/:grantId` | Revoke a connected-app grant owned by the authenticated account. |

Connected-app entries currently expose `grantId`, `clientId`, `clientName`, `clientUri`, `scopes`, and `expiresAt`. Treat these as server data, not as permission to act on another account's grant.

### Activity log pagination

The log API uses keyset cursor pagination. Its documented defaults are page `0` and limit `25`; the maximum limit is `100`, and page depth is capped at `500`. Keep requesting the returned next cursor until it is absent. Do not fetch every page eagerly or assume offset pagination. Preserve the cursor exactly as returned by the server.

### Account and security operations

Not every web account operation is automatically available to a native Bearer client.

- Some sensitive identity controls require a recently authenticated first-party mobile access token. The current helper enforces an eight-hour maximum age using the token's issued-at time in addition to normal client, account, scope, and expiry checks. Reauthenticate before such an operation when the backend requires it.
- Some operations still require a browser session, password confirmation, or another step-up flow.
- In particular, account deletion through `DELETE /api/me` currently reads the browser session cookie. Do **not** assume a mobile Bearer token can delete an account.
- A `grantId` or other resource identifier never bypasses server-side ownership checks.

If Android needs an operation that is not explicitly supported for the mobile client, do not work around the restriction with a browser cookie copied into the app. Use the backend's supported reauthentication/browser flow, or add and test an explicit mobile endpoint in the backend first.

## 5. Authentication and error handling

Handle HTTP status and the backend error code together:

| Result | Meaning | Android behavior |
| --- | --- | --- |
| `401` / `not_authenticated` | Missing, invalid, expired, or unusable authentication | Clear protected account state; attempt the supported OIDC reauthentication flow. |
| `403` / `insufficient_scope` | A valid token for the mobile client lacks a required scope | Do not loop on retries. Start a new authorization/consent flow requesting the configured scope, if supported. |
| Other `403` | Authenticated but not permitted, or a required step-up is missing | Show a permission/reauthentication state; do not treat it as a network failure. |
| `429` | Rate limit reached | Respect `Retry-After` when present and apply bounded backoff. |
| `5xx` / network timeout | Temporary backend or transport failure | Show a retryable error and use bounded exponential backoff with jitter for safe requests. |

The backend returns `WWW-Authenticate: Bearer error="insufficient_scope"` for its insufficient-scope case. Do not silently retry a 401/403 with the same token forever.

Treat account responses as private data. Honor `Cache-Control: no-store`; do not place account data in shared caches. Clear in-memory account state on logout, account switch, token rejection, or an account-frozen response.

## 6. Android app structure

Keep HTTP and OIDC concerns out of Activities, Views, and click handlers. Use the app's existing Android UI architecture; this API integration does not require replacing the current UI stack or introducing Compose solely for networking.

A maintainable separation is:

- **OIDC/auth repository:** discovery, browser authorization, PKCE, redirect validation, token lifecycle, sign-out.
- **API client:** base URL, HTTPS, Bearer injection, JSON serialization, timeouts, cancellation, request IDs, and common error parsing.
- **Account repository:** typed methods for profile, devices, logs, connected apps, and supported mutations.
- **UI layer:** renders repository state and invokes actions; it never stores secrets or constructs authorization headers itself.

Use typed response models and tolerate additive response fields. Do not assume missing optional fields are present. Keep pagination state in the repository/UI state rather than downloading an unbounded activity history.

## 7. Security rules

- No database connection strings, signing keys, provider secrets, client secrets, or server credentials in the APK.
- No client-side authorization based on decoded access-token claims or a user-supplied account ID.
- No browser cookies copied into native storage as a substitute for OIDC.
- No logging of tokens, authorization codes, passwords, MFA secrets, or sensitive account payloads.
- No shared caching of authenticated account responses.
- No insecure TLS bypasses or production cleartext traffic.
- No unsupported API paths or guessed response fields.
- Validate server responses and handle empty, expired, revoked, and frozen-account states explicitly.

## 8. Contract maintenance

The backend's `test/frontend-api-contract.test.js` verifies that the native account data endpoints remain registered and that Bearer access remains bound to the configured first-party mobile client. Keep Android's API methods aligned with that test and the current server handlers.

When adding or changing a mobile operation:

1. Implement and authorize the route in `aceyash-dev/ace-id`.
2. Add or update backend contract/security tests, including wrong-client, expired-token, missing-account, and insufficient-scope cases where applicable.
3. Confirm the route's actual authentication and step-up requirements.
4. Update this guide and the Android response model/API client together.
5. Verify the deployed issuer discovery, registered redirect URI, mobile client ID, and required scopes before testing the app.

Do not make the Android client depend on an endpoint merely because a similar browser screen exists. Browser UI availability is not proof of native Bearer support.
