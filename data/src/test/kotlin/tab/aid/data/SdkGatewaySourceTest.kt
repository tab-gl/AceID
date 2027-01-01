package tab.aid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the SDK gateway contract without needing a device.
 *
 * The gateway is the one class that touches tokens, so its safety properties are
 * asserted against the source: no logging call may pass token material, and the
 * only token accessor must return a value rather than persist one.
 */
class SdkGatewaySourceTest {

    private val source = listOf(
        // Gradle runs unit tests from the module directory; IDE runners often use the root.
        File("src/main/kotlin/tab/aid/data/AceIdSdkSessionRepository.kt"),
        File("data/src/main/kotlin/tab/aid/data/AceIdSdkSessionRepository.kt"),
    ).firstOrNull { it.exists() } ?: error("Gateway source not found")

    @Test
    fun theGatewayNeverLogs() {
        val text = source.readText()
        assertTrue("Gateway must not log token material", !text.contains("Log."))
        assertTrue(!text.contains("println("))
    }

    @Test
    fun theGatewayDoesNotPersistTokensOutsideTheSdk() {
        val text = source.readText()
        assertTrue(!text.contains("SharedPreferences"))
        assertTrue(!text.contains("DataStore"))
        assertTrue(!text.contains("File("))
    }

    @Test
    fun signOutRevokesBeforeClearingTheSession() {
        val text = source.readText()
        val revoke = text.indexOf("api.revoke")
        val clear = text.indexOf("sdk.signOut")
        assertTrue("Revocation must happen before the session is cleared", revoke in 0 until clear)
    }

    @Test
    fun aSignInReplacesTheCacheAtomically() {
        // The browser has its own session, so sign-in can legitimately come back as a
        // different account while the process still holds the previous one's cache.
        // Replace, not invalidate-then-put: the pair left a window in which a fetch still
        // in flight for the previous account could be stored after the new one, and in
        // which the old account could be read back in between.
        val text = source.readText()
        // Junit's assertEquals selected the (String, Long, Long) overload here and failed to
        // resolve; the count is converted explicitly rather than left to overload choice.
        val replacements = Regex("claims\\?\\.replace\\(signedIn\\.account\\)").findAll(text).count()
        assertEquals(
            // Two paths replace the cache: the redirect callback (which is also where the
            // browser sign-in lands while the PAR workaround is in place) and the device
            // grant. signIn() itself awaits the redirect instead of exchanging the code.
            "Every sign-in path (redirect callback, device grant) must replace the cache",
            2L,
            replacements.toLong(),
        )
        assertFalse(
            "invalidate-then-put must not come back: replace() is the atomic form",
            text.contains("claims?.putAsync(signedIn.account)"),
        )
    }
}
