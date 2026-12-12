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
        )
    }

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
