package tab.aid.core

/**
 * An OIDC application the account has granted access to.
 *
 * Shape comes from the native account API contract (`GET /api/me/connected-apps`, see
 * `docs/backend-integration.md`): `grantId`, `clientId`, `clientName`, `clientUri`,
 * `scopes`, `expiresAt`. This is a *grant*, not a registered application — the difference
 * matters, because a grant can be revoked and a registration cannot be revoked from here.
 */
data class ConnectedApp(
    /** The grant's identifier. Opaque, and never an authorisation on its own. */
    val grantId: String,
    val clientId: String,
    val clientName: String,
    /** Where the application lives, when the server sends it. */
    val clientUri: String?,
    /** Scopes the account granted, in the order the server listed them. */
    val scopes: List<String>,
    /** RFC 3339 expiry, or null when the grant does not expire. */
    val expiresAt: String?,
) {
    val displayName: String
        get() = clientName.takeIf { it.isNotBlank() }
            ?: clientId.takeIf { it.isNotBlank() }
            ?: grantId

    /** The identifier to show first: the client id, which is what a developer recognises. */
    val primaryIdentifier: String
        get() = clientId.takeIf { it.isNotBlank() } ?: grantId
}

/**
 * A device with a session on the account.
 *
 * The contract documents `{ "devices": [...] }` but not the entry fields, so only an
 * identifier and whatever label the server sends are required, and the UI says
 * "unnamed device" rather than inventing a name.
 */
data class AccountDevice(
    val id: String,
    val name: String?,
    val platform: String?,
    val lastSeenAt: String?,
    val createdAt: String?,
    /** True when the server marks this row as the session making the request. */
    val current: Boolean,
    val trusted: Boolean?,
    val revoked: Boolean,
) {
    val displayName: String
        get() = name?.takeIf { it.isNotBlank() }
            ?: platform?.takeIf { it.isNotBlank() }
            ?: "Unnamed device"
}

/** The public service health the app can verify on its own. */
data class ServiceStatus(
    val health: ServiceHealth,
    val live: Boolean?,
    val ready: Boolean?,
    val checkedAtEpochMillis: Long,
)

/** How healthy the identity service looks, from the probes the service publishes. */
enum class ServiceHealth {
    /** Live, ready, and the application health endpoint agrees. */
    Operational,

    /** At least one probe answered badly, or the probes disagree. */
    Degraded,

    /** No probe could reach the service. */
    Unavailable,

    /** A probe answered, but not in a way that settles the question. */
    Unknown,
}
