package app.tab.aid.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tab.aid.core.Account
import tab.aid.core.AccountRepository
import app.tab.aid.ui.failureState
import app.tab.aid.ui.runCatchingCancellable
import tab.aid.core.ConnectedApp
import tab.aid.core.FailureKind
import tab.aid.core.AceFailure
import tab.aid.core.ServiceStatus
import tab.aid.core.SessionRepository
import tab.aid.core.SessionStatus

/**
 * Home (Overview) state.
 *
 * Loads three independent reads concurrently: the account profile (`GET /me`),
 * the connected applications (`GET /api/me/connected-apps`) and the public health probes.
 * Each has its own loading/error slot so one failing dependency never blanks the
 * screen — a property Ace ID's own console relies on when the API is busy.
 */
class HomeViewModel(
    private val accounts: AccountRepository,
    private val sessions: SessionRepository,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val account: Account? = null,
        val applications: List<ConnectedApp> = emptyList(),
        val serviceStatus: ServiceStatus? = null,
        /** Read failures as (kind, producer detail): the screen words them. */
        val applicationsErrorKind: FailureKind? = null,
        val applicationsErrorDetail: String? = null,
        val serviceErrorKind: FailureKind? = null,
        val serviceErrorDetail: String? = null,
        val offline: Boolean = false,
        val refreshing: Boolean = false,
        val sessionEnded: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = true,
                    applicationsErrorKind = null,
                    applicationsErrorDetail = null,
                    serviceErrorKind = null,
                    serviceErrorDetail = null,
                )
            }
            // sessionStatus is a cold Flow, not a StateFlow, so there is no `.value` to
            // read: the current emission is taken explicitly. It used to be named
            // `account`, which also shadowed the `account` in UiState below.
            val session = sessions.sessionStatus.first()
            val accountDeferred = async { runCatchingCancellable { accounts.me() } }
            val appsDeferred = async { runCatchingCancellable { accounts.connectedApps() } }
            val statusDeferred = async { runCatchingCancellable { accounts.serviceStatus() } }

            val accountResult = accountDeferred.await()
            val appsResult = appsDeferred.await()
            val statusResult = statusDeferred.await()

            var offline = false
            var sessionEnded = false
            var appsErrorKind: FailureKind? = null
            var appsErrorDetail: String? = null
            var serviceErrorKind: FailureKind? = null
            var serviceErrorDetail: String? = null

            accountResult.exceptionOrNull()?.let { error ->
                when (error) {
                    is AceFailure.Offline -> offline = true
                    is AceFailure.SessionExpired -> sessionEnded = true
                    else -> Unit
                }
            }
            appsResult.exceptionOrNull()?.let { error ->
                when (error) {
                    is AceFailure.Offline -> offline = true
                    is AceFailure.SessionExpired -> sessionEnded = true
                    else -> {
                        val (kind, detail) = failureState(error)
                        appsErrorKind = kind
                        appsErrorDetail = detail
                    }
                }
            }
            statusResult.exceptionOrNull()?.let { error ->
                val (kind, detail) = failureState(error)
                serviceErrorKind = kind
                serviceErrorDetail = detail
            }

            val fallbackAccount = (session as? SessionStatus.SignedIn)?.account
            _state.value = UiState(
                loading = false,
                account = accountResult.getOrNull() ?: fallbackAccount,
                applications = appsResult.getOrDefault(emptyList()),
                serviceStatus = statusResult.getOrNull(),
                applicationsErrorKind = appsErrorKind,
                applicationsErrorDetail = appsErrorDetail,
                serviceErrorKind = serviceErrorKind,
                serviceErrorDetail = serviceErrorDetail,
                offline = offline,
                sessionEnded = sessionEnded,
            )
        }
    }

    /** Pull-to-refresh: keeps content on screen while reloading. */
    fun refresh() {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            // Concurrent, exactly like load(): three independent reads should cost one
            // round trip's latency, not three.
            val accountDeferred = async { runCatchingCancellable { accounts.me(fresh = true) } }
            val appsDeferred = async { runCatchingCancellable { accounts.connectedApps() } }
            val statusDeferred = async { runCatchingCancellable { accounts.serviceStatus() } }
            val accountResult = accountDeferred.await()
            val appsResult = appsDeferred.await()
            val statusResult = statusDeferred.await()
            val sessionEnded = listOf(accountResult, appsResult).any {
                it.exceptionOrNull() is AceFailure.SessionExpired
            }
            _state.update { current ->
                current.copy(
                    refreshing = false,
                    account = accountResult.getOrNull() ?: current.account,
                    applications = appsResult.getOrNull() ?: current.applications,
                    serviceStatus = statusResult.getOrNull() ?: current.serviceStatus,
                    serviceErrorKind = failureState(statusResult.exceptionOrNull()).first,
                    serviceErrorDetail = failureState(statusResult.exceptionOrNull()).second,
                    offline = listOf(accountResult, appsResult).any { it.exceptionOrNull() is AceFailure.Offline },
                    applicationsErrorKind = failureState(appsResult.exceptionOrNull()).first,
                    applicationsErrorDetail = failureState(appsResult.exceptionOrNull()).second,
                    sessionEnded = sessionEnded,
                )
            }
        }
    }

    /**
     * Re-reads what changes elsewhere, without touching the screen while it does.
     *
     * Home is the tab the user returns to after editing their profile on the web, and
     * after another device signs in. Reloading only on pull-to-refresh meant the
     * overview could sit on a stale name or a stale application list indefinitely. This
     * is deliberately quiet: no loading state, no spinner, failures are ignored, because
     * a background check must never replace good content with an error.
     */
    fun refreshQuietly() {
        if (_state.value.loading || _state.value.refreshing) return
        viewModelScope.launch {
            // These reads are independent, so returning from the browser should cost one
            // round trip's latency rather than serialising profile and grant checks.
            val accountDeferred = async { runCatchingCancellable { accounts.me() } }
            val appsDeferred = async { runCatchingCancellable { accounts.connectedApps() } }
            val account = accountDeferred.await()
            val apps = appsDeferred.await()
            _state.update { current ->
                current.copy(
                    account = account.getOrNull() ?: current.account,
                    applications = apps.getOrNull() ?: current.applications,
                    // Only a successful read proves the connection is back.
                    offline = current.offline && account.isFailure && apps.isFailure,
                    // An ended session is not a failure to swallow: it returns to sign-in.
                    sessionEnded = current.sessionEnded ||
                        account.exceptionOrNull() is AceFailure.SessionExpired ||
                        apps.exceptionOrNull() is AceFailure.SessionExpired,
                )
            }
        }
    }

    fun sessionEndedHandled() {
        _state.update { it.copy(sessionEnded = false) }
    }

    fun retryApplications() {
        viewModelScope.launch {
            _state.update { it.copy(applicationsErrorKind = null, applicationsErrorDetail = null) }
            runCatchingCancellable { accounts.connectedApps() }
                .onSuccess { apps -> _state.update { it.copy(applications = apps) } }
                .onFailure { error ->
                    val (kind, detail) = failureState(error)
                    _state.update { it.copy(applicationsErrorKind = kind, applicationsErrorDetail = detail) }
                }
        }
    }
}
