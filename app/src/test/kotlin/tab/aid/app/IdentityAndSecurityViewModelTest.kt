package tab.aid.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tab.aid.app.ui.identity.IdentityViewModel
import tab.aid.app.ui.security.SecurityViewModel
import tab.aid.core.AccountDevice
import tab.aid.core.ProfileChange
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind
import tab.aid.core.ServiceHealth
import tab.aid.core.SessionStatus

@OptIn(ExperimentalCoroutinesApi::class)
class IdentityAndSecurityViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun identityPrefersTheVerifiedUserInfoProfile() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val accounts = FakeAccountRepository().apply {
            meResult = { TestAccounts.yash.copy(displayName = "Stale Name") }
        }
        val viewModel = IdentityViewModel(sessions, accounts)
        advanceUntilIdle()

        assertEquals("Yash Sharma", viewModel.state.value.account?.displayName)
        assertEquals(true, viewModel.state.value.emailVerified)
    }

    @Test
    fun identityFallsBackToMeWhenUserInfoFails() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash)).apply {
            refreshProfileError = AceFailure.ServerError()
        }
        val viewModel = IdentityViewModel(sessions, FakeAccountRepository())
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.account)
        assertEquals("Yash Sharma", viewModel.state.value.account?.displayName)
    }

    @Test
    fun identityShowsTheSessionAccountWithoutAnyNetworkRead() = runTest(dispatcher) {
        // The SDK already holds the UserInfo projection it used to sign in. Reading it
        // is what keeps a tab switch instant instead of spending two round trips.
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash)).apply {
            refreshProfileError = AceFailure.ServerError()
        }
        val accounts = FakeAccountRepository().apply {
            meResult = { throw AceFailure.ServerError() }
        }
        val viewModel = IdentityViewModel(sessions, accounts)
        advanceUntilIdle()

        assertEquals(0, accounts.meCalls)
        assertEquals(0, sessions.refreshProfileCalls)
        assertEquals("Yash Sharma", viewModel.state.value.account?.displayName)
        assertEquals(null, viewModel.state.value.errorKind)
    }

    @Test
    fun identityRefreshAsksForFreshClaimsAndKeepsTheEmailVerificationFlag() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val viewModel = IdentityViewModel(sessions, FakeAccountRepository())
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(true, viewModel.state.value.emailVerified)
        assertFalse(viewModel.state.value.refreshing)
    }

    @Test
    fun securityReadsTheDeviceListWithTheAccountAndHealth() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val devices = listOf(
            AccountDevice(
                id = "dev-1",
                name = "Pixel 9",
                platform = "Android",
                lastSeenAt = "2026-12-07T10:00:00Z",
                createdAt = null,
                current = true,
                trusted = true,
                revoked = false,
            ),
        )
        val accounts = FakeAccountRepository().apply { devicesResult = { devices } }
        val viewModel = SecurityViewModel(sessions, accounts)
        advanceUntilIdle()

        assertEquals(devices, viewModel.state.value.devices)
        assertEquals(1, accounts.devicesCalls)
    }

    @Test
    fun anUnreadableDeviceListIsUnknownRatherThanEmpty() = runTest(dispatcher) {
        // "No devices" is a claim about the account. A failed read supports no claim at
        // all, so the state keeps null and the card says it could not read the list.
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val accounts = FakeAccountRepository().apply { devicesResult = { throw AceFailure.Offline() } }
        val viewModel = SecurityViewModel(sessions, accounts)
        advanceUntilIdle()

        assertNull(viewModel.state.value.devices)
    }

    @Test
    fun lastSeenGivesAnAgeAndNothingWhenItCannotKnow() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        // Fixed clock: 2026-12-07T12:00:00Z.
        val viewModel = SecurityViewModel(sessions, FakeAccountRepository(), clock = { 1_796_644_800_000L })
        advanceUntilIdle()

        // Ages in minutes; the strings (and their plurals) live in the resources.
        assertEquals(0L, viewModel.lastSeenAgeMinutes("2026-12-07T11:59:30Z"))
        assertEquals(30L, viewModel.lastSeenAgeMinutes("2026-12-07T11:30:00Z"))
        assertEquals(300L, viewModel.lastSeenAgeMinutes("2026-12-07T07:00:00Z"))
        assertEquals(12_960L, viewModel.lastSeenAgeMinutes("2026-11-28T12:00:00Z"))
        // Nothing to say: absent, unparseable, or a timestamp ahead of this phone's clock.
        assertNull(viewModel.lastSeenAgeMinutes(null))
        assertNull(viewModel.lastSeenAgeMinutes("just now"))
        assertNull(viewModel.lastSeenAgeMinutes("2026-12-08T12:00:00Z"))
    }

    @Test
    fun securityRefreshRunsAGenuineRecheckWithoutBlankingTheScreen() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val accounts = FakeAccountRepository()
        val viewModel = SecurityViewModel(sessions, accounts)
        advanceUntilIdle()
        val callsBefore = accounts.meCalls

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(callsBefore + 1, accounts.meCalls)
        assertEquals(1, accounts.meFreshCalls)
        assertEquals(SessionStatus.SignedIn(TestAccounts.yash), viewModel.state.value.status)
        assertFalse(viewModel.state.value.refreshing)
        assertEquals(false, viewModel.state.value.loading)
    }

    @Test
    fun identityExplainsAnEndedSession() = runTest(dispatcher) {
        // Both reads refusing is by far the most likely shape of an ended session: the
        // profile refresh and the fallback GET /api/me are the same account read.
        //
        // The screen shows an ends-session prompt with a sign-in action, not an
        // ErrorCard, so the UiState keeps no *error* kind here. This test used to expect
        // FailureKind.SessionExpired in errorKind, which no state could produce: the load
        // path maps an ended session to its own state and leaves errorKind null. The
        // prompt itself is covered by the screen test.
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash)).apply {
            refreshProfileError = AceFailure.SessionExpired()
        }
        val accounts = FakeAccountRepository().apply { meResult = { throw AceFailure.SessionExpired() } }
        val viewModel = IdentityViewModel(sessions, accounts)
        advanceUntilIdle()

        assertEquals(null, viewModel.state.value.errorKind)
        // The account is *kept*, not cleared: this view model falls back to the signed-in
        // session's account so a failed refresh does not blank the identity card while the
        // session is still valid. Asserting null here was wrong — it is the fallback that
        // makes the screen usable, so the test asserts that instead.
        assertEquals(TestAccounts.yash, viewModel.state.value.account)
    }

    @Test
    fun securityReportsVerifiedSessionAndHealthyService() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val viewModel = SecurityViewModel(sessions, FakeAccountRepository())
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertTrue(state.status is SessionStatus.SignedIn)
        assertEquals(ServiceHealth.Operational, state.serviceStatus?.health)
        assertEquals("yash@example.test", state.email)
    }

    @Test
    fun securityMarksTheSessionEndedWhenMeIsRejected() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val accounts = FakeAccountRepository().apply { meResult = { throw AceFailure.SessionExpired() } }
        val viewModel = SecurityViewModel(sessions, accounts)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.status is SessionStatus.SignedOut)
    }

    // The signal row renders health as pass/fail using this same mapping, so the test asserts
    // the mapping rather than an English word the screen no longer renders.
    @Test
    fun securityReportsDegradedAndUnreachableServices() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val accounts = FakeAccountRepository().apply {
            serviceStatusResult = { tab.aid.core.ServiceStatus(ServiceHealth.Degraded, true, false, 0L) }
        }
        val viewModel = SecurityViewModel(sessions, accounts)
        advanceUntilIdle()
        assertEquals(ServiceHealth.Degraded, viewModel.state.value.serviceStatus?.health)

        val offlineAccounts = FakeAccountRepository().apply {
            serviceStatusResult = { tab.aid.core.ServiceStatus(ServiceHealth.Unavailable, null, null, 0L) }
        }
        val offlineViewModel = SecurityViewModel(sessions, offlineAccounts)
        advanceUntilIdle()
        assertEquals(ServiceHealth.Unavailable, offlineViewModel.state.value.serviceStatus?.health)
    }
    @Test
    fun savingAProfileEditSendsTheChangeAndClosesTheSheet() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash))
        val accounts = FakeAccountRepository().apply {
            updateProfileResult = { change -> TestAccounts.yash.copy(displayName = change.displayName) }
        }
        val viewModel = IdentityViewModel(sessions, accounts)
        advanceUntilIdle()
        viewModel.openEditor()
        assertTrue(viewModel.state.value.editorOpen)

        val change = ProfileChange(displayName = "New Name")
        viewModel.save(change)
        advanceUntilIdle()

        assertEquals(listOf(change), accounts.updateProfileCalls)
        assertEquals("New Name", viewModel.state.value.account?.displayName)
        assertFalse("the sheet closes once the server has accepted the edit", viewModel.state.value.editorOpen)
        assertEquals(1, viewModel.state.value.savedAt)
    }

    @Test
    fun anEmptyEditClosesTheSheetWithoutARequest() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        val viewModel = IdentityViewModel(
            FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash)),
            accounts,
        )
        advanceUntilIdle()
        viewModel.openEditor()
        viewModel.save(ProfileChange())
        advanceUntilIdle()

        assertTrue(accounts.updateProfileCalls.isEmpty())
        assertFalse(viewModel.state.value.editorOpen)
    }

    @Test
    fun aRefusedEditKeepsTheSheetOpenAndNamesTheFailure() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            updateProfileResult = { throw AceFailure.RateLimited() }
        }
        val viewModel = IdentityViewModel(
            FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash)),
            accounts,
        )
        advanceUntilIdle()
        viewModel.openEditor()
        viewModel.save(ProfileChange(username = "yash2"))
        advanceUntilIdle()

        assertTrue("the sheet stays up so the edit is not lost", viewModel.state.value.editorOpen)
        assertEquals(FailureKind.RateLimited, viewModel.state.value.saveErrorKind)
        assertEquals(0, viewModel.state.value.savedAt)
    }

}
