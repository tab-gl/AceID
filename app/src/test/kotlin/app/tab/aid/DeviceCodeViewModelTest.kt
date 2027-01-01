package app.tab.aid

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import app.tab.aid.ui.signin.DeviceCodeViewModel
import tab.aid.core.AceFailure
import tab.aid.core.DeviceApprovalState
import tab.aid.core.FailureKind
import tab.aid.core.SessionStatus

/**
 * The "sign in with a code" state machine (RFC 8628).
 *
 * The device grant's whole behaviour is the poll: a code that is shown, a wait that is
 * reported, a result that either signs in or offers a new code. These tests pin the
 * transitions the sheet draws — including that cancelling really stops the poll, and
 * that a code that runs out of time says so instead of spinning forever.
 */
class DeviceCodeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        DeviceCodeViewModel.clock = { System.currentTimeMillis() / 1000L }
    }

    @Test
    fun startShowsTheCodeAndPolls() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        sessions.deviceAuthorization = sessions.deviceAuthorization.copy(
            expiresAtEpochSeconds = 1_000L + 300L,
        )
        // The clock follows the test's virtual time: a frozen clock would leave the
        // one-second countdown ticking forever under advanceUntilIdle.
        DeviceCodeViewModel.clock = { 1_000L + testScheduler.currentTime / 1_000L }
        val viewModel = DeviceCodeViewModel(sessions)

        viewModel.start()
        // runCurrent, not advanceUntilIdle: the countdown would otherwise tick the whole
        // five minutes away before the assertions ran.
        runCurrent()

        val state = viewModel.state.value
        assertEquals("ABCD-1234", state.authorization?.formattedUserCode)
        assertFalse(state.starting)
        assertEquals(300L, state.remainingSeconds)
        assertEquals(1, sessions.deviceAwaitCalls)
        assertEquals(DeviceApprovalState.Pending, state.state)
        viewModel.cancel()
    }

    @Test
    fun approvedDeviceSignsIn() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        sessions.deviceAwaitStates = listOf(
            DeviceApprovalState.Pending,
            DeviceApprovalState.SlowDown,
            DeviceApprovalState.Approved,
        )
        DeviceCodeViewModel.clock = { sessions.deviceAuthorization.expiresAtEpochSeconds - 60L + testScheduler.currentTime / 1_000L }
        val viewModel = DeviceCodeViewModel(sessions)

        viewModel.start()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.done)
        assertTrue(sessions.sessionStatus.value is SessionStatus.SignedIn)
    }

    @Test
    fun cancelledPollDoesNotLeaveACodeOnScreen() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        val viewModel = DeviceCodeViewModel(sessions)

        viewModel.start()
        runCurrent()
        viewModel.cancel()
        advanceUntilIdle()

        assertNull(viewModel.state.value.authorization)
        // start() clears any earlier poll first and cancel() clears this one: at least one
        // cancel reaches the SDK, which is what stops the poll.
        assertTrue(sessions.cancelDeviceCalls >= 1)
    }

    @Test
    fun aFailedRequestReportsTheFailureKind() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        sessions.deviceRequestError = AceFailure.Offline()
        val viewModel = DeviceCodeViewModel(sessions)

        viewModel.start()
        advanceUntilIdle()

        assertEquals(FailureKind.Offline, viewModel.state.value.failureKind)
        assertNull(viewModel.state.value.authorization)
    }

    @Test
    fun anExpiredCodeStopsCountingAtZero() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        sessions.deviceAuthorization = sessions.deviceAuthorization.copy(expiresAtEpochSeconds = 1_010L)
        DeviceCodeViewModel.clock = { 1_000L + testScheduler.currentTime / 1_000L }
        val viewModel = DeviceCodeViewModel(sessions)

        viewModel.start()
        runCurrent()
        advanceTimeBy(11_000L)
        runCurrent()

        assertEquals(0L, viewModel.state.value.remainingSeconds)
        assertTrue(viewModel.state.value.expired)
    }

    @Test
    fun aDeniedCodeReportsCancellation() = runTest(dispatcher) {
        val sessions = FakeSessionRepository()
        // A short-lived code and a clock that follows virtual time: the default fixture
        // expires in the year 2096, and the one-second ticker would run for all of it.
        sessions.deviceAuthorization = sessions.deviceAuthorization.copy(expiresAtEpochSeconds = 1_300L)
        DeviceCodeViewModel.clock = { 1_000L + testScheduler.currentTime / 1_000L }
        sessions.deviceAwaitError = AceFailure.SignInCancelled()
        val viewModel = DeviceCodeViewModel(sessions)

        viewModel.start()
        advanceUntilIdle()

        assertEquals(FailureKind.SignInCancelled, viewModel.state.value.failureKind)
        assertNotNull(viewModel.state.value.authorization)
    }
}
