package app.tab.aid.ui.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import app.tab.aid.ui.failureState
import tab.aid.core.DeviceApprovalState
import tab.aid.core.DeviceAuthorization
import tab.aid.core.FailureKind
import tab.aid.core.SessionRepository

/**
 * The "sign in with a code" flow (RFC 8628): request a code, show it, poll until the
 * person approves it on another device.
 *
 * The whole state machine lives here so the sheet, a full-screen surface or a background
 * continuation all read the same values. The poll is a child of [viewModelScope]: closing
 * the sheet does not cancel it — only [cancel] does — so an approval that lands after the
 * sheet is gone still signs the app in.
 */
class DeviceCodeViewModel(
    private val sessions: SessionRepository,
) : ViewModel() {

    data class UiState(
        val authorization: DeviceAuthorization? = null,
        val state: DeviceApprovalState = DeviceApprovalState.Pending,
        val remainingSeconds: Long = 0L,
        val starting: Boolean = false,
        val failureKind: FailureKind? = null,
        val failureDetail: String? = null,
        val done: Boolean = false,
    ) {
        /** True once the code can no longer be redeemed; the screen offers a new one. */
        val expired: Boolean get() = authorization != null && remainingSeconds <= 0L
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var pollJob: Job? = null
    private var tickerJob: Job? = null

    /** Requests a code, then polls until it is approved, denied or expired. */
    fun start() {
        if (_state.value.starting || _state.value.authorization != null) return
        stop()
        _state.value = UiState(starting = true)
        viewModelScope.launch {
            // A code requested before a process death is still valid and still being
            // awaited: resume it instead of asking the provider for a second one.
            val resumed = runCatching { sessions.pendingDeviceAuthorization() }.getOrNull()
            val authorization = resumed ?: try {
                sessions.requestDeviceAuthorization()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                val (kind, detail) = failureState(error)
                _state.update { it.copy(starting = false, failureKind = kind, failureDetail = detail) }
                return@launch
            }
            _state.update {
                it.copy(
                    starting = false,
                    authorization = authorization,
                    remainingSeconds = remainingSeconds(authorization),
                )
            }
            startTicker(authorization)
            poll(authorization)
        }
    }

    /** A fresh code after the first one expired or was refused. */
    fun restart() {
        stop()
        _state.value = UiState()
        start()
    }

    /** The person cancelled: stop polling and forget the code. */
    fun cancel() {
        stop()
        _state.value = UiState()
    }

    /** Forget a finished flow once its result has been shown. */
    fun clear() {
        _state.value = UiState()
    }

    private fun stop() {
        pollJob?.cancel()
        tickerJob?.cancel()
        pollJob = null
        tickerJob = null
        sessions.cancelDeviceAuthorization()
    }

    private fun startTicker(authorization: DeviceAuthorization) {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                val remaining = remainingSeconds(authorization)
                _state.update { it.copy(remainingSeconds = remaining) }
                if (remaining <= 0L) break
                delay(1_000L)
            }
        }
    }

    private fun poll(authorization: DeviceAuthorization) {
        pollJob = viewModelScope.launch {
            try {
                sessions.awaitDeviceAuthorization(authorization) { status ->
                    _state.update { it.copy(state = status) }
                }
                _state.update { it.copy(done = true) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                val (kind, detail) = failureState(error)
                _state.update { it.copy(failureKind = kind, failureDetail = detail) }
            }
        }
    }

    private fun remainingSeconds(authorization: DeviceAuthorization): Long =
        (authorization.expiresAtEpochSeconds - nowSeconds()).coerceAtLeast(0L)

    override fun onCleared() {
        super.onCleared()
        sessions.cancelDeviceAuthorization()
    }

    companion object {
        /** Epoch seconds; a test pins it so the countdown is deterministic. */
        internal var clock: () -> Long = { System.currentTimeMillis() / 1000L }

        private fun nowSeconds(): Long = clock()
    }
}
