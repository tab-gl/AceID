package tab.aid.core

/**
 * The signed-in Ace ID account, projected from OIDC standard claims.
 *
 * Only claims that the provider documents as part of the `profile` and `email`
 * scopes are modelled. Everything else the provider may add stays in [claims]
 * so screens can show it without the domain layer inventing a schema.
 */
data class Account(
    val subject: String,
    val displayName: String?,
    val email: String?,
    val username: String?,
    val pictureUrl: String?,
    val claims: Map<String, String> = emptyMap(),
    /**
     * The identity service's own profile fields (birth date, gender, timezone, the
     * username cooldown). They are not claims, so they are not in [claims]; they are what
     * the Edit profile sheet reads and writes.
     */
    val details: ProfileDetails = ProfileDetails(),
) {
    /**
     * The name to show in a heading. Documented fallback order used by the
     * first-party CLI (`aid whoami`): name -> preferred_username -> email -> sub.
     */
    val primaryLabel: String
        get() = displayName?.takeIf { it.isNotBlank() }
            ?: username?.takeIf { it.isNotBlank() }
            ?: email?.takeIf { it.isNotBlank() }
            ?: subject

    /** The title of a profile header: the username, else [primaryLabel]. */
    val handle: String
        get() = username?.takeIf { it.isNotBlank() } ?: primaryLabel

    /** Initials for the avatar fallback, derived from the primary label. */
    val initials: String
        get() {
            val parts = primaryLabel.split(' ', '.', '_', '-', '@')
                .filter { it.isNotBlank() }
            val letters = when {
                parts.size >= 2 -> parts[0].take(1) + parts[1].take(1)
                parts.size == 1 -> parts[0].take(2)
                else -> "A"
            }
            return letters.uppercase()
        }
}

/**
 * The four session states the Ace ID SDK distinguishes. They are kept apart
 * because each one needs a different screen: sign-in, refresh, re-auth prompt.
 */
sealed interface SessionStatus {
    data object Loading : SessionStatus
    data object SignedOut : SessionStatus
    data class SignedIn(val account: Account) : SessionStatus

    /** A stored session exists but its access token is stale and refresh was not attempted yet. */
    data object NeedsRefresh : SessionStatus

    /** Refresh was attempted and failed for a reason other than provider rejection. */
    data class RefreshFailed(val message: String) : SessionStatus
}
