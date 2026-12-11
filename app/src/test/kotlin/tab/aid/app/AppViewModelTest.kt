package tab.aid.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tab.aid.app.ui.AppViewModel
import tab.aid.core.AceFailure
import tab.aid.core.ClaimCache
import tab.aid.core.FailureKind
import tab.aid.core.SessionStatus

/**
 * Authentication-flow tests for the app-level ViewModel.
 *
 * These cover the states that break identity apps in practice: a launch with a
 * pending browser redirect, a rejected callback, an expired session that is
 * recoverable, and a sign-out that must always clear local state.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun launchRestoresAnExistingSession() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.launching)
        assertTrue(state.status is SessionStatus.SignedIn)
        assertEquals("user-1", (state.status as SessionStatus.SignedIn).account.subject)
    }

    @Test
    fun missingClientIdShowsConfigurationInsteadOfStartingABrowser() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(config = FakeSessionRepository().config.copy(clientId = ""))
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.misconfigured)
        assertFalse(viewModel.state.value.launching)

        viewModel.signIn()
        advanceUntilIdle()
        // No authorization attempt was made.
        assertEquals(null, sessions.signInOptions)
    }

    @Test
    fun signInForwardsTheLoginHintToTheSdk() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.signIn(loginHint = "yash@example.test")
        advanceUntilIdle()

        assertEquals("yash@example.test", sessions.signInOptions?.loginHint)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
        assertFalse(viewModel.state.value.signingIn)
    }

    @Test
    fun reauthenticateAsksTheServiceForLoginRatherThanSilentlyRefreshing() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.reauthenticate()
        advanceUntilIdle()

        // A fresh assertion has to happen in the browser, so the SDK is asked with a
        // login prompt instead of a background refresh.
        assertEquals("login", sessions.signInOptions?.prompt)
        assertFalse(viewModel.state.value.signingIn)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
        // The session returned by signIn() is the new claim set; a follow-up UserInfo
        // read would be a second round trip for the same answer.
        assertEquals(0, sessions.refreshProfileCalls)
    }

    @Test
    fun aFailedReauthenticationKeepsTheExistingSessionUsable() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash)).apply {
            signInError = AceFailure.Offline()
        }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.reauthenticate()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.signingIn)
        // "The issuer was unreachable" is not "you are signed out".
        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
    }

    @Test
    fun reauthenticateNeverOpensABrowserWhenTheClientIsUnconfigured() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(config = FakeSessionRepository().config.copy(clientId = ""))
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.reauthenticate()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.misconfigured)
        assertEquals(null, sessions.signInOptions)
    }

    @Test
    fun cancelledBrowserHandoffReturnsToIdleWithoutACrash() = runTest(dispatcher) {
        val sessions = FakeSessionRepository().apply { signInError = AceFailure.Unknown("cancelled") }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.signIn()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.signingIn)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedOut)
    }

    @Test
    fun aRejectedCallbackKeepsTheUserSignedOut() = runTest(dispatcher) {
        val sessions = FakeSessionRepository().apply { redirectError = AceFailure.SessionExpired() }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.handleRedirect("tab.aid.app:/oauth/callback?error=access_denied")
        advanceUntilIdle()

        assertEquals("tab.aid.app:/oauth/callback?error=access_denied", sessions.lastRedirectUri)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedOut)
        assertFalse(viewModel.state.value.signingIn)
    }

    @Test
    fun aValidCallbackSignsTheUserIn() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.handleRedirect("tab.aid.app:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
    }

    @Test
    fun anExpiredSessionIsRecoveredByRefreshingTheProfile() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.NeedsRefresh)
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
    }

    @Test
    fun anExpiredSessionWithARejectedRefreshEndsTheSession() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.NeedsRefresh).apply {
            refreshProfileError = AceFailure.SessionExpired()
        }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.status is SessionStatus.SignedOut)
    }

    @Test
    fun aTemporaryFailureKeepsTheSessionRatherThanSigningTheUserOut() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.NeedsRefresh).apply {
            refreshProfileError = AceFailure.Offline()
        }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.status is SessionStatus.NeedsRefresh)
    }

    @Test
    fun aLocallyRejectedSessionReturnsToSignInWithoutAnExtraRoundTrip() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.signOutLocally()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.status is SessionStatus.SignedOut)
    }

    @Test
    fun signingOutAlwaysClearsLocalStateEvenIfRevocationFails() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.signOut()
        advanceUntilIdle()

        assertEquals(1, sessions.signOutCalls)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedOut)
        assertFalse(viewModel.state.value.signingOut)
    }

    @Test
    fun signOutDropsTheCachedClaimsSoNoAccountLeaksIntoTheNextSession() = runTest(dispatcher) {
        val claims = ClaimCache(now = { 0L }, scope = backgroundScope)
        claims.put(TestAccounts.yash)
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val viewModel = AppViewModel(sessions, claims = claims)
        advanceUntilIdle()
        assertEquals(TestAccounts.yash, claims.peek())

        viewModel.signOut()
        advanceUntilIdle()

        assertEquals(null, claims.peek())
        assertEquals(1, sessions.signOutCalls)
    }

    @Test
    fun aRejectedTokenAlsoDropsTheCachedClaims() = runTest(dispatcher) {
        val claims = ClaimCache(now = { 0L }, scope = backgroundScope)
        claims.put(TestAccounts.yash)
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val viewModel = AppViewModel(sessions, claims = claims)
        advanceUntilIdle()

        viewModel.signOutLocally()
        advanceUntilIdle()

        assertEquals(null, claims.peek())
        assertFalse(viewModel.state.value.status is SessionStatus.SignedIn)
    }

    @Test
    fun aMessageEmittedBeforeAnyoneCollectsIsStillDelivered() = runTest(dispatcher) {
        // A rejected callback lands while the Activity is being recreated. With no
        // replay, the user saw nothing and had no idea the sign-in failed.
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.notifySessionEnded()

        val received = mutableListOf<AppViewModel.AppEvent>()
        val job = backgroundScope.launch { viewModel.messages.collect { received += it } }
        advanceUntilIdle()
        job.cancel()

        // The event names the kind; the wording is resolved by the screen, so a test of
        // the view model asserts what it actually decides rather than English copy.
        assertEquals(
            listOf(AppViewModel.AppEvent.Failed(FailureKind.SessionExpired)),
            received,
        )
    }

    @Test
    fun aRejectedCallbackIsItsOwnEventNotAGenericFailure() = runTest(dispatcher) {
        // A callback the SDK would not accept is an answered sign-in that failed. Telling the
        // user "something went wrong" right after they finished a sign-in is the wrong
        // sentence; the event has to say what happened, and it must reach the user at all —
        // this path used to emit onto a flow nobody collected.
        val sessions = FakeSessionRepository().apply { redirectError = AceFailure.SessionExpired() }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        val received = mutableListOf<AppViewModel.AppEvent>()
        val job = backgroundScope.launch { viewModel.messages.collect { received += it } }
        advanceUntilIdle()

        viewModel.handleRedirect("tab.aid.app:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()
        job.cancel()

        assertEquals(listOf(AppViewModel.AppEvent.RedirectRejected), received)
    }

    @Test
    fun aMisconfiguredCallbackStillReportsTheConfigurationDetail() = runTest(dispatcher) {
        // Configuration is the one kind that must keep its own message: it names the property
        // to set, which no generic sentence can do.
        val sessions = FakeSessionRepository().apply {
            redirectError = AceFailure.Configuration("Set ACE_ID_CLIENT_ID for this build type.")
        }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        val received = mutableListOf<AppViewModel.AppEvent>()
        val job = backgroundScope.launch { viewModel.messages.collect { received += it } }
        advanceUntilIdle()

        viewModel.handleRedirect("tab.aid.app:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()
        job.cancel()

        assertEquals(
            listOf(AppViewModel.AppEvent.Message("Set ACE_ID_CLIENT_ID for this build type.")),
            received,
        )
    }

    @Test
    fun clearingAMessageStopsItBeingReplayedOnTheNextVisit() = runTest(dispatcher) {
        val viewModel = AppViewModel(FakeSessionRepository(initial = SessionStatus.SignedOut))
        advanceUntilIdle()
        viewModel.notifySessionEnded()
        viewModel.clearMessage()

        val received = mutableListOf<AppViewModel.AppEvent>()
        val job = backgroundScope.launch { viewModel.messages.collect { received += it } }
        advanceUntilIdle()
        job.cancel()

        assertEquals(emptyList<AppViewModel.AppEvent>(), received)
    }

    @Test
    fun aHandoffStillFreshIsLeftAloneWhenTheAppReturns() = runTest(dispatcher) {
        // The browser may still be finishing. Returning to the app a second after the
        // handoff began must not cancel a sign-in the user is about to complete.
        val sessions = FakeSessionRepository(
            initial = SessionStatus.SignedOut,
            pendingAuthorization = true,
        )
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        sessions.signInGate = CompletableDeferred()
        viewModel.signIn()
        advanceUntilIdle()

        viewModel.onReturnedToForeground()

        assertTrue(viewModel.state.value.signingIn)
        assertEquals(0, sessions.cancelSignInCalls)
    }

    @Test
    fun anAbandonedHandoffIsRetiredOnceThePatienceWindowPasses() = runTest(dispatcher) {
        // The SDK keeps a transaction alive for ten minutes and cancelLogin() does not
        // resume the suspended login, so a deadline is the only state the app can promise.
        val sessions = FakeSessionRepository(
            initial = SessionStatus.SignedOut,
            pendingAuthorization = true,
        )
        var now = 0L
        val viewModel = AppViewModel(sessions, clock = { now })
        advanceUntilIdle()

        sessions.signInGate = CompletableDeferred()
        viewModel.signIn()
        advanceUntilIdle()

        // The flow of time is one of the inputs here, so the test advances it instead of
        // sleeping for two minutes.
        now = AppViewModel.SIGN_IN_PATIENCE_MILLIS + 1
        viewModel.onReturnedToForeground()

        assertFalse(viewModel.state.value.signingIn)
        assertEquals(1, sessions.cancelSignInCalls)
    }

    @Test
    fun aMessageEmittedBeforeAnyoneCollectsIsStillDelivered() = runTest(dispatcher) {
        // A rejected callback lands while the Activity is being recreated. With no
        // replay, the user saw nothing and had no idea the sign-in failed.
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.notifySessionEnded()

        val received = mutableListOf<AppViewModel.AppEvent>()
        val job = backgroundScope.launch { viewModel.messages.collect { received += it } }
        advanceUntilIdle()
        job.cancel()

        // The event names the kind; the wording is resolved by the screen, so a test of
        // the view model asserts what it actually decides rather than English copy.
        assertEquals(
            listOf(AppViewModel.AppEvent.Failed(FailureKind.SessionExpired)),
            received,
        )
    }

    @Test
    fun aRejectedCallbackIsItsOwnEventNotAGenericFailure() = runTest(dispatcher) {
        // A callback the SDK would not accept is an answered sign-in that failed. Telling the
        // user "something went wrong" right after they finished a sign-in is the wrong
        // sentence; the event has to say what happened, and it must reach the user at all —
        // this path used to emit onto a flow nobody collected.
        val sessions = FakeSessionRepository().apply { redirectError = AceFailure.SessionExpired() }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        val received = mutableListOf<AppViewModel.AppEvent>()
        val job = backgroundScope.launch { viewModel.messages.collect { received += it } }
        advanceUntilIdle()

        viewModel.handleRedirect("tab.aid.app:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()
        job.cancel()

        assertEquals(listOf(AppViewModel.AppEvent.RedirectRejected), received)
    }

    @Test
    fun aMisconfiguredCallbackStillReportsTheConfigurationDetail() = runTest(dispatcher) {
        // Configuration is the one kind that must keep its own message: it names the property
        // to set, which no generic sentence can do.
        val sessions = FakeSessionRepository().apply {
            redirectError = AceFailure.Configuration("Set ACE_ID_CLIENT_ID for this build type.")
        }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        val received = mutableListOf<AppViewModel.AppEvent>()
        val job = backgroundScope.launch { viewModel.messages.collect { received += it } }
        advanceUntilIdle()

        viewModel.handleRedirect("tab.aid.app:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()
        job.cancel()

        assertEquals(
            listOf(AppViewModel.AppEvent.Message("Set ACE_ID_CLIENT_ID for this build type.")),
            received,
        )
    }

    @Test
    fun clearingAMessageStopsItBeingReplayedOnTheNextVisit() = runTest(dispatcher) {
        val viewModel = AppViewModel(FakeSessionRepository(initial = SessionStatus.SignedOut))
        advanceUntilIdle()
        viewModel.notifySessionEnded()
        viewModel.clearMessage()

        val received = mutableListOf<AppViewModel.AppEvent>()
        val job = backgroundScope.launch { viewModel.messages.collect { received += it } }
        advanceUntilIdle()
        job.cancel()

        assertEquals(emptyList<AppViewModel.AppEvent>(), received)
    }

    @Test
    fun returningFromAnAbandonedBrowserHandoffStopsWaiting() = runTest(dispatcher) {
        // The user pressed the primary button, went to the Custom Tab, and came back with
        // Back. Nothing else clears signingIn, so the button used to wait forever.
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        sessions.signInGate = CompletableDeferred()
        viewModel.signIn()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.signingIn)

        sessions.pendingAuthorization = false
        viewModel.onReturnedToForeground()

        assertFalse(viewModel.state.value.signingIn)
        assertEquals(1, sessions.cancelSignInCalls)
    }

    @Test
    fun aHandoffStillInTheBrowserKeepsTheButtonWaiting() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(
            initial = SessionStatus.SignedOut,
            pendingAuthorization = true,
        )
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        sessions.signInGate = CompletableDeferred()
        viewModel.signIn()
        advanceUntilIdle()

        viewModel.onReturnedToForeground()

        // The browser still owns the authorization; cancelling it here would invalidate
        // the code the user is about to return with.
        assertTrue(viewModel.state.value.signingIn)
        assertEquals(0, sessions.cancelSignInCalls)
    }
}
