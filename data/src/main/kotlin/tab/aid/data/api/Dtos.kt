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
 * The guide names the envelope but not the entry fields, so nothing beyond an identifier
 * and a display name is required; the rest is carried when the server sends it.
 */
@Serializable
data class DeviceDto(
    @SerialName("id") val id: String? = null,
    @SerialName("deviceId") val deviceId: String? = null,
    @SerialName("name") val name: String? = null,
    @SerialName("label") val label: String? = null,
    @SerialName("platform") val platform: String? = null,
    @SerialName("userAgent") val userAgent: String? = null,
    @SerialName("lastSeenAt") val lastSeenAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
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
    @SerialName("zoneinfo") val zoneInfo: String? = null,
    @SerialName("locale") val locale: String? = null,
)

/**
 * One row of `GET /api/me/logs`.
 *
 * The guide documents keyset cursor pagination and says sensitive metadata is stripped
 * before the response is built, but it does not publish the row schema. Every field is
 * therefore optional and several names are accepted per concept; nothing is invented for
 * a row, and a row with no identifier gets one derived from its own values.
 */
@Serializable
data class ActivityLogDto(
    @SerialName("id") val id: String? = null,
    val timestamp: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("occurred_at") val occurredAt: String? = null,
    val category: String? = null,
    val action: String? = null,
    val event: String? = null,
    val type: String? = null,
    val title: String? = null,
    val detail: String? = null,
    val description: String? = null,
    val message: String? = null,
    /** Legacy alias the product documents for the log row's detail text. */
    @SerialName("metadata") val metadata: String? = null,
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
    @SerialName("logs") val logs: List<ActivityLogDto>? = null,
    @SerialName("items") val items: List<ActivityLogDto>? = null,
    @SerialName("data") val data: List<ActivityLogDto>? = null,
    @SerialName("results") val results: List<ActivityLogDto>? = null,
    @SerialName("entries") val entries: List<ActivityLogDto>? = null,
    @SerialName("total") val total: Int? = null,
    @SerialName("count") val count: Int? = null,
    @SerialName("has_more") val hasMore: Boolean? = null,
    @SerialName("next_cursor") val nextCursor: String? = null,
    @SerialName("nextCursor") val nextCursorCamel: String? = null,
    @SerialName("cursor") val cursor: String? = null,
) {
    /** The rows, whichever key carried them. */
    val rows: List<ActivityLogDto>
        get() = logs ?: items ?: data ?: results ?: entries ?: emptyList()
}

/** The backend's error envelope: `{ "error": "code", "message": "..." }`. */
@Serializable
data class ApiErrorBody(
    val error: String? = null,
    val message: String? = null,
)
