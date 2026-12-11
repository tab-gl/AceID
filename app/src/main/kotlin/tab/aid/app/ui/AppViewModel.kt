package tab.aid.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind
import tab.aid.core.AceIdConfig
import tab.aid.core.Account
import tab.aid.core.ClaimCache
import tab.aid.core.LaunchState
import tab.aid.core.RestoreSessionUseCase
import tab.aid.core.SessionStatus
import tab.aid.core.SignInOptions
import tab.aid.core.SignOutUseCase
import tab.aid.core.SessionRepository

/**
 * Owns the authentication lifecycle for the whole app: launch restore, the
 * browser handoff, the redirect callback, sign-out, and session notices.
 *
 * The screen composables never call the repository directly for auth; they send
 * intents here, so a rotation or a recomposition cannot start two flows.
 */
class AppViewModel(
    private val sessions: SessionRepository,
    private val restoreSession: RestoreSessionUseCase = RestoreSessionUseCase(sessions),
    private val signOutUseCase: SignOutUseCase = SignOutUseCase(sessions),
    /**
     * Dropped on every sign-out and on every rejected token. A cache that outlives the
     * session it describes is how one account's name appears under another's.
     */
    private val claims: ClaimCache? = null,
    /** Injected so the sign-in patience window can be tested without waiting. */
    private val clock: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    data class UiState(
        val launching: Boolean = true,
        val status: SessionStatus = SessionStatus.Loading,
        val signingIn: Boolean = false,
        val misconfigured: Boolean = false,
        val signingOut: Boolean = false,
    )

    /** When the current authorization handoff began, for [onReturnedToForeground]. */
    private var signInStartedAt: Long? = null

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /**
     * One-shot, user-visible messages (a rejected callback, a failed restore).
     *
     * Replay is 1 and that is deliberate: a rejected callback usually arrives while the
     * Activity is being recreated, so a plain SharedFlow emitted into the gap between
     * collectors and the user saw nothing at all. With replay the newest message is
     * delivered to whoever collects next; the collector is a single long-lived one in
     * AceIdApp, so nothing is duplicated and a message cannot pile up.
     */
    private val _messages = MutableSharedFlow<AppEvent>(replay = 1, extraBufferCapacity = 4)
    val messages: SharedFlow<AppEvent> = _messages.asSharedFlow()

    val config: AceIdConfig get() = sessions.config

    init {
        viewModelScope.launch {
            sessions.sessionStatus.collect { status ->
                // The SDK can move the session to Expired/SignedOut on its own (a
                // rejected refresh token). Reflect that without disturbing a launch
                // that is still in flight.
                if (!_state.value.launching) {
                    _state.value = _state.value.copy(status = normalise(status))
                }
            }
        }
        launch()
    }

    /**
     * A stale `Expired`/`RefreshFailed` status is recoverable: ask the SDK to
     * refresh, and only fall back to sign-in when that fails. This keeps a
     * temporarily unreachable issuer from looking like a signed-out user.
     */
    private suspend fun normalise(status: SessionStatus): SessionStatus = when (status) {
        SessionStatus.NeedsRefresh, is SessionStatus.RefreshFailed -> runCatching { sessions.refreshProfile() }
            .fold(
                onSuccess = { SessionStatus.SignedIn(it) },
                onFailure = { error ->
                    if (error is AceFailure.SessionExpired) SessionStatus.SignedOut else status
                },
            )
        else -> status
    }

    /**
     * Something the user should be told about.
     *
     * Events carry a *kind*, never a sentence. This view model has no resource context and
     * no language, so a string emitted here would be English forever — and a snackbar has
     * no surrounding context to guess the intent from. The screen resolves these into
     * `stringResource` values; see `FailureCopy.kt`.
     */
    sealed interface AppEvent {
        /** A completed action worth confirming. */
        enum class Done : AppEvent {
            SignedIn,
            SignedInAgain,
            SignedOut,
            FinishSignInInBrowser,
        }

        /** Something failed, described by its kind and not its wording. */
        data class Failed(val kind: FailureKind, val detail: String? = null) : AppEvent

        /** A sign-in the user walked away from; not an error, so it gets its own wording. */
        data object SignInAbandoned : AppEvent

        /**
         * The browser came back with an answer the SDK would not accept: a mismatched
         * state, a replayed or expired code, a redirect that was not ours. Not a transport
         * failure and not the user's fault, so it says what happened and what to do next.
         */
        data object RedirectRejected : AppEvent

        /**
         * A failure arrived already carrying a message the app should not paraphrase: a
         * configuration instruction, or a sanitised server message more specific than any
         * generic text.
         */
        data class Message(val text: String) : AppEvent
    }

    /** Called once from the Activity's or navigation host's first composition. */
    fun launch() {
        if (!_state.value.launching) return
        viewModelScope.launch {
            when (val launchState = runCatching { restoreSession() }.getOrElse { LaunchState.Ready(SessionStatus.SignedOut) }) {
                LaunchState.Misconfigured -> {
                    _state.value = UiState(launching = false, misconfigured = true, status = SessionStatus.SignedOut)
                }
                LaunchState.AwaitingRedirect -> {
                    // A callback is on its way; show the sign-in surface with a hint
                    // instead of starting a second authorization request.
                    _state.value = UiState(launching = false, status = SessionStatus.SignedOut)
                    _messages.tryEmit(AppEvent.Done.FinishSignInInBrowser)
                }
                is LaunchState.Ready -> {
                    _state.value = UiState(
                        launching = false,
                        status = normalise(launchState.status),
                    )
                }
            }
        }
    }

    fun signIn(loginHint: String? = null) {
        if (_state.value.signingIn || _state.value.misconfigured) return
        if (!config.isConfigured) {
            _state.value = _state.value.copy(misconfigured = true)
            return
        }
        viewModelScope.launch {
            signInStartedAt = clock()
            _state.value = _state.value.copy(signingIn = true)
            // Messages are emitted *before* the state that announces the outcome. Both are
            // non-suspending, so nothing can interleave between them, and the collector is
            // started at the top of the app's composition. Doing it the other way round
            // swapped the composition by turning `signingIn` off first, and the snackbar
            // for the failure then arrived behind a screen that had already moved on.
            try {
                val status = sessions.signIn(SignInOptions(loginHint = loginHint))
                _state.value = _state.value.copy(signingIn = false, status = status)
            } catch (failure: AceFailure) {
                _messages.tryEmit(eventFor(failure))
                _state.value = _state.value.copy(signingIn = false)
            } catch (error: Throwable) {
                _messages.tryEmit(AppEvent.Failed(FailureKind.Unknown))
                _state.value = _state.value.copy(signingIn = false)
            }
        }
    }

    /** Forwarded from the Activity when the identity provider redirects back. */
    fun handleRedirect(uri: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(signingIn = true)
            try {
                val status = sessions.handleRedirect(uri)
                _messages.tryEmit(AppEvent.Done.SignedIn)
                _state.value = _state.value.copy(signingIn = false, status = status)
            } catch (failure: AceFailure) {
                // A callback the SDK rejected is an answered sign-in that did not work, not
                // a sentence left over from the browser. It gets its own wording so the user
                // is not told "something went wrong" immediately after finishing a sign-in,
                // and the detail is dropped rather than shown: it describes the transaction,
                // not anything the user can act on. Emitted before the state swap, for the
                // same reason as signIn() above.
                if (failure.kind == FailureKind.Configuration) {
                    _messages.tryEmit(AppEvent.Message(failure.message))
                } else {
                    _messages.tryEmit(AppEvent.RedirectRejected)
                }
                _state.value = _state.value.copy(signingIn = false)
            } catch (error: Throwable) {
                // A callback that arrives but cannot be parsed is its own failure: the
                // user completed a sign-in and the app could not use the answer.
                _messages.tryEmit(AppEvent.RedirectRejected)
                _state.value = _state.value.copy(signingIn = false)
            }
        }
    }

    /** Abandon an authorization the user walked away from. */
    fun cancelSignIn() {
        sessions.cancelSignIn()
        _state.value = _state.value.copy(signingIn = false)
    }

    /**
     * Called every time the app returns to the foreground.
     *
     * A sign-in hands the user to a Custom Tab and they can come back without finishing.
     * This bounds how long the app is willing to wait for an authorization nobody is
     * completing, and — unlike a plain cancel — it always reaches a state the user can
     * act on.
     *
     * It deliberately does **not** treat "no pending authorization" as abandonment. The
     * SDK persists the transaction for ten minutes (`DEFAULT_TRANSACTION_TTL_MS`) and only
     * clears it on a completed callback, so `hasPendingAuthorization()` stays true across a
     * Back press; `cancelLogin()` nulls the in-memory callback without resuming the
     * suspended `login()`, so cancelling on that signal would leave the button waiting
     * anyway. What the app can promise is a deadline.
     */
    fun onReturnedToForeground() {
        if (!_state.value.signingIn) return
        val outstanding = runCatching { sessions.hasPendingAuthorization() }.getOrDefault(false)
        if (outstanding && !waitedLongEnough()) return
        cancelSignIn()
        _messages.tryEmit(AppEvent.SignInAbandoned)
    }

    private fun waitedLongEnough(): Boolean {
        val started = signInStartedAt ?: return false
        return clock() - started >= SIGN_IN_PATIENCE_MILLIS
    }

    /**
     * Re-authenticate without leaving the shell: the SDK opens the identity service
     * again (passkey / TOTP / device approval happen there) and the existing session is
     * replaced when it returns. This is the app's answer to "the service needs me to
     * prove this again" — a fresh factor cannot be enrolled or asserted locally.
     */
    fun reauthenticate() {
        if (_state.value.signingIn || _state.value.misconfigured) return
        if (!config.isConfigured) {
            _state.value = _state.value.copy(misconfigured = true)
            return
        }
        viewModelScope.launch {
            signInStartedAt = clock()
            _state.value = _state.value.copy(signingIn = true)
            try {
                // signIn() already returns the new session, projected from the claims the
                // authorization produced. Re-reading UserInfo afterwards spent a second
                // round trip to learn what the first one had just said.
                val status = sessions.signIn(SignInOptions(prompt = "login"))
                _state.value = _state.value.copy(signingIn = false, status = status)
                _messages.tryEmit(AppEvent.Done.SignedInAgain)
            } catch (failure: AceFailure) {
                _state.value = _state.value.copy(signingIn = false)
                _messages.tryEmit(eventFor(failure))
            } catch (error: Throwable) {
                _state.value = _state.value.copy(signingIn = false)
                _messages.tryEmit(AppEvent.Failed(FailureKind.Unknown))
            }
        }
    }

    fun signOut() {
        if (_state.value.signingOut) return
        viewModelScope.launch {
            _state.value = _state.value.copy(signingOut = true)
            claims?.invalidate()
            signOutUseCase()
            _state.value = UiState(launching = false, status = SessionStatus.SignedOut)
            _messages.tryEmit(AppEvent.Done.SignedOut)
        }
    }

    /** Refresh the profile after an edit on the web, or from a pull-to-refresh. */
    fun refreshProfile() {
        viewModelScope.launch {
            // No invalidate() here: refreshProfile() already fetches with force = true,
            // so it replaces the entry. Clearing first would only open a window where a
            // concurrent reader misses the cache.
            runCatching { sessions.refreshProfile() }
                .onSuccess { account: Account ->
                    _state.value = _state.value.copy(status = SessionStatus.SignedIn(account))
                }
                .onFailure { error ->
                    if (error is AceFailure) _messages.tryEmit(eventFor(error))
                }
        }
    }

    /**
     * The server already rejected the token, so there is nothing left to revoke:
     * clear the local session and return to sign-in without a network round trip.
     */
    fun signOutLocally() {
        viewModelScope.launch {
            claims?.invalidate()
            runCatching { sessions.signOut() }
            _state.value = UiState(launching = false, status = SessionStatus.SignedOut)
        }
    }

    /**
     * Surface something another screen produced (for example a 401).
     *
     * It takes a [FailureKind] rather than a sentence so the wording is resolved where the
     * resources are, which is the whole point of the event type.
     */
    fun notifySessionEnded() {
        _messages.tryEmit(AppEvent.Failed(FailureKind.SessionExpired))
    }

    /**
     * Drops the replayed message once the user has seen or dismissed it, so returning to
     * the sign-in screen later does not resurrect an error from a previous attempt.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun clearMessage() {
        // resetReplayCache() is the documented way to stop a replayed SharedFlow emission
        // reaching a later collector, and it is still experimental — opt in locally
        // rather than at file scope, so new experimental APIs elsewhere still warn.
        _messages.resetReplayCache()
    }

    /**
     * The event for a failure.
     *
     * Two kinds keep the failure's own message: a `Configuration` failure names a property
     * to set, and the mapper has already sanitised an `Unknown` message that may be more
     * specific than a generic one. Everything else is named by kind and worded by the UI.
     */
    private fun eventFor(failure: AceFailure): AppEvent = when (failure.kind) {
        FailureKind.Configuration, FailureKind.Unknown ->
            AppEvent.Message(failure.message)
        else -> AppEvent.Failed(failure.kind)
    }

    companion object {
        fun factory(container: tab.aid.app.di.AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AppViewModel(
                        sessions = container.sessionRepository,
                        claims = container.claims,
                    ) as T
                }
            }

        /**
         * One factory for every screen in the shell. Each screen passes its own
         * constructor lambda, so wiring stays explicit and testable while the
         * screens share one implementation.
         */
        fun screenFactory(create: () -> ViewModel): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = create() as T
            }

        /**
         * How long a handoff may stay outstanding before returning to the app retires it.
         *
         * Shorter than the SDK's ten-minute transaction life, because a person looking at
         * a spinner needs an answer sooner than ten minutes, and longer than any plausible
         * time to actually finish signing in.
         */
        const val SIGN_IN_PATIENCE_MILLIS: Long = 2 * 60 * 1000
    }
}
