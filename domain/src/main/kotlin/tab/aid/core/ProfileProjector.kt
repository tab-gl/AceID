package tab.aid.core

/**
 * Projects OIDC account documents onto [Account].
 *
 * The identity service returns standard OIDC claims (and `/me` adds the same
 * identifiers the SDK verifies). This projector is the single place that knows
 * which claim maps to which field, so the rule is testable and identical for
 * UserInfo, `/me` and cached profiles.
 */
object ProfileProjector {

    /**
     * Claims that never appear as generic attributes either: they carry no information a
     * person can act on, and the token metadata in particular is noise on a profile screen.
     */
    private val REDACTED = setOf("nonce", "at_hash", "c_hash", "sid", "auth_time", "azp", "jti")

    /** Claims projected onto typed fields, so they are not repeated in the attributes list. */
    private val CONSUMED = setOf(
        "sub", "name", "given_name", "middle_name", "family_name", "nickname",
        "email", "preferred_username", "username", "picture",
    )

    fun project(claims: Map<String, Any?>): Account {
        val flat = claims.mapNotNull { (key, value) ->
            val text = when (value) {
                null -> null
                is String -> value
                is Number, is Boolean -> value.toString()
                is List<*> -> value.joinToString(", ") { it?.toString().orEmpty() }.takeIf { it.isNotBlank() }
                else -> null
            }
            text?.let { key to it }
        }.toMap()

        // "name" is the provider's formatted display name; when it is absent the SDK's own
        // claim map (`src/core/claims.ts`, `userFromClaims`) composes one from the parts,
        // so the app resolves the name exactly as every other platform does.
        val composedName = listOfNotNull("given_name", "middle_name", "family_name")
            .mapNotNull { flat[it]?.takeIf { value -> value.isNotBlank() } }
            .joinToString(" ")
            .takeIf { it.isNotBlank() }

        return Account(
            subject = flat["sub"].orEmpty(),
            displayName = flat["name"]?.takeIf { it.isNotBlank() } ?: composedName,
            email = flat["email"]?.takeIf { it.isNotBlank() },
            username = (flat["preferred_username"] ?: flat["username"] ?: flat["nickname"])
                ?.takeIf { it.isNotBlank() },
            pictureUrl = flat["picture"]?.takeIf { it.isNotBlank() },
            claims = flat - CONSUMED - REDACTED,
            details = details(flat),
        )
    }

    /**
     * The identity service's own profile fields, from the same `/me` document.
     *
     * The booleans arrive as JSON booleans from `/me` and as strings from some providers;
     * `flat` has both flattened to text, so "true"/"false" is the only comparison. A field
     * the document does not carry stays null — the screen shows "Not set" rather than a
     * guess.
     */
    private fun details(flat: Map<String, String>): ProfileDetails = ProfileDetails(
        displayName = flat["name"]?.takeIf { it.isNotBlank() },
        username = (flat["preferred_username"] ?: flat["username"])?.takeIf { it.isNotBlank() },
        email = flat["email"]?.takeIf { it.isNotBlank() },
        emailVerified = flat["email_verified"].equals("true", ignoreCase = true),
        birthDate = flat["birth_date"]?.takeIf { it.isNotBlank() },
        birthYear = flat["birth_year"]?.toIntOrNull(),
        gender = flat["gender"]?.takeIf { it.isNotBlank() },
        timezone = (flat["timezone"] ?: flat["zoneinfo"])?.takeIf { it.isNotBlank() },
        avatarUrl = flat["picture"]?.takeIf { it.isNotBlank() },
        publicProfileEnabled = flat["public_profile_enabled"] != "false",
        hasPassword = flat["has_password"].equals("true", ignoreCase = true),
        usernameChangeAllowed = flat["username_change_allowed"] != "false",
        usernameChangeAvailableAt = flat["username_change_available_at"]?.takeIf { it.isNotBlank() },
        usernameChangeCooldownDays = flat["username_change_cooldown_days"]?.toIntOrNull() ?: 0,
    )

    /**
     * Whether the account's email address can be shown as verified. OIDC uses a
     * boolean `email_verified`; some providers send the string "true".
     */
    fun isEmailVerified(claims: Map<String, Any?>): Boolean = when (val value = claims["email_verified"]) {
        is Boolean -> value
        is String -> value.equals("true", ignoreCase = true)
        else -> false
    }
}
