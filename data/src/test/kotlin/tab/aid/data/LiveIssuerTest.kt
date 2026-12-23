package tab.aid.data

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import tab.aid.core.ServiceHealth
import tab.aid.data.api.ApiFactory

/**
 * Opt-in live integration test against the real Ace ID issuer.
 *
 * It runs only when `ACE_ID_LIVE_TESTS=1`, because it needs outbound HTTPS to
 * `identity.ace-base.cc` and a live identity service. CI runs it on a schedule,
 * and developers can run it locally with that variable set.
 *
 * What it verifies without credentials:
 * - the issuer answers the documented public health routes;
 * - OIDC discovery documents the endpoints the SDK requires (authorization,
 *   token, UserInfo, JWKS) and PKCE S256.
 *
 * The authenticated calls (`/api/me*`) cannot be exercised without a user
 * session; they are covered by the contract tests against MockWebServer.
 */
class LiveIssuerTest {

    private val issuer = System.getenv("ACE_ID_ISSUER") ?: "https://identity.ace-base.cc"

    @Test
    fun issuerAdvertisesAConsistentOidcDocument() = runTest {
        val enabled = System.getenv("ACE_ID_LIVE_TESTS") == "1"
        assumeTrue("Set ACE_ID_LIVE_TESTS=1 to run live issuer checks", enabled)

        val document = fetch("$issuer/.well-known/openid-configuration")
        // Parse the document instead of grepping raw text: a substring match would pass even
        // for an error page that happens to mention these words.
        val discovery = DISCOVERY_JSON.decodeFromString(OidcDiscovery.serializer(), document)
        assertTrue("authorization_endpoint missing", discovery.authorizationEndpoint.isNotBlank())
        assertTrue("token_endpoint missing", discovery.tokenEndpoint.isNotBlank())
        assertTrue("userinfo_endpoint missing", discovery.userinfoEndpoint.isNotBlank())
        assertTrue("jwks_uri missing", discovery.jwksUri.isNotBlank())
        // The discovered issuer must equal the configured one byte for byte.
        assertEquals("issuer mismatch", issuer, discovery.issuer)
        assertTrue("PKCE S256 not advertised", discovery.codeChallengeMethods.contains("S256"))
    }

    @Test
    fun publicHealthRoutesAnswer() = runTest {
        val enabled = System.getenv("ACE_ID_LIVE_TESTS") == "1"
        assumeTrue("Set ACE_ID_LIVE_TESTS=1 to run live issuer checks", enabled)

        val repository = AceAccountRepository(
            api = ApiFactory.create(issuer, ApiFactory.okHttpClient(debug = false)),
            tokenProvider = { "unused-for-public-routes" },
        )
        val status = repository.serviceStatus()
        assertTrue(
            "Expected the identity service to be reachable, got ${status.health}",
            status.health == ServiceHealth.Operational || status.health == ServiceHealth.Degraded,
        )
    }

    private fun fetch(url: String): String {
        val connection = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
        }
        return connection.inputStream.bufferedReader().use { it.readText() }.also { connection.disconnect() }
    }
}

/** Minimal OIDC discovery shape; only the fields this test asserts on. */
@Serializable
private data class OidcDiscovery(
    @SerialName("issuer") val issuer: String = "",
    @SerialName("authorization_endpoint") val authorizationEndpoint: String = "",
    @SerialName("token_endpoint") val tokenEndpoint: String = "",
    @SerialName("userinfo_endpoint") val userinfoEndpoint: String = "",
    @SerialName("jwks_uri") val jwksUri: String = "",
    @SerialName("code_challenge_methods_supported") val codeChallengeMethods: List<String> = emptyList(),
)

/** Shared tolerant parser (the production client uses the same lenient Json instance). */
private val DISCOVERY_JSON: Json = ApiFactory.json
