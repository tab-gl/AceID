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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tab.aid.app.ui.applications.ApplicationsViewModel
import tab.aid.app.ui.applications.formatDate
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind

@OptIn(ExperimentalCoroutinesApi::class)
class ApplicationsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun searchFiltersByTheSameFieldsAsTheCli() = runTest(dispatcher) {
        val viewModel = ApplicationsViewModel(FakeAccountRepository())
        advanceUntilIdle()

        // Search covers clientName, clientId and grantId, which is what the screen shows.
        // ConnectedApp has no `name`: it has the three identifiers above, so the assertion
        // names the identifier the query actually matched.
        viewModel.onQueryChange("field")
        assertEquals(1, viewModel.state.value.visible.size)
        assertEquals("field-kit-client", viewModel.state.value.visible.first().clientId)

        // Matched on grantId, a different field from the one above.
        viewModel.onQueryChange("grant-1")
        assertEquals(1, viewModel.state.value.visible.size)
        assertEquals("Northstar", viewModel.state.value.visible.first().clientName)

        viewModel.onQueryChange("")
        assertEquals(2, viewModel.state.value.visible.size)
    }

    @Test
    fun aSessionThatEndedIsDistinguishedFromAGenericError() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply { applicationsResult = { throw AceFailure.SessionExpired() } }
        val viewModel = ApplicationsViewModel(accounts)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.sessionEnded)
        assertNull(viewModel.state.value.errorKind)
    }

    @Test
    fun anUnreachableServerShowsAnErrorWithRetry() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply { applicationsResult = { throw AceFailure.ServerError() } }
        val viewModel = ApplicationsViewModel(accounts)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.loading)
        assertEquals(FailureKind.ServerError, viewModel.state.value.errorKind)
    }

    @Test
    fun emptyIsOnlyReportedWhenThereIsNoError() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply { applicationsResult = { emptyList() } }
        val viewModel = ApplicationsViewModel(accounts)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isEmpty)
    }

    @Test
    fun offlineWithNothingCachedIsNotReportedAsNoApplications() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply { applicationsResult = { throw AceFailure.Offline() } }
        val viewModel = ApplicationsViewModel(accounts)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.offline)
        // The empty state ("No connected applications yet") is a claim about the account;
        // nothing was read, so it must not be shown.
        assertFalse(state.isEmpty)
    }

    @Test
    fun createdTimestampsAreFormattedAndUnparseableValuesSurvive() {
        val formatted = formatDate("2026-11-01T09:00:00Z")
        assertTrue(formatted.contains("2026"))
        assertTrue(formatted.contains("Nov") || formatted.contains("11"))
        assertEquals("not-a-date", formatDate("not-a-date"))
    }
}
