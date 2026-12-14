package tab.aid.app.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import tab.aid.app.ui.failureState
import tab.aid.app.ui.runCatchingCancellable
import tab.aid.core.AccountDevice
import tab.aid.core.FailureKind
import tab.aid.core.AccountRepository
import tab.aid.core.AceFailure
import tab.aid.core.ServiceStatus
import tab.aid.core.SessionRepository
import tab.aid.core.ProfileProjector
import tab.aid.core.SessionStatus

/**
 * Security state.
 *
 * What this screen may and may not claim is dictated by the backend contract:
 * the public API exposes the account (`/me`) and service health, but no
 * passkey, authenticator, device or session-list endpoints. So the screen shows
 * verifiable signals only — session state, token freshness, issuer configuration
 * and service health — and links to the identity service for factor management
 * instead of inventing switches that would do nothing.
 */
class SecurityViewModel(
    private val sessions: SessionRepository,
    private val accounts: AccountRepository,
    /** Injected so a test can describe a device without waiting for a real clock. */
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val status: SessionStatus = SessionStatus.Loading,
        val serviceStatus: ServiceStatus? = null,
        val emailVerified: Boolean? = null,
        val email: String? = null,
        /**
         * The account's devices, or null when the list could not be read. Null and empty
         * are different claims: empty means "the service says there are none", null means
         * "we do not know", and the card says which.
         */
        val devices: List<AccountDevice>? = null,
        /** Read failures as (kind, producer detail): the screen words them. */
        val errorKind: FailureKind? = null,
        val errorDetail: String? = null,
        val refreshing: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, errorKind = null, errorDetail = null) }
            // sessionStatus is a cold Flow: first() reads the current emission.
            val status = sessions.sessionStatus.first()
            // The two reads are independent; running them together halves the time the
            // screen spends in its loading state on a cold network.
            val meDeferred = async { runCatchingCancellable { accounts.me() } }
            val healthDeferred = async { runCatchingCancellable { accounts.serviceStatus() } }
            val devicesDeferred = async { runCatchingCancellable { accounts.devices() } }
            val me = meDeferred.await()
            val health = healthDeferred.await()
            val devices = devicesDeferred.await()

            val sessionEnded = me.exceptionOrNull() is AceFailure.SessionExpired
            _state.value = UiState(
                loading = false,
                status = if (sessionEnded) SessionStatus.SignedOut else status,
                serviceStatus = health.getOrNull(),
                emailVerified = me.getOrNull()?.let { account -> ProfileProjector.isEmailVerified(account.claims) },
                email = me.getOrNull()?.email,
                devices = devices.getOrNull(),
                errorKind = failureState(me.exceptionOrNull() ?: health.exceptionOrNull()).first,
                errorDetail = failureState(me.exceptionOrNull() ?: health.exceptionOrNull()).second,
            )
        }
    }

    /**
     * Explicit recheck. Unlike [load] it does not blank the screen: it flips to a busy
     * state and keeps the last known values, which is what the "Recheck now" control
     * promises and what stops a healthy session from looking signed out for a second.
     */
    fun refresh() {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true, errorKind = null, errorDetail = null) }
            // sessionStatus is a cold Flow: first() reads the current emission.
            val status = sessions.sessionStatus.first()
            val meDeferred = async { runCatchingCancellable { accounts.me(fresh = true) } }
            val healthDeferred = async { runCatchingCancellable { accounts.serviceStatus() } }
            val devicesDeferred = async { runCatchingCancellable { accounts.devices() } }
            val me = meDeferred.await()
            val health = healthDeferred.await()
            val devices = devicesDeferred.await()
            val sessionEnded = me.exceptionOrNull() is AceFailure.SessionExpired
            _state.update { current ->
                current.copy(
                    refreshing = false,
                    status = if (sessionEnded) SessionStatus.SignedOut else status,
                    serviceStatus = health.getOrNull() ?: current.serviceStatus,
                    emailVerified = me.getOrNull()
                        ?.let { account -> ProfileProjector.isEmailVerified(account.claims) }
                        ?: current.emailVerified,
                    email = me.getOrNull()?.email ?: current.email,
                    // A failed read keeps what is already shown rather than claiming the
                    // account has no devices.
                    devices = devices.getOrNull() ?: current.devices,
                    errorKind = failureState(me.exceptionOrNull() ?: health.exceptionOrNull()).first,
                errorDetail = failureState(me.exceptionOrNull() ?: health.exceptionOrNull()).second,
                )
            }
        }
    }


    /**
     * How long ago a device was last seen, in whole minutes, or null when the timestamp
     * cannot be read.
     *
     * A number, not a sentence: the wording lives in `LastSeenCopy`, where the resources
     * are, and the plural forms live in `res/values/strings.xml`. Relative time is used
     * because an absolute timestamp is only meaningful if the reader knows the phone's
     * timezone matched the server's; the age is what the question "is that me?" turns on.
     * A future timestamp means the clock disagrees, so it returns null and the row says
     * nothing rather than something wrong.
     */
    fun lastSeenAgeMinutes(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val seen = runCatching { java.time.Instant.parse(raw).toEpochMilli() }.getOrNull() ?: return null
        val age = (clock() - seen) / 60_000L
        return age.takeIf { it >= 0 }
    }

    val issuer: String get() = sessions.config.issuer


}
