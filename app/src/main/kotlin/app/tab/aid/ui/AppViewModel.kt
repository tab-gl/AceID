package app.tab.aid.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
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
    /**
     * A device sign-in that landed while the app was in the background: the notification
     * "Sign-in approved, tap to continue". Absent in tests and when there is no context.
     */
    private val onDeviceSignInApproved: () -> Unit = {},
    /**
     * Whether a launch may try the silent sign-in (prompt=none): it signs the person in
     * without a tap when the browser already has an Ace ID session. Defaults to never, so
     * a test without it stays offline.
     */
    private val silentSignInGate: SilentSignInGate = SilentSignInGate.Never,
) : ViewModel() {

    data class UiState(
        val launching: Boolean = true,
        val status: SessionStatus = SessionStatus.Loading,
        val signingIn: Boolean = false,
        val misconfigured: Boolean = false,
        val signingOut: Boolean = false,
        /**
         * The automatic sign-in did not land (no browser session, no browser, or the gate
         * held it back), so the sheet of ways to sign in is offered — the Credential
         * Manager shape: one sheet, a few choices, no form.
         */
        val offerSignInSheet: Boolean = false,
    )

    /** When the current authorization handoff began, for [onReturnedToForeground]. */
    private var signInStartedAt: Long? = null

    /**
     * True while the attempt in flight is the silent one. Its answer is a hint: "no web
     * session" (login_required) is the ordinary outcome and must not raise a message.
     */
    private var silentAttempt: Boolean = false

    /**
     * The SDK reports a callback result both from handleRedirect() and through the
     * suspended login() call. This generation lets the callback path own one user-visible
     * result instead of racing a second, often generic, failure from login().
     */
    private var redirectRevision: Long = 0

    /** True while the callback's token exchange/profile projection is still running. */
    private var redirectHandling: Boolean = false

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
        resumeDeviceSignIn()
    }

    /**
     * A device sign-in that outlived the process.
     *
     * The person approves the code in a browser; on a phone with little memory the app is
     * killed while they are there, and the poll that collects the tokens dies with it.
     * The pending authorization is kept on disk, so the launch resumes the poll here and
     * the session lands the moment the provider has the approval.
     */
    private fun resumeDeviceSignIn() {
        viewModelScope.launch {
            val pending = runCatching { sessions.pendingDeviceAuthorization() }.getOrNull() ?: return@launch
            val signedIn = runCatching { sessions.awaitDeviceAuthorization(pending) }.isSuccess
            // Only a code that was still valid could have signed in at all; a poll that
            // ended otherwise leaves the notification unsaid.
            if (signedIn) onDeviceSignInApproved()
        }
    }

    /**
     * A stale `Expired`/`RefreshFailed` status is recoverable: ask the SDK to
     * refresh, and only fall back to sign-in when that fails. This keeps a
     * temporarily unreachable issuer from looking like a signed-out user.
     */
    private suspend fun normalise(status: SessionStatus): SessionStatus = when (status) {
        SessionStatus.NeedsRefresh, is SessionStatus.RefreshFailed -> try {
            SessionStatus.SignedIn(sessions.refreshProfile())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            if (error is AceFailure.SessionExpired) SessionStatus.SignedOut else status
        }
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
        val redirectAtLaunch = redirectRevision
        viewModelScope.launch {
            val launchState = try {
                restoreSession()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                LaunchState.Ready(SessionStatus.SignedOut)
            }
            // MainActivity can receive a cold-start callback before this asynchronous
            // restore finishes. In that case handleRedirect() owns the state transition;
            // an older restore must not overwrite the accepted callback with SignedOut.
            if (redirectRevision != redirectAtLaunch) return@launch
            when (launchState) {
                LaunchState.Misconfigured -> {
                    _state.value = UiState(launching = false, misconfigured = true, status = SessionStatus.SignedOut)
                }
                LaunchState.AwaitingRedirect -> {
                    // A callback is on its way; show the sign-in surface with a hint
                    // instead of starting a second authorization request.
                    signInStartedAt = clock()
                    _state.value = UiState(launching = false, status = SessionStatus.SignedOut)
                    _messages.tryEmit(AppEvent.Done.FinishSignInInBrowser)
                }
                is LaunchState.Ready -> {
                    val status = normalise(launchState.status)
                    // normalise() may refresh over the network. A callback that arrived
                    // during that refresh is newer than the launch snapshot and owns state.
                    if (redirectRevision != redirectAtLaunch) return@launch
                    _state.value = UiState(
                        launching = false,
                        status = status,
                    )
                    if (status !is SessionStatus.SignedIn) signInSilently()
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
        startSignIn(loginHint = loginHint, prompt = null, silent = false)
    }

    /**
     * Sign in with no interaction when the browser already holds an Ace ID session.
     *
     * `prompt=none` makes the provider answer in a single redirect: a code when the
     * browser's session is there, `login_required` when it is not. The browser is still
     * opened for that moment, so the gate rate-limits the attempt and an explicit sign-out
     * turns it off. A failure here is never shown: the sign-in screen is the answer.
     */
    private fun signInSilently() {
        if (_state.value.signingIn || _state.value.misconfigured || !config.isConfigured) return
        viewModelScope.launch {
            val now = clock()
            val allowed = runCatching { silentSignInGate.shouldAttempt(now) }.getOrDefault(false)
            if (!allowed) {
                // Nothing will be opened this time, so the sheet is the way forward.
                if (!_state.value.signingIn && _state.value.status !is SessionStatus.SignedIn) {
                    _state.value = _state.value.copy(offerSignInSheet = true)
                }
                return@launch
            }
            // Another path (a callback, a tap) may have taken the state while the gate was
            // reading its store.
            if (_state.value.signingIn || _state.value.status is SessionStatus.SignedIn) return@launch
            runCatching { silentSignInGate.recordAttempt(now) }
            startSignIn(loginHint = null, prompt = "none", silent = true)
        }
    }

    private fun startSignIn(loginHint: String?, prompt: String?, silent: Boolean) {
        val redirectAtStart = redirectRevision
        silentAttempt = silent
        viewModelScope.launch {
            signInStartedAt = clock()
            _state.value = _state.value.copy(signingIn = true, offerSignInSheet = false)
            try {
                val status = sessions.signIn(SignInOptions(loginHint = loginHint, prompt = prompt))
                // A real SDK callback also resumes this suspended login. Once
                // handleRedirect() has claimed that result, it is the sole state owner.
                if (redirectAtStart == redirectRevision) {
                    silentAttempt = false
                    _state.value = _state.value.copy(launching = false, signingIn = false, status = status)
                    signInStartedAt = null
                    runCatching { silentSignInGate.onSignedIn() }
                }
            } catch (cancellation: CancellationException) {
                if (redirectAtStart == redirectRevision) {
                    silentAttempt = false
                    _state.value = _state.value.copy(signingIn = false)
                    signInStartedAt = null
                }
                throw cancellation
            } catch (failure: AceFailure) {
                // handleRedirect() reports the same SDK callback through a second path.
                // Once that path has started it owns the result, including its more
                // useful callback-specific explanation.
                if (redirectAtStart == redirectRevision) {
                    val wasSilent = silentAttempt
                    silentAttempt = false
                    _state.value = _state.value.copy(signingIn = false, offerSignInSheet = wasSilent)
                    signInStartedAt = null
                    if (!wasSilent) _messages.tryEmit(eventFor(failure))
                }
            } catch (error: Throwable) {
                if (redirectAtStart == redirectRevision) {
                    val wasSilent = silentAttempt
                    silentAttempt = false
                    _state.value = _state.value.copy(signingIn = false, offerSignInSheet = wasSilent)
                    signInStartedAt = null
                    if (!wasSilent) _messages.tryEmit(AppEvent.Failed(FailureKind.Unknown))
                }
            }
        }
    }

    /** Forwarded from the Activity when the identity provider redirects back. */
    fun handleRedirect(uri: String) {
        // A duplicate intent must not race the first callback's one-time code exchange.
        if (redirectHandling) return
        redirectHandling = true
        val launchWasInProgress = _state.value.launching
        val callbackRevision = ++redirectRevision
        if (signInStartedAt == null) signInStartedAt = clock()
        val current = _state.value
        _state.value = current.copy(
            launching = false,
            status = if (current.status == SessionStatus.Loading) SessionStatus.SignedOut else current.status,
            signingIn = true,
        )

        viewModelScope.launch {
            try {
                val status = sessions.handleRedirect(uri)
                silentAttempt = false
                _state.value = _state.value.copy(launching = false, signingIn = false, status = status)
                signInStartedAt = null
                runCatching { silentSignInGate.onSignedIn() }
                _messages.tryEmit(AppEvent.Done.SignedIn)
            } catch (cancellation: CancellationException) {
                if (callbackRevision == redirectRevision) {
                    _state.value = _state.value.copy(signingIn = false)
                    signInStartedAt = null
                }
                throw cancellation
            } catch (failure: AceFailure) {
                if (callbackRevision == redirectRevision) recordRedirectFailure(failure, launchWasInProgress)
            } catch (error: Throwable) {
                if (callbackRevision == redirectRevision) recordRedirectFailure(null, launchWasInProgress)
            } finally {
                if (callbackRevision == redirectRevision) redirectHandling = false
            }
        }
    }

    /** One callback owner emits one safe, appropriately classified outcome. */
    private fun recordRedirectFailure(failure: AceFailure?, launchWasInProgress: Boolean) {
        if (silentAttempt) {
            // The silent attempt asked "is there a web session?" and the answer is no.
            // Nothing to report: the sheet of ways to sign in is offered instead.
            silentAttempt = false
            _state.value = _state.value.copy(launching = false, signingIn = false, offerSignInSheet = true)
            signInStartedAt = null
            return
        }
        val pending = runCatching { sessions.hasPendingAuthorization() }.getOrDefault(false)
        val keepWaiting = _state.value.signingIn && pending
        _state.value = _state.value.copy(launching = false, signingIn = keepWaiting)
        if (!keepWaiting) signInStartedAt = null

        val event = if (failure == null) AppEvent.RedirectRejected else when (failure.kind) {
            FailureKind.Configuration -> AppEvent.Message(failure.message)
            FailureKind.SignInCancelled -> AppEvent.SignInAbandoned
            FailureKind.Offline,
            FailureKind.Timeout,
            FailureKind.NotPermitted,
            FailureKind.NotFound,
            FailureKind.ServerError,
            FailureKind.RateLimited,
            FailureKind.SecureConnection,
            FailureKind.ResponseRejected,
            FailureKind.ActivityCursorInvalid,
            FailureKind.ActivityPageLimit,
            FailureKind.CodeExpired -> eventFor(failure)
            // Protocol failures are not actionable through the exception text. Give the
            // user a safe explanation instead of leaking provider data or showing a generic
            // transport error.
            FailureKind.SessionExpired, FailureKind.Unknown -> AppEvent.RedirectRejected
        }
        _messages.tryEmit(event)

        // A callback can race cold-start restoration. If it was rejected without a
        // still-pending authorization, the launch snapshot is no longer trustworthy:
        // retry restore so a stale/deep-linked callback cannot hide a valid session.
        if (launchWasInProgress && !keepWaiting) {
            _state.value = _state.value.copy(launching = true, status = SessionStatus.Loading)
            launch()
        }
    }

    /** The sheet was dismissed or a choice was taken; the full sign-in screen stays. */
    fun dismissSignInSheet() {
        _state.value = _state.value.copy(offerSignInSheet = false)
    }

    /** Abandon an authorization the user walked away from. */
    fun cancelSignIn() {
        sessions.cancelSignIn()
        signInStartedAt = null
        _state.value = _state.value.copy(signingIn = false)
    }

    /**
     * Called every time the app returns to the foreground.
     *
     * A handoff can return before the SDK has persisted its transaction, and a real callback
     * consumes that transaction before its token exchange finishes. Neither value of
     * hasPendingAuthorization() is therefore a safe signal to cancel. The deadline is the
     * reliable bound; while a callback is actively being exchanged, let that result finish.
     */
    fun onReturnedToForeground() {
        if (!_state.value.signingIn || redirectHandling || !waitedLongEnough()) return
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
        val redirectAtStart = redirectRevision
        viewModelScope.launch {
            signInStartedAt = clock()
            _state.value = _state.value.copy(signingIn = true)
            try {
                // signIn() already returns the new session, projected from the claims the
                // authorization produced. Re-reading UserInfo afterwards spent a second
                // round trip to learn what the first one had just said.
                val status = sessions.signIn(SignInOptions(prompt = "login"))
                if (redirectAtStart == redirectRevision) {
                    _state.value = _state.value.copy(launching = false, signingIn = false, status = status)
                    signInStartedAt = null
                    _messages.tryEmit(AppEvent.Done.SignedInAgain)
                }
            } catch (cancellation: CancellationException) {
                if (redirectAtStart == redirectRevision) {
                    _state.value = _state.value.copy(signingIn = false)
                    signInStartedAt = null
                }
                throw cancellation
            } catch (failure: AceFailure) {
                if (redirectAtStart == redirectRevision) {
                    _state.value = _state.value.copy(signingIn = false)
                    signInStartedAt = null
                    _messages.tryEmit(eventFor(failure))
                }
            } catch (error: Throwable) {
                if (redirectAtStart == redirectRevision) {
                    _state.value = _state.value.copy(signingIn = false)
                    signInStartedAt = null
                    _messages.tryEmit(AppEvent.Failed(FailureKind.Unknown))
                }
            }
        }
    }

    fun signOut() {
        if (_state.value.signingOut) return
        viewModelScope.launch {
            _state.value = _state.value.copy(signingOut = true)
            claims?.invalidate()
            if (runCatchingCancellable { signOutUseCase() }.isFailure) {
                // The session may still be stored, so do not claim it is gone.
                _state.value = _state.value.copy(signingOut = false)
                _messages.tryEmit(AppEvent.Failed(FailureKind.Unknown))
                return@launch
            }
            // Signing out on purpose must not be undone by the next launch finding the
            // web session still open.
            runCatching { silentSignInGate.onSignedOut() }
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
            runCatchingCancellable { sessions.refreshProfile() }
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
            runCatching { silentSignInGate.onSignedOut() }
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
     * The event for a failure. Configuration and specific, sanitised unknown details keep
     * their text; a default unknown placeholder is resolved from localized resources. A
     * provider cancellation is an expected outcome, not a generic error.
     */
    private fun eventFor(failure: AceFailure): AppEvent = when (failure.kind) {
        FailureKind.Configuration -> AppEvent.Message(failure.message)
        FailureKind.Unknown -> if (failure.message == AceFailure.Unknown.DEFAULT_MESSAGE) {
            AppEvent.Failed(FailureKind.Unknown)
        } else {
            AppEvent.Message(failure.message)
        }
        FailureKind.SignInCancelled -> AppEvent.SignInAbandoned
        else -> AppEvent.Failed(failure.kind)
    }

    companion object {
        fun factory(
            container: app.tab.aid.di.AppContainer,
            notifier: app.tab.aid.notify.SignInApprovedNotifier,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AppViewModel(
                        sessions = container.sessionRepository,
                        claims = container.claims,
                        onDeviceSignInApproved = { notifier.notifyApproved() },
                        silentSignInGate = container.silentSignInGate,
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
