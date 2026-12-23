package tab.aid.data

import tab.aid.core.AceIdConfig

/**
 * Environment-specific configuration, injected from the app module's BuildConfig.
 *
 * Values come from `gradle.properties` (`aceid.issuer`, `aceid.clientId`) so a
 * staging or local issuer can be selected without touching source. Only public
 * values belong here: an OIDC public client has no secret, and no privileged key
 * may ever be compiled into the APK.
 */
data class Environment(
    val issuer: String,
    val clientId: String,
    /**
     * Redirect URI. Sourced once, by the app module, from `BuildConfig.ACE_ID_REDIRECT_URI`;
     * it is never derived from the package name. A correct-looking `applicationId` would
     * otherwise silently produce the wrong scheme and fail the token exchange with
     * `redirect_uri_mismatch`.
     */
    val redirectUri: String,
    /** Retained for diagnostics only; it does not feed the redirect URI. */
    val applicationId: String? = null,
    val scopes: String = DEFAULT_SCOPES,
) {
    val config: AceIdConfig
        get() = AceIdConfig(
            issuer = issuer,
            clientId = clientId,
            redirectUri = redirectUri,
            scopes = scopes,
        )

    companion object {
        /**
         * `openid profile email` is the scope set the Ace ID documentation lists as
         * common. `offline_access` is added so the provider issues a refresh token,
         * which the app needs to keep a session alive without a browser round trip.
         */
        const val DEFAULT_SCOPES = "openid profile email offline_access"
    }
}
