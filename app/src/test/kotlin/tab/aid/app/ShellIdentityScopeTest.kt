package tab.aid.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import tab.aid.core.Account
import tab.aid.core.SessionStatus

/**
 * The shell keys its screens to the signed-in subject, and that must actually discard them.
 *
 * Why this is a test and not a comment: every screen composable asks for its ViewModel from
 * the `NavHost`'s store, and that store outlives a sign-out which never leaves the
 * composition — a rejected token, for instance. Signing in as a different person then reused
 * the previous account's `HomeViewModel`, including the name it had already loaded, until
 * something happened to refresh it. `AceIdApp` wraps the shell in `key(subject)`, which
 * disposes the old store; this pins the mechanism that makes that work, using only the
 * `ViewModelStore` API every lifecycle version has, so the test asserts behaviour rather
 * than whichever construction helper is current.
 */
class ShellIdentityScopeTest {

    private class ScreenViewModel : ViewModel() {
        var loads = 0
    }

    private fun request(store: ViewModelStore): ScreenViewModel =
        ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    (ScreenViewModel().also { it.loads++ }) as T
            },
        )[ScreenViewModel::class.java]

    @Test
    fun aNewIdentityGetsANewScreenViewModel() {
        val first = ViewModelStore()
        val a = request(first)
        assertSame("the same owner must reuse its ViewModel", a, request(first))

        // The subject changed, so AceIdApp composes a new `key(...)`: the old store is
        // disposed and the new content gets a store of its own.
        first.clear()
        val b = request(ViewModelStore())

        assertNotSame(a, b)
        assertTrue("the new identity must start from an empty screen", b.loads == 1)
    }

    @Test
    fun theSameIdentityKeepsItsScreenState() {
        // Keying must not defeat the reason the dashboard ViewModel lives at shell scope:
        // tab switches within one session keep Home's already-loaded state.
        val store = ViewModelStore()
        val first = request(store)
        first.loads = 7
        assertSame(first, request(store))
        assertTrue(first.loads == 7)
    }

    @Test
    fun theKeyIsTheSubjectSoBothSignOutAndASwitchChangeIt() {
        // Only `subject` is required; the optional fields are what the stale screen showed.
        val yash = Account(subject = "subject-1", displayName = "Yash", email = null, username = null, pictureUrl = null)
        val someoneElse = Account(subject = "subject-2", displayName = "Someone else", email = null, username = null, pictureUrl = null)

        fun keyFor(status: SessionStatus): String =
            (status as? SessionStatus.SignedIn)?.account?.subject.orEmpty()

        assertNotEquals(keyFor(SessionStatus.SignedIn(yash)), keyFor(SessionStatus.SignedIn(someoneElse)))
        // Signing out clears the key too, so the next sign-in is a new scope even if it is
        // the same person — nothing from the previous session is allowed to linger.
        assertNotEquals(keyFor(SessionStatus.SignedIn(yash)), keyFor(SessionStatus.SignedOut))
        assertEquals(keyFor(SessionStatus.SignedIn(yash)), keyFor(SessionStatus.SignedIn(yash)))
    }
}
