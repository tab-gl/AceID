package tab.aid.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
import tab.aid.app.ui.home.HomeViewModel
import tab.aid.core.AceFailure
import tab.aid.core.ConnectedApp
import tab.aid.core.FailureKind
import tab.aid.core.ServiceHealth
import tab.aid.core.ServiceStatus
import tab.aid.core.SessionStatus

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        accounts: FakeAccountRepository = FakeAccountRepository(),
        sessions: FakeSessionRepository = FakeSessionRepository(initial = SessionStatus.SignedIn(TestAccounts.yash)),
    ) = HomeViewModel(accounts, sessions)

    @Test
    fun loadsAccountApplicationsAndHealthConcurrently() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertEquals("user-1", state.account?.subject)
        assertEquals(2, state.applications.size)
        assertEquals(ServiceHealth.Operational, state.serviceStatus?.health)
    }

    @Test
    fun offlineMarksTheStateButKeepsTheSessionAccount() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            meResult = { throw AceFailure.Offline() }
            applicationsResult = { throw AceFailure.Offline() }
        }
        val viewModel = viewModel(accounts)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.offline)
        assertEquals("user-1", state.account?.subject)
        assertNull(state.applicationsErrorKind)
    }

    @Test
    fun aFailedApplicationReadDoesNotBlankTheScreen() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            applicationsResult = { throw AceFailure.ServerError() }
        }
        val viewModel = viewModel(accounts)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertNotNull(state.account)
        assertTrue(state.applications.isEmpty())
        // The state names the failure; the wording is the screen's job, so the test
        // asserts the decision the view model actually makes.
        assertEquals(FailureKind.ServerError, state.applicationsErrorKind)
    }

    @Test
    fun anExpiredSessionIsFlaggedForTheShellToHandle() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply { meResult = { throw AceFailure.SessionExpired() } }
        val viewModel = viewModel(accounts)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.sessionEnded)
    }

    @Test
    fun retryApplicationsRecoversAfterAFailure() = runTest(dispatcher) {
        var attempt = 0
        val accounts = FakeAccountRepository().apply {
            applicationsResult = {
                attempt += 1
                if (attempt == 1) throw AceFailure.Timeout() else TestAccounts.applications
            }
        }
        val viewModel = viewModel(accounts)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.applications.isEmpty())

        viewModel.retryApplications()
        advanceUntilIdle()

        assertEquals(2, viewModel.state.value.applications.size)
        assertNull(viewModel.state.value.applicationsErrorKind)
    }

    @Test
    fun refreshKeepsExistingContentWhenTheNetworkFails() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        val viewModel = viewModel(accounts)
        advanceUntilIdle()

        accounts.meResult = { throw AceFailure.Offline() }
        accounts.applicationsResult = { throw AceFailure.Offline() }
        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.refreshing)
        assertEquals("Yash Sharma", state.account?.displayName)
        assertEquals(2, state.applications.size)
        assertTrue(state.offline)
    }

    @Test
    fun anEmptyApplicationListIsASuccessfulState() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply { applicationsResult = { emptyList<ConnectedApp>() } }
        val viewModel = viewModel(accounts)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.applications.isEmpty())
        assertNull(viewModel.state.value.applicationsErrorKind)
    }

    @Test
    fun refreshForcesFreshClaimsAndClearsAStaleHealthError() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            serviceStatusResult = { throw AceFailure.Offline() }
        }
        val viewModel = viewModel(accounts)
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.serviceErrorKind)

        accounts.serviceStatusResult = {
            ServiceStatus(ServiceHealth.Operational, live = true, ready = true, checkedAtEpochMillis = 0L)
        }
        viewModel.refresh()
        advanceUntilIdle()

        // A recheck that succeeds must not keep showing the previous failure.
        assertNull("service error kind = ${viewModel.state.value.serviceErrorKind}", viewModel.state.value.serviceErrorKind)
        assertEquals(ServiceHealth.Operational, viewModel.state.value.serviceStatus?.health)
        assertEquals(1, accounts.meFreshCalls)
        assertFalse(viewModel.state.value.refreshing)
    }

    @Test
    fun aQuietRecheckUpdatesTheNameWithoutShowingALoadingState() = runTest(dispatcher) {
        // The user edited their profile on the web and came back to Overview.
        val accounts = FakeAccountRepository()
        val viewModel = viewModel(accounts)
        advanceUntilIdle()
        accounts.meResult = { TestAccounts.yash.copy(displayName = "Renamed on the web") }

        viewModel.refreshQuietly()

        // No spinner, no blank screen: the old content stays until the new answer lands.
        assertFalse(viewModel.state.value.loading)
        advanceUntilIdle()
        assertEquals("Renamed on the web", viewModel.state.value.account?.displayName)
        assertFalse(viewModel.state.value.refreshing)
    }

    @Test
    fun aQuietRecheckFailingLeavesTheGoodContentAlone() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        val viewModel = viewModel(accounts)
        advanceUntilIdle()
        accounts.meResult = { throw AceFailure.Offline() }
        accounts.applicationsResult = { throw AceFailure.Offline() }

        viewModel.refreshQuietly()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals("Yash Sharma", state.account?.displayName)
        assertEquals(2, state.applications.size)
        // A background check must not be able to turn a healthy screen into an error one.
        assertNull(state.applicationsErrorKind)
    }

    @Test
    fun quietProfileAndApplicationRefreshesStartInParallel() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        val viewModel = viewModel(accounts)
        advanceUntilIdle()
        val meCallsBefore = accounts.meCalls
        val appCallsBefore = accounts.applicationsCalls
        accounts.meGate = CompletableDeferred()
        accounts.applicationsGate = CompletableDeferred()
        accounts.meResult = { TestAccounts.yash.copy(displayName = "Returned from browser") }

        viewModel.refreshQuietly()
        runCurrent()

        // Both requests reach their suspending boundary before either response is released.
        assertEquals(meCallsBefore + 1, accounts.meCalls)
        assertEquals(appCallsBefore + 1, accounts.applicationsCalls)
        assertFalse(viewModel.state.value.loading)

        accounts.meGate?.complete(Unit)
        accounts.applicationsGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals("Returned from browser", viewModel.state.value.account?.displayName)
        assertFalse(viewModel.state.value.refreshing)
    }
}
