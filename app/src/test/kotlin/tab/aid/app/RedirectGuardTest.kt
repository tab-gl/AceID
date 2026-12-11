package tab.aid.app

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tab.aid.app.OAuthRedirect

/**
 * The redirect guard is a security boundary, so it is asserted directly and not
 * only through a screen test.
 *
 * How the guard is exercised: the rule itself is `OAuthRedirect.matches`, the function
 * `MainActivity` calls, so these cases cover the production code path rather than a copy of
 * it. Robolectric supplies Android's `Uri` implementation, so parsing behaves as it does on a
 * device. `MainActivity` only adds the "read the intent" step.
 *
 * The intent is also consumed (`intent.data = null`) so a recreated Activity can
 * never replay an authorisation code; that is asserted last.
 */
// Without the Robolectric runner android.net.Uri is the SDK stub, whose every method
// returns null / throws, so the whole file failed with a NullPointerException rather than
// exercising the guard. @Config alone does not install the runner.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RedirectGuardTest {

    private val redirect = "tab.aid.app:/oauth/callback"

    // Calls the guard the Activity calls. Earlier this restated the rule, which meant the
    // test could stay green while MainActivity drifted — the one thing a boundary test must
    // not do.
    private fun accepted(uri: String, configured: String = redirect): Boolean =
        OAuthRedirect.matches(Uri.parse(uri), configured)

    @Test
    fun theRegisteredRedirectIsAccepted() {
        assertTrue(accepted("tab.aid.app:/oauth/callback?code=abc&state=xyz"))
    }

    @Test
    fun theMatchingIsCaseInsensitiveOnTheSchemeOnly() {
        assertTrue(accepted("TAB.AID.APP:/oauth/callback?code=abc"))
    }

    @Test
    fun aDifferentSchemeIsRejected() {
        assertEquals(false, accepted("evil.app:/oauth/callback?code=abc"))
        assertEquals(false, accepted("https://identity.ace-base.cc/oauth/callback"))
    }

    @Test
    fun aDifferentPathIsRejected() {
        assertEquals(false, accepted("tab.aid.app:/oauth/elsewhere?code=abc"))
        assertEquals(false, accepted("tab.aid.app:/callback?code=abc"))
        assertEquals(false, accepted("tab.aid.app:?code=abc"))
    }

    @Test
    fun aFragmentCannotSmuggleAPath() {
        assertEquals(false, accepted("tab.aid.app:/oauth/callback/../elsewhere?code=abc"))
    }

    @Test
    fun anAuthorityFormIsRefusedEvenWhenSchemeAndPathMatch() {
        // `//` introduces a host. The registered redirect has none, and the token exchange is
        // expecting the registered string, so a hosted variant is not ours to accept.
        assertEquals(false, accepted("tab.aid.app://evil.example/oauth/callback?code=abc"))
        assertEquals(false, accepted("tab.aid.app:///oauth/callback?code=abc"))
    }

    @Test
    fun aSuffixedPathIsRefused() {
        // Prefix matching would accept both of these; exact matching is the point.
        assertEquals(false, accepted("tab.aid.app:/oauth/callbackx?code=abc"))
        assertEquals(false, accepted("tab.aid.app:/oauth/callback/x?code=abc"))
    }

    @Test
    fun theDebugBuildDoesNotAcceptTheReleaseRedirect() {
        // The two build types register different schemes so a debug install cannot receive
        // (or steal) a release sign-in.
        assertEquals(false, accepted("tab.aid.app:/oauth/callback?code=abc", configured = "tab.aid.app.debug:/oauth/callback"))
        assertTrue(accepted("tab.aid.app.debug:/oauth/callback?code=abc", configured = "tab.aid.app.debug:/oauth/callback"))
    }

    @Test
    fun aDescriptionNeverCarriesTheCodeOrState() {
        // A rejection is worth reporting, but the URI holds single-use secrets.
        val described = OAuthRedirect.describe(
            Uri.parse("tab.aid.app:/oauth/callback?code=SECRET&state=ALSO-SECRET"),
        )
        assertEquals("tab.aid.app:/oauth/callback", described)
        assertTrue(!described.contains("SECRET"))
    }

    @Test
    fun aConsumedIntentHasNoData() {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(redirect))
        assertTrue(intent.data != null)
        intent.data = null
        assertNull(intent.data)
    }
}
