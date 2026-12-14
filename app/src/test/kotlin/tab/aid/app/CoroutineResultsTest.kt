package tab.aid.app.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CoroutineResultsTest {

    @Test
    fun cancellationIsRethrownInsteadOfBecomingAFailureResult() = runTest {
        val cancellation = CancellationException("stop")

        try {
            runCatchingCancellable<Int> { throw cancellation }
            fail("Expected cancellation to be rethrown")
        } catch (actual: CancellationException) {
            assertSame(cancellation, actual)
        }
    }

    @Test
    fun ordinaryExceptionsAreCapturedAsFailures() = runTest {
        val failure = IllegalStateException("request failed")

        val result = runCatchingCancellable<Int> { throw failure }

        assertTrue(result.isFailure)
        assertSame(failure, result.exceptionOrNull())
    }
}
