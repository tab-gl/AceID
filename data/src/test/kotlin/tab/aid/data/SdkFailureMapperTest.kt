package tab.aid.data

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind
import tab.aid.sdk.AidException
import tab.aid.sdk.AidTokenEndpointException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class SdkFailureMapperTest {

    @Test
    fun accessDeniedIsAnExpectedSignInCancellation() {
        val failure = SdkFailureMapper.map(AidException("OIDC authorization failed: access_denied"))

        assertEquals(FailureKind.SignInCancelled, failure.kind)
    }

    @Test
    fun providerDescriptionsAndUnknownErrorCodesAreNeverShownVerbatim() {
        val failure = SdkFailureMapper.map(
            AidException("OIDC authorization failed: attacker-controlled-value"),
        )

        assertEquals(FailureKind.Unknown, failure.kind)
        assertEquals(AceFailure.Unknown.DEFAULT_MESSAGE, failure.message)
        assertTrue(!failure.message.contains("attacker-controlled-value"))
    }

    @Test
    fun wrappedNetworkFailuresKeepTheirActionableKinds() {
        val offline = SdkFailureMapper.map(
            AidException("Failed to fetch OIDC discovery document", UnknownHostException("private host")),
        )
        val timeout = SdkFailureMapper.map(
            AidException("OIDC token request failed", SocketTimeoutException("timed out")),
        )

        assertEquals(FailureKind.Offline, offline.kind)
        assertEquals(FailureKind.Timeout, timeout.kind)
    }

    @Test
    fun tokenHttpStatusesMapToTheCorrectFailureRatherThanOneGenericError() {
        val forbidden = SdkFailureMapper.map(AidException("OIDC token request failed: HTTP 403"))
        val invalidClient = SdkFailureMapper.map(
            AidTokenEndpointException("invalid_client", "OIDC token request failed: HTTP 401"),
        )
        val authorizationInvalidClient = SdkFailureMapper.map(
            AidException("OIDC authorization failed: invalid_client"),
        )
        val invalidGrant = SdkFailureMapper.map(
            AidTokenEndpointException("invalid_grant", "OIDC token request failed: HTTP 403"),
        )
        val limited = SdkFailureMapper.map(
            AidTokenEndpointException("slow_down", "OIDC token request failed: HTTP 429"),
        )
        val server = SdkFailureMapper.map(
            AidTokenEndpointException("server_error", "OIDC token request failed: HTTP 503"),
        )

        assertEquals(FailureKind.NotPermitted, forbidden.kind)
        assertEquals(FailureKind.Configuration, invalidClient.kind)
        assertEquals(FailureKind.Configuration, authorizationInvalidClient.kind)
        assertEquals(FailureKind.SessionExpired, invalidGrant.kind)
        assertEquals(FailureKind.RateLimited, limited.kind)
        assertEquals(FailureKind.ServerError, server.kind)
    }

    @Test
    fun aMissingClassIsAConfigurationFailureNotAGenericError() {
        // The sign-in used to throw NoClassDefFoundError for androidx.browser (a flatDir
        // AAR brings no transitive dependencies) and the user saw the generic banner.
        val missing = SdkFailureMapper.map(NoClassDefFoundError("androidx/browser/customtabs/CustomTabsIntent"))
        val linked = SdkFailureMapper.map(
            AidException("An Ace ID login failed", NoSuchMethodError("launchUrl")),
        )

        assertEquals(FailureKind.Configuration, missing.kind)
        assertEquals(FailureKind.Configuration, linked.kind)
    }

    @Test
    fun aDeviceWithoutABrowserIsToldSoInsteadOfTryAgain() {
        val failure = SdkFailureMapper.map(
            android.content.ActivityNotFoundException("No activity to handle CustomTabsIntent"),
        )

        assertEquals(FailureKind.Unknown, failure.kind)
        assertTrue(failure.message.contains("browser", ignoreCase = true))
        assertTrue(failure.message != AceFailure.Unknown.DEFAULT_MESSAGE)
    }

    @Test
    fun coroutineCancellationIsPropagatedWithoutBeingMapped() {
        val cancellation = CancellationException("caller left")
        val caught = try {
            SdkFailureMapper.map(cancellation)
            null
        } catch (error: CancellationException) {
            error
        }

        assertSame(cancellation, caught)
    }
}
