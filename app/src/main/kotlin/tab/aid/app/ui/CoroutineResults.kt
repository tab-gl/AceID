package tab.aid.app.ui

import kotlinx.coroutines.CancellationException

/**
 * Captures an expected suspend-call failure as a [Result] without turning cancellation
 * into an ordinary error value. Use this at UI read boundaries where partial screen data
 * is still useful; cancellation must continue to stop the owning coroutine.
 */
internal suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (error: Exception) {
    Result.failure(error)
}
