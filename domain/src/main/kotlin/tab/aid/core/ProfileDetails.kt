package tab.aid.core

/**
 * The identity fields the account API exposes for the signed-in user.
 *
 * `GET /api/me` returns more than the OIDC claims: it also carries the profile the
 * account page edits — birth date, birth year, gender, timezone — and the rules around
 * changing the username. Those are the identity service's own fields, not claims, so
 * they live here rather than in [Account.claims].
 */
data class ProfileDetails(
    val displayName: String? = null,
    val username: String? = null,
    val email: String? = null,
    val emailVerified: Boolean = false,
    val birthDate: String? = null,
    val birthYear: Int? = null,
    val gender: String? = null,
    val timezone: String? = null,
    val avatarUrl: String? = null,
    val publicProfileEnabled: Boolean = true,
    val hasPassword: Boolean = false,
    /** Whether the username may be changed now (the server enforces a cooldown). */
    val usernameChangeAllowed: Boolean = true,
    /** ISO-8601 instant the next username change is allowed, when one is running. */
    val usernameChangeAvailableAt: String? = null,
    val usernameChangeCooldownDays: Int = 0,
) {
    /** The fields the Edit profile sheet edits, in the order it shows them. */
    val editable: List<ProfileField>
        get() = listOf(
            ProfileField.DisplayName,
            ProfileField.Username,
            ProfileField.Email,
            ProfileField.BirthDate,
            ProfileField.BirthYear,
            ProfileField.Gender,
            ProfileField.Timezone,
        )
}

/** One editable identity field, so the screen and the sheet name the same set. */
enum class ProfileField { DisplayName, Username, Email, BirthDate, BirthYear, Gender, Timezone }

/**
 * A profile edit. Only the fields that changed are sent: the server treats an absent
 * field as "leave it alone" and an explicit null as "clear it", so a null here means
 * "not part of this change" and never reaches the request.
 */
data class ProfileChange(
    val displayName: String? = null,
    val username: String? = null,
    val email: String? = null,
    val birthDate: String? = null,
    val birthYear: Int? = null,
    val gender: String? = null,
    val timezone: String? = null,
) {
    val isEmpty: Boolean
        get() = displayName == null && username == null && email == null &&
            birthDate == null && birthYear == null && gender == null && timezone == null

    companion object {
        /**
         * The change between [before] and [after], field by field. A field whose value is
         * unchanged is left out, so saving a sheet without edits sends nothing.
         */
        fun between(before: ProfileDetails, after: ProfileDetails): ProfileChange = ProfileChange(
            displayName = after.displayName?.trim()?.takeIf { it != before.displayName },
            username = after.username?.trim()?.takeIf { it != before.username },
            email = after.email?.trim()?.takeIf { it != before.email },
            birthDate = after.birthDate?.trim()?.takeIf { it != before.birthDate },
            birthYear = after.birthYear?.takeIf { it != before.birthYear },
            gender = after.gender?.trim()?.takeIf { it != before.gender },
            timezone = after.timezone?.trim()?.takeIf { it != before.timezone },
        )
    }
}
