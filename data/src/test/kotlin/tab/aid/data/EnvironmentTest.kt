package tab.aid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import tab.aid.core.AceIdConfig

/**
 * Environment wiring: the redirect URI must follow the SDK's URI rules and the
 * scope set must include what the refresh flow needs.
 */
class EnvironmentTest {

    private val environment = Environment(
        issuer = "https://identity.ace-base.cc",
        clientId = "public-client",
        redirectUri = "tab.aid.app:/oauth/callback",
    )

    @Test
    fun redirectUriIsTheInjectedValueNotADerivedPackageName() {
        // Debug and release redirect URIs are both sourced from BuildConfig and handed to
        // Environment verbatim; nothing should derive them from the package name, or a
        // release package name could silently stand in for a debug redirect.
        val release = Environment(
            issuer = "https://identity.ace-base.cc",
            clientId = "public-client",
            redirectUri = "tab.aid.app:/oauth/callback",
            applicationId = "tab.aid.app",
        )
        assertEquals("tab.aid.app:/oauth/callback", release.redirectUri)

        val debug = Environment(
            issuer = "https://identity.ace-base.cc",
            clientId = "public-client",
            redirectUri = "tab.aid.app.debug:/oauth/callback",
            applicationId = "tab.aid.app",
        )
        assertEquals("tab.aid.app.debug:/oauth/callback", debug.redirectUri)
        // A release package name must not leak into the debug redirect.
        assertNotEquals("tab.aid.app:/oauth/callback", debug.redirectUri)
    }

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
        // A blank client id is the obvious case; the rest must also fail isConfigured rather
        // than fail later inside the SDK, after the user has already tapped sign-in.
        assertFalse(environment.copy(clientId = "").config.isConfigured)
        assertFalse(environment.copy(scopes = "").config.isConfigured)
        assertFalse(environment.copy(issuer = "").config.isConfigured)
    }

    @Test
    fun redirectShapesThatMustBeRejected() {
        // The rejection rules belong to the domain guard AceIdConfig.isUsableRedirect; the
        // Environment only carries the URI it is given. Assert the rules against the guard.
        val rejected = listOf(
            "",
            "tab.aid.app:/",
            "tab.aid.app://oauth/callback",
            "https://identity.ace-base.cc/oauth/callback",
            "oauth/callback",
            "tab.aid.app:/oauth/callback#fragment",
        )
        rejected.forEach { uri ->
            assertFalse("$uri should be rejected", AceIdConfig.isUsableRedirect(uri))
        }
    }

    @Test
    fun redirectShapesThatMustBeAccepted() {
        val accepted = listOf(
            "tab.aid.app:/oauth/callback",
            "tab.aid.app.debug:/oauth/callback",
        )
        accepted.forEach { uri ->
            assertTrue("$uri should be accepted", AceIdConfig.isUsableRedirect(uri))
        }
    }

    @Test
    fun issuerMustStayHttpsForProduction() {
        assertTrue(environment.issuer.startsWith("https://"))
    }
}
