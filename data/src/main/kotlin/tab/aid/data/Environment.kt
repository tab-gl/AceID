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
    val applicationId: String,
    val scopes: String = DEFAULT_SCOPES,
) {
    /**
     * Redirect URI. The SDK requires a custom scheme with a path and no fragment;
     * a single-activity app receives the callback through `onNewIntent`.
     * Format matches the SDK's own example (`com.example.app:/oauth/callback`).
     */
    val redirectUri: String get() = "$applicationId:/oauth/callback"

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
