package app.tab.aid

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
import app.tab.aid.ui.AppViewModel
import app.tab.aid.ui.SilentSignInGate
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

    /**
     * The messages the flow replays to the *next* collector.
     *
     * This is the contract AppViewModel documents: replay = 1 exists so a message emitted
     * while the Activity is being recreated reaches whoever collects next. The tests used
     * to start a collector in backgroundScope and then assert on what it had seen — but
     * under StandardTestDispatcher that collector had not run yet, so the list was empty
     * even though the emission was in the replay cache (a diagnostic printed
     * `replayProbe=[RedirectRejected]` while `received=[]`). Collecting directly asserts the
     * thing the app relies on instead of a race with the scheduler.
     */
    private suspend fun replayed(viewModel: AppViewModel, count: Int = 1): List<AppViewModel.AppEvent> =
        withTimeoutOrNull(1_000) { viewModel.messages.take(count).toList() }.orEmpty()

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
    fun aPendingDeviceSignInResumesAtLaunchAndSaysSo() = runTest(dispatcher) {
        // The app was killed while the person approved the code in a browser: the launch
        // resumes the poll, the session lands, and the notification is raised once.
        val sessions = FakeSessionRepository()
        sessions.pendingDevice = FakeSessionRepository().deviceAuthorization
        var approved = 0
        val viewModel = AppViewModel(sessions, onDeviceSignInApproved = { approved += 1 })
        advanceUntilIdle()

        assertEquals(1, sessions.deviceAwaitCalls)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
        assertEquals(1, approved)
    }

    @Test
    fun aFailedResumeDoesNotRaiseTheNotification() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        sessions.pendingDevice = FakeSessionRepository().deviceAuthorization
        sessions.deviceAwaitError = AceFailure.Offline()
        var approved = 0
        val viewModel = AppViewModel(sessions, onDeviceSignInApproved = { approved += 1 })
        advanceUntilIdle()

        assertEquals(0, approved)
        assertFalse(viewModel.state.value.status is SessionStatus.SignedIn)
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
    fun foregroundReturnDoesNotCancelWhileTheSdkIsStillStarting() = runTest(dispatcher) {
        // The SDK discovers the issuer before it writes its encrypted transaction. A quick
        // foreground callback can therefore observe no transaction even though login() is
        // actively starting; that must not be treated as an abandoned handoff.
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut, pendingAuthorization = false)
        var now = 10_000L
        val viewModel = AppViewModel(sessions, clock = { now })
        advanceUntilIdle()

        sessions.signInGate = CompletableDeferred()
        viewModel.signIn()
        advanceUntilIdle()
        now += 1
        viewModel.onReturnedToForeground()

        assertTrue(viewModel.state.value.signingIn)
        assertEquals(0, sessions.cancelSignInCalls)
    }

    @Test
    fun aCallbackFailureIsNotOverwrittenByTheSuspendedLoginFailure() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut).apply {
            signInGate = CompletableDeferred()
            signInError = AceFailure.Unknown("Duplicate SDK callback failure")
            redirectError = AceFailure.SessionExpired()
        }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.signIn()
        advanceUntilIdle()
        viewModel.handleRedirect("app.tab.aid:/oauth/callback?error=access_denied")
        advanceUntilIdle()
        sessions.signInGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(AppViewModel.AppEvent.RedirectRejected), replayed(viewModel))
        assertFalse(viewModel.state.value.signingIn)
    }

    @Test
    fun aMismatchedCallbackDoesNotCancelAnAuthorizationStillInProgress() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(
            initial = SessionStatus.SignedOut,
            pendingAuthorization = true,
        ).apply {
            signInGate = CompletableDeferred()
            redirectError = AceFailure.Unknown("Authorization state does not match")
        }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.signIn()
        advanceUntilIdle()
        viewModel.handleRedirect("app.tab.aid:/oauth/callback?code=forged&state=forged")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.signingIn)
        assertEquals(listOf(AppViewModel.AppEvent.RedirectRejected), replayed(viewModel))
        assertEquals(0, sessions.cancelSignInCalls)
    }

    @Test
    fun aColdStartCallbackCannotBeOverwrittenBySessionRestore() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(
            initial = SessionStatus.SignedOut,
            pendingAuthorization = true,
        )
        val viewModel = AppViewModel(sessions)

        // onCreate consumes the callback before the scheduled restore runs.
        viewModel.handleRedirect("app.tab.aid:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()

        assertFalse(viewModel.state.value.launching)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
        assertEquals(listOf(AppViewModel.AppEvent.Done.SignedIn), replayed(viewModel))
    }

    @Test
    fun aRejectedColdStartCallbackDoesNotSuppressAnExistingSessionRestore() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash)).apply {
            restoreGate = CompletableDeferred()
            redirectError = AceFailure.Unknown("No pending authorization transaction")
        }
        val viewModel = AppViewModel(sessions)
        runCurrent()
        assertEquals(1, sessions.restoreCalls)

        // The callback races the first restore and is rejected. A second restore must
        // recover the valid session rather than letting an untrusted deep link sign it out.
        viewModel.handleRedirect("app.tab.aid:/oauth/callback?code=orphan&state=orphan")
        advanceUntilIdle()
        assertEquals(2, sessions.restoreCalls)

        sessions.restoreGate?.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.launching)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
        assertEquals("user-1", (viewModel.state.value.status as SessionStatus.SignedIn).account.subject)
    }

    @Test
    fun aCallbackDuringLaunchNormalizationWinsOverTheOlderRestore() = runTest(dispatcher) {
        val callbackAccount = TestAccounts.yash.copy(subject = "user-2", displayName = "Callback account")
        val sessions = FakeSessionRepository(initial = SessionStatus.NeedsRefresh).apply {
            refreshProfileGate = CompletableDeferred()
            refreshProfileError = AceFailure.Offline()
            redirectResult = { SessionStatus.SignedIn(callbackAccount) }
        }
        val viewModel = AppViewModel(sessions)

        // Restore has completed, but normalise() is waiting for the old profile refresh.
        runCurrent()
        assertEquals(1, sessions.refreshProfileCalls)
        viewModel.handleRedirect("app.tab.aid:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()
        assertEquals(callbackAccount, (viewModel.state.value.status as SessionStatus.SignedIn).account)

        // Let the older restore finish last. It must not replace the callback's account.
        sessions.refreshProfileGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(callbackAccount, (viewModel.state.value.status as SessionStatus.SignedIn).account)
    }

    @Test
    fun coroutineCancellationIsNotReportedAsASignInFailure() = runTest(dispatcher) {
        val sessions = FakeSessionRepository().apply {
            signInError = kotlinx.coroutines.CancellationException("ViewModel cleared")
        }
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.signIn()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.signingIn)
        assertTrue(viewModel.messages.replayCache.isEmpty())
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

        viewModel.handleRedirect("app.tab.aid:/oauth/callback?error=access_denied")
        advanceUntilIdle()

        assertEquals("app.tab.aid:/oauth/callback?error=access_denied", sessions.lastRedirectUri)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedOut)
        assertFalse(viewModel.state.value.signingIn)
    }

    @Test
    fun aValidCallbackSignsTheUserIn() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        val viewModel = AppViewModel(sessions)
        advanceUntilIdle()

        viewModel.handleRedirect("app.tab.aid:/oauth/callback?code=abc&state=xyz")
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

        // The event names the kind; the wording is resolved by the screen, so a test of
        // the view model asserts what it actually decides rather than English copy.
        assertEquals(
            listOf(AppViewModel.AppEvent.Failed(FailureKind.SessionExpired)),
            replayed(viewModel),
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

        viewModel.handleRedirect("app.tab.aid:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()

        assertEquals(listOf(AppViewModel.AppEvent.RedirectRejected), replayed(viewModel))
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

        viewModel.handleRedirect("app.tab.aid:/oauth/callback?code=abc&state=xyz")
        advanceUntilIdle()

        assertEquals(
            listOf(AppViewModel.AppEvent.Message("Set ACE_ID_CLIENT_ID for this build type.")),
            replayed(viewModel),
        )
    }

    @Test
    fun clearingAMessageStopsItBeingReplayedOnTheNextVisit() = runTest(dispatcher) {
        val viewModel = AppViewModel(FakeSessionRepository(initial = SessionStatus.SignedOut))
        advanceUntilIdle()
        viewModel.notifySessionEnded()
        viewModel.clearMessage()

        assertEquals(emptyList<AppViewModel.AppEvent>(), replayed(viewModel))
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
    fun aHandoffWithoutAPersistedTransactionWaitsForTheGracePeriod() = runTest(dispatcher) {
        // Discovery can still be running when the app briefly returns to the foreground.
        // Absence of the encrypted transaction is not enough evidence that the person
        // abandoned the browser; wait the full patience window before retiring the flow.
        val sessions = FakeSessionRepository(
            initial = SessionStatus.SignedOut,
            pendingAuthorization = false,
        )
        var now = 0L
        val viewModel = AppViewModel(sessions, clock = { now })
        advanceUntilIdle()

        sessions.signInGate = CompletableDeferred()
        viewModel.signIn()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.signingIn)

        viewModel.onReturnedToForeground()
        assertTrue(viewModel.state.value.signingIn)
        assertEquals(0, sessions.cancelSignInCalls)

        now = AppViewModel.SIGN_IN_PATIENCE_MILLIS + 1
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

    @Test
    fun aLaunchWithAWebSessionSignsInWithoutATap() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        val gate = FakeSilentGate(allow = true)
        val viewModel = AppViewModel(sessions, silentSignInGate = gate)
        advanceUntilIdle()

        // prompt=none is the whole mechanism: the provider answers from the browser's
        // session in one redirect.
        assertEquals("none", sessions.signInOptions?.prompt)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
        assertEquals(1, gate.recorded)
        assertEquals(1, gate.signedIn)
    }

    @Test
    fun theSilentAttemptWaitsForItsGate() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        val gate = FakeSilentGate(allow = false)
        val viewModel = AppViewModel(sessions, silentSignInGate = gate)
        advanceUntilIdle()

        // No browser tab on every launch: the gate says no, nothing opens.
        assertEquals(null, sessions.signInOptions)
        assertFalse(viewModel.state.value.signingIn)
        assertTrue(viewModel.state.value.status !is SessionStatus.SignedIn)
    }

    @Test
    fun aSilentAttemptWithNoWebSessionSaysNothing() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        sessions.signInError = AceFailure.SignInCancelled()
        val gate = FakeSilentGate(allow = true)
        val viewModel = AppViewModel(sessions, silentSignInGate = gate)
        advanceUntilIdle()

        // login_required is the ordinary answer, not an error to show.
        assertFalse(viewModel.state.value.signingIn)
        assertTrue(viewModel.state.value.status !is SessionStatus.SignedIn)
        assertTrue(replayed(viewModel, 1).isEmpty())
    }

    @Test
    fun signingOutTurnsTheSilentAttemptOff() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val gate = FakeSilentGate(allow = true)
        val viewModel = AppViewModel(sessions, silentSignInGate = gate)
        advanceUntilIdle()

        viewModel.signOut()
        advanceUntilIdle()

        // Otherwise the next launch would find the web session and sign straight back in.
        assertEquals(1, gate.signedOut)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedOut)
    }

    @Test
    fun theSheetIsOfferedWhenTheSilentAttemptFails() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        sessions.signInError = AceFailure.SignInCancelled()
        val viewModel = AppViewModel(sessions, silentSignInGate = FakeSilentGate(allow = true))
        advanceUntilIdle()

        // No web session: nothing to say, but the ways to sign in are offered.
        assertTrue(viewModel.state.value.offerSignInSheet)
        assertTrue(replayed(viewModel, 1).isEmpty())

        viewModel.dismissSignInSheet()
        assertFalse(viewModel.state.value.offerSignInSheet)
    }

    @Test
    fun theSheetIsOfferedWhenTheGateHoldsTheAttemptBack() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        val viewModel = AppViewModel(sessions, silentSignInGate = FakeSilentGate(allow = false))
        advanceUntilIdle()

        assertEquals(null, sessions.signInOptions)
        assertTrue(viewModel.state.value.offerSignInSheet)
    }

    @Test
    fun aSuccessfulSilentSignInOffersNoSheet() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        val viewModel = AppViewModel(sessions, silentSignInGate = FakeSilentGate(allow = true))
        advanceUntilIdle()

        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
        assertFalse(viewModel.state.value.offerSignInSheet)
    }

    @Test
    fun takingASignInFromTheSheetClosesIt() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedOut)
        val viewModel = AppViewModel(sessions, silentSignInGate = FakeSilentGate(allow = false))
        advanceUntilIdle()
        assertTrue(viewModel.state.value.offerSignInSheet)

        viewModel.signIn()
        runCurrent()

        // The sheet is gone the moment a choice starts a sign-in; the sign-in screen's
        // own state takes over from there.
        assertFalse(viewModel.state.value.offerSignInSheet)
        assertTrue(viewModel.state.value.status is SessionStatus.SignedIn)
    }

    private class FakeSilentGate(var allow: Boolean) : SilentSignInGate {
        var recorded = 0
        var signedOut = 0
        var signedIn = 0

        override suspend fun shouldAttempt(nowMillis: Long): Boolean = allow
        override suspend fun recordAttempt(nowMillis: Long) {
            recorded += 1
        }
        override suspend fun onSignedOut() {
            signedOut += 1
        }
        override suspend fun onSignedIn() {
            signedIn += 1
        }
    }
}
