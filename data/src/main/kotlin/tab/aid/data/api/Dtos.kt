package tab.aid.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Wire models for the native account API.
 *
 * The contract these follow is `docs/backend-integration.md` on the app's own `main`
 * branch, which is the integration guide written against the backend itself. Where it
 * differs from what the first-party CLI does, the guide wins: the CLI is a browser-style
 * client and this app is a native Bearer client, and the backend treats them differently.
 *
 * Every model tolerates additive fields and treats everything but an identifier as
 * optional, because the guide is explicit that the field set is the server's to change.
 */

/**
 * One entry of `GET /api/me/connected-apps`, which returns `{ "connectedApps": [...] }`.
 *
 * The guide names the fields exactly: `grantId`, `clientId`, `clientName`, `clientUri`,
 * `scopes`, `expiresAt`.
 */
@Serializable
data class ConnectedAppDto(
    @SerialName("grantId") val grantId: String? = null,
    @SerialName("clientId") val clientId: String? = null,
    @SerialName("clientName") val clientName: String? = null,
    @SerialName("clientUri") val clientUri: String? = null,
    @SerialName("scopes") val scopes: JsonElement? = null,
    /** Nullable: a grant may not expire, and the server sends null for those. */
    @SerialName("expiresAt") val expiresAt: String? = null,
)

/** Envelope for [ConnectedAppDto]; the guide documents the key as `connectedApps`. */
@Serializable
data class ConnectedAppsResponse(
    @SerialName("connectedApps") val connectedApps: List<ConnectedAppDto> = emptyList(),
)

/**
 * One entry of `GET /api/me/devices`, which returns `{ "devices": [...] }`.
 *
 * The service's row shape (`src/trusted-devices.js:346-360`, surfaced at
 * `src/server.js:3948`) is
 * `{ device_id, session_name, ip_address, user_agent, created_at, last_seen_at,
 *   expires_at, current, trusted, trusted_label, trusted_at, trusted_expires_at,
 *   trustable }`. The original camelCase names (`id`, `name`, `label`, `platform`,
 * `userAgent`, `lastSeenAt`, `createdAt`) are kept as tolerated aliases, but the
 * snake_case keys the service actually sends are primary so a device is never nameless
 * or timestamp-less.
 */
@Serializable
data class DeviceDto(
    @SerialName("id") val id: String? = null,
    @SerialName("deviceId") val deviceId: String? = null,
    @SerialName("device_id") val deviceIdSnake: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("session_name") val sessionName: String? = null,
    @SerialName("label") val label: String? = null,
    @SerialName("trusted_label") val trustedLabel: String? = null,
    @SerialName("platform") val platform: String? = null,
    @SerialName("userAgent") val userAgent: String? = null,
    @SerialName("user_agent") val userAgentSnake: String? = null,
    @SerialName("ip_address") val ipAddress: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("created_at") val createdAtSnake: String? = null,
    @SerialName("lastSeenAt") val lastSeenAt: String? = null,
    @SerialName("last_seen_at") val lastSeenAtSnake: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("trustable") val trustable: Boolean? = null,
    @SerialName("trusted_at") val trustedAt: String? = null,
    @SerialName("trusted_expires_at") val trustedExpiresAt: String? = null,
    @SerialName("current") val current: Boolean? = null,
    @SerialName("trusted") val trusted: Boolean? = null,
    @SerialName("revoked") val revoked: Boolean? = null,
)

/** Envelope for [DeviceDto]; the guide documents the key as `devices`. */
@Serializable
data class DevicesResponse(
    @SerialName("devices") val devices: List<DeviceDto> = emptyList(),
)

/**
 * `GET /api/me` — the authenticated account.
 *
 * The guide says "returns the backend's account response" without a schema, so this maps
 * the OIDC claim names the same account carries everywhere else and keeps anything else
 * the server adds. `emailVerified` is read as a JSON element because providers send either
 * a boolean or the string "true", and a strict Boolean would fail the whole read.
 */
@Serializable
data class MeResponse(
    @SerialName("sub") val subject: String? = null,
    @SerialName("id") val id: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("given_name") val givenName: String? = null,
    @SerialName("middle_name") val middleName: String? = null,
    @SerialName("family_name") val familyName: String? = null,
    @SerialName("nickname") val nickname: String? = null,
    @SerialName("preferred_username") val preferredUsername: String? = null,
    @SerialName("username") val username: String? = null,
    @SerialName("email") val email: String? = null,
    @SerialName("email_verified") val emailVerified: JsonElement? = null,
    @SerialName("picture") val picture: String? = null,
    // What accountResponse actually sends; the claim names above are tolerated aliases.
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("zoneinfo") val zoneInfo: String? = null,
    @SerialName("locale") val locale: String? = null,
    // The identity service's own profile fields, from the same /api/me document
    // (src/server.js accountResponse). Not OIDC claims: they are what the account page
    // shows and edits.
    @SerialName("birth_date") val birthDate: String? = null,
    @SerialName("birth_year") val birthYear: Int? = null,
    @SerialName("gender") val gender: String? = null,
    @SerialName("timezone") val timezone: String? = null,
    @SerialName("public_profile_enabled") val publicProfileEnabled: Boolean? = null,
    @SerialName("has_password") val hasPassword: Boolean? = null,
    @SerialName("username_change_allowed") val usernameChangeAllowed: Boolean? = null,
    @SerialName("username_change_available_at") val usernameChangeAvailableAt: String? = null,
    @SerialName("username_change_cooldown_days") val usernameChangeCooldownDays: Int? = null,
)

/**
 * `POST /api/me` request body.
 *
 * Every field is nullable and the client's Json has `explicitNulls = false`, so a null
 * is left out of the JSON: the server treats an absent field as "leave it alone" and an
 * explicit null as "clear it" (src/routes/account-settings.js). Sending null for an
 * untouched field would wipe it.
 */
@Serializable
data class ProfileUpdateRequest(
    val displayName: String? = null,
    val username: String? = null,
    val email: String? = null,
    val birthDate: String? = null,
    val birthYear: Int? = null,
    val gender: String? = null,
    val timezone: String? = null,
)

/**
 * One row of `GET /api/me/logs`.
 *
 * The server's row shape (`src/server.js:3218-3231`) is:
 * `{ id, category, event_type, name, icon, ip_address, browser, os, device_type,
 *   location, description, metadata, created_at }`. `metadata` is a JSON *object* the
 * server strips to scalars (`sanitizeActivityMetadata`), so it is modelled as [JsonElement]
 * and projected to `Map<String, String>` in the domain layer — it is never re-typed to a
 * String, which would throw a SerializationException on the object.
 *
 * The camelCase aliases (`type`, `title`, `detail`, `message`, `action`, `event`) are kept
 * for tolerance, but the three fields the contract actually sends — `event_type`, `name`,
 * `description` — are primary.
 */
@Serializable
data class ActivityLogDto(
    @SerialName("id") val id: String? = null,
    val timestamp: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("occurred_at") val occurredAt: String? = null,
    val category: String? = null,
    // Primary, contract-sent fields.
    @SerialName("event_type") val eventType: String? = null,
    @SerialName("name") val name: String? = null,
    val description: String? = null,
    @SerialName("icon") val icon: String? = null,
    @SerialName("ip_address") val ipAddress: String? = null,
    @SerialName("browser") val browser: String? = null,
    @SerialName("os") val os: String? = null,
    @SerialName("device_type") val deviceType: String? = null,
    @SerialName("location") val location: String? = null,
    // Tolerated aliases — kept so a historical shape still parses.
    val action: String? = null,
    val event: String? = null,
    val type: String? = null,
    val title: String? = null,
    val detail: String? = null,
    val message: String? = null,
    /** Server-stripped metadata as a raw object; never coerced to String. */
    @SerialName("metadata") val metadata: JsonElement? = null,
)

/**
 * A page of the activity log.
 *
 * Accepts a bare array or the several envelope shapes the service has used, because the
 * guide documents cursor paging without fixing the wrapper key. Cursor names follow the
 * guide's "next cursor"; they are passed back to the server byte for byte.
 */
@Serializable
data class ActivityLogPageDto(
    // Primary envelope key: the service returns the rows under `log` (src/server.js:3217),
    // alongside total, limit, page, has_more, next_cursor. The aliases below are kept for
    // tolerance — the service has used several shapes historically — but `log` is the one
    // the contract actually sends, and it must be tried first.
    @SerialName("log") val log: List<ActivityLogDto>? = null,
    @SerialName("logs") val logs: List<ActivityLogDto>? = null,
    @SerialName("items") val items: List<ActivityLogDto>? = null,
    @SerialName("data") val data: List<ActivityLogDto>? = null,
    @SerialName("results") val results: List<ActivityLogDto>? = null,
    @SerialName("entries") val entries: List<ActivityLogDto>? = null,
    @SerialName("total") val total: Int? = null,
    @SerialName("count") val count: Int? = null,
    @SerialName("limit") val limit: Int? = null,
    @SerialName("page") val page: Int? = null,
    @SerialName("has_more") val hasMore: Boolean? = null,
    @SerialName("next_cursor") val nextCursor: String? = null,
    @SerialName("nextCursor") val nextCursorCamel: String? = null,
    @SerialName("cursor") val cursor: String? = null,
) {
    /** The rows, whichever key carried them, with `log` (the contract's key) tried first. */
    val rows: List<ActivityLogDto>
        get() = log ?: logs ?: items ?: data ?: results ?: entries ?: emptyList()
}

/** The backend's error envelope: `{ "error": "code", "message": "..." }`. */
@Serializable
data class ApiErrorBody(
    val error: String? = null,
    val message: String? = null,
)

/**
 * `POST /api/login/qr/approve` request body.
 *
 * `request` and `secret` are the two query parameters of the scanned QR
 * (`<issuer>/login/qr/approve?request=…&secret=…`); `approval_code` is the six-digit
 * number the other screen shows. The deny route takes the same body without the code.
 */
@Serializable
data class LoginApprovalRequest(
    val request: String,
    val secret: String,
    @SerialName("approval_code") val approvalCode: String? = null,
)

/** `{ "success": true }` — the answer of both login-approval routes. */
@Serializable
data class LoginApprovalResponse(
    val success: Boolean? = null,
)
