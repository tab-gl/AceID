package tab.aid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Environment wiring: the redirect URI must follow the SDK's URI rules and the
 * scope set must include what the refresh flow needs.
 */
class EnvironmentTest {

    private val environment = Environment(
        issuer = "https://identity.ace-base.cc",
        clientId = "public-client",
        applicationId = "tab.aid.app",
    )

    @Test
    fun redirectUriUsesACustomSchemePathWithoutFragment() {
        assertEquals("tab.aid.app:/oauth/callback", environment.redirectUri)
        val uri = java.net.URI(environment.redirectUri)
        assertEquals("tab.aid.app", uri.scheme)
        assertEquals("/oauth/callback", uri.path)
        assertEquals(null, uri.fragment)
    }

    @Test
    fun scopesCoverProfileAndOfflineAccess() {
        val scopes = Environment.DEFAULT_SCOPES.split(" ")
        assertTrue(scopes.contains("openid"))
        assertTrue(scopes.contains("profile"))
        assertTrue(scopes.contains("email"))
        // Needed for a refresh token, which the app relies on to stay signed in.
        assertTrue(scopes.contains("offline_access"))
    }

    @Test
    fun aBlankClientIdIsReportedAsUnconfigured() {
        assertTrue(environment.config.isConfigured)
        assertFalse(environment.copy(clientId = "").config.isConfigured)
    }

    @Test
    fun everyFieldTheRequestNeedsIsChecked() {
        // A blank client id is the obvious case; the rest used to pass isConfigured and then
        // fail inside the SDK's constructor, after the user had already tapped sign-in.
        assertFalse(environment.copy(redirectUri = "").config.isConfigured)
        assertFalse(environment.copy(redirectUri = "tab.aid.app:/").config.isConfigured)
        assertFalse(environment.copy(scopes = "").config.isConfigured)
        assertFalse(environment.copy(issuer = "").config.isConfigured)

        // The registered shape is a private-use scheme with a path and no authority.
        assertTrue(environment.copy(redirectUri = "tab.aid.app:/oauth/callback").config.isConfigured)
        assertFalse(environment.copy(redirectUri = "tab.aid.app://oauth/callback").config.isConfigured)
        // An https redirect is a web client, not this app; it would also be capturable by any
        // app that can register the host.
        assertFalse(environment.copy(redirectUri = "https://identity.ace-base.cc/oauth/callback").config.isConfigured)
        assertFalse(environment.copy(redirectUri = "oauth/callback").config.isConfigured)
    }

    @Test
    fun issuerMustStayHttpsForProduction() {
        assertTrue(environment.issuer.startsWith("https://"))
    }
}
