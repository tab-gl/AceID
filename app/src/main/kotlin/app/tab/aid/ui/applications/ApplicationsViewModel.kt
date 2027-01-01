package app.tab.aid.ui.applications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.tab.aid.ui.failureState
import app.tab.aid.ui.runCatchingCancellable
import tab.aid.core.AccountRepository
import tab.aid.core.AceFailure
import tab.aid.core.ConnectedApp
import tab.aid.core.FailureKind

/**
 * Connected applications state (`GET /api/me/connected-apps`).
 *
 * These are *grants*: applications this account has allowed to use Ace ID, not
 * applications the account has registered. The distinction is visible in the UI — a
 * grant can be revoked, and its lifecycle is the grant's, not the registration's.
 *
 * Search is local: the documented list endpoint takes no query parameter, so the app
 * filters what it already holds rather than inventing a server query.
 */
class ApplicationsViewModel(
    private val accounts: AccountRepository,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val refreshing: Boolean = false,
        val applications: List<ConnectedApp> = emptyList(),
        val query: String = "",
        /** The kind of read failure, with the producer's detail when it has one. */
        val errorKind: FailureKind? = null,
        val errorDetail: String? = null,
        val offline: Boolean = false,
        val sessionEnded: Boolean = false,
    ) {
        val visible: List<ConnectedApp>
            get() {
                val needle = query.trim()
                if (needle.isEmpty()) return applications
                return applications.filter { app ->
                    (listOfNotNull(app.clientName, app.clientId, app.grantId) + app.scopes)
                        .any { it.contains(needle, ignoreCase = true) }
                }
            }

        /**
         * "No applications yet" is a claim about the account, so it is only made when a
         * real answer arrived. Offline with nothing cached is not an empty list, and
         * saying so would be a lie the user cannot see through.
         */
        val isEmpty: Boolean
            get() = !loading && !offline && !sessionEnded && errorKind == null && applications.isEmpty()
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = it.applications.isEmpty(), errorKind = null, errorDetail = null) }
            runCatchingCancellable { accounts.connectedApps() }
                .onSuccess { apps ->
                    _state.update { it.copy(loading = false, applications = apps, errorKind = null, errorDetail = null) }
                }
                .onFailure { error ->
                    _state.update {
                        // Offline and an ended session are shown by their own surfaces, so
                        // they deliberately do not also become an error card.
                        it.copy(
                            loading = false,
                            errorKind = when (error) {
                                is AceFailure.Offline, is AceFailure.SessionExpired -> null
                                else -> failureState(error).first
                            },
                            errorDetail = failureState(error).second,
                            offline = error is AceFailure.Offline,
                            sessionEnded = error is AceFailure.SessionExpired,
                        )
                    }
                }
        }
    }

    fun refresh() {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            runCatchingCancellable { accounts.connectedApps() }
                .onSuccess { apps -> _state.update { it.copy(
                        refreshing = false,
                        applications = apps,
                        errorKind = null,
                        errorDetail = null,
                        offline = false,
                        sessionEnded = false,
                    ) } }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            refreshing = false,
                            errorKind = when (error) {
                                is AceFailure.Offline, is AceFailure.SessionExpired -> null
                                else -> failureState(error).first
                            },
                            errorDetail = failureState(error).second,
                            offline = error is AceFailure.Offline,
                            sessionEnded = error is AceFailure.SessionExpired,
                        )
                    }
                }
        }
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
    }
}
