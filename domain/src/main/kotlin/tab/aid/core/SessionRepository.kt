package tab.aid.core

import kotlinx.coroutines.flow.Flow

/** Configuration the app needs before it can start an authorization flow. */
data class AceIdConfig(
    val issuer: String,
    val clientId: String,
    val redirectUri: String,
    val scopes: String,
) {
    /**
     * Whether an authorization flow can start at all.
     *
     * Everything the request needs is checked here, not just the client id. A blank
     * `redirectUri` used to pass this and then fail inside the SDK's constructor, whose
     * message names the SDK's own validation rather than the property a build is missing —
     * and the failure surfaced after the user had already tapped sign-in.
     */
    val isConfigured: Boolean
        get() = clientId.isNotBlank() &&
            issuer.isNotBlank() &&
            scopes.isNotBlank() &&
            isUsableRedirect(redirectUri)

    companion object {
        /**
         * A private-use redirect: `scheme:/path`, no authority, a scheme that is not `http`
         * or `https`.
         *
         * The shape matters because it is what the server has registered. `tab.aid.app:/oauth/callback`
         * parses with an empty host; `tab.aid.app://callback` does not, and the token
         * exchange expects the registered string, so a hosted form is a misconfiguration that
         * would otherwise be discovered by the identity provider rejecting it.
         */
        fun isUsableRedirect(redirectUri: String): Boolean {
            val scheme = redirectUri.substringBefore(":", missingDelimiterValue = "")
            if (scheme.isEmpty()) return false
            // RFC 3986 scheme characters; the registered scheme is dotted and lower-case.
            if (!scheme.all { it.isLetterOrDigit() || it == '.' || it == '+' || it == '-' }) return false
            if (scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true)) return false
            val remainder = redirectUri.substringAfter(":", missingDelimiterValue = "")
            // `//` introduces an authority; the registered form has none.
            if (!remainder.startsWith("/") || remainder.startsWith("//")) return false
            // A fragment is not part of the registered redirect and would never come back
            // from the provider, so the token exchange would be refused. The SDK documents
            // the same requirement; it was simply not enforced here.
            if (remainder.contains("#")) return false
            return remainder.removePrefix("/").isNotBlank()
        }
    }
}

/**
 * Owns the Ace ID session. Implemented by the data layer on top of the official
 * Android SDK, which is the only component allowed to touch tokens.
 */
interface SessionRepository {

    val config: AceIdConfig

    /** Current session state, replaying the latest value to new collectors. */
    val sessionStatus: Flow<SessionStatus>

    /**
     * Re-reads the persisted session and validates its access token. Safe to call
     * on every cold start; never opens a browser.
     */
    suspend fun restore(): SessionStatus

    /**
     * Starts the Authorization Code + PKCE flow. Presents a Custom Tab and returns
     * once the callback has been consumed, or throws [AceFailure].
     */
    suspend fun signIn(options: SignInOptions = SignInOptions()): SessionStatus

    /**
     * Whether a persisted authorization transaction is still waiting for its
     * callback (for example, the app was killed while the browser was open).
     */
    fun hasPendingAuthorization(): Boolean

    /** Consumes a redirect URI delivered to the Activity. */
    suspend fun handleRedirect(uri: String): SessionStatus

    /** Reloads the UserInfo profile, bypassing the SDK's short-lived cache. */
    suspend fun refreshProfile(): Account

    /** Sign out locally, revoke the refresh token when the issuer supports it. */
    suspend fun signOut()

    /** Abandon an in-flight authorization the user walked away from. */
    fun cancelSignIn()

    /** Short-lived access token for account API calls, refreshing when needed. */
    suspend fun accessToken(): String
}

/** Optional OIDC hints for a sign-in attempt. */
data class SignInOptions(
    val loginHint: String? = null,
    val prompt: String? = null,
)

/** Reads and writes per-device preferences. */
interface PreferencesRepository {
    val preferences: Flow<AppPreferences>
    suspend fun setTheme(choice: ThemeChoice)
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setBiometricLockEnabled(enabled: Boolean)

    suspend fun setDeveloperMode(enabled: Boolean)

    /** Turns the periodic sign-in alerts on or off (the worker checks this each run). */
    suspend fun setNotificationsEnabled(enabled: Boolean)
}
