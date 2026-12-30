package tab.aid.app.ui.identity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tab.aid.core.Account
import tab.aid.core.AccountRepository
import tab.aid.core.ProfileChange
import tab.aid.app.ui.failureState
import tab.aid.app.ui.runCatchingCancellable
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind
import tab.aid.core.ProfileProjector
import tab.aid.core.SessionRepository
import tab.aid.core.SessionStatus

/**
 * Identity (profile) state.
 *
 * The profile is read from OIDC UserInfo through the SDK first (that is the
 * authoritative claim set the session was issued for) and falls back to the
 * identity service's own `GET /me` for whatever UserInfo does not carry.
 * Editing is not offered here: Ace ID documents profile editing on the identity
 * service, and there is no public write contract for it.
 */
class IdentityViewModel(
    private val sessions: SessionRepository,
    private val accounts: AccountRepository,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val account: Account? = null,
        val emailVerified: Boolean? = null,
        /** Read failures as (kind, producer detail): the screen words them. */
        val errorKind: FailureKind? = null,
        val errorDetail: String? = null,
        val refreshing: Boolean = false,
        /** Whether the Edit profile sheet is up. */
        val editorOpen: Boolean = false,
        val saving: Boolean = false,
        /** The last save's failure, worded by the screen like any other failure. */
        val saveErrorKind: FailureKind? = null,
        val saveErrorDetail: String? = null,
        /** Bumped after each successful save so the screen can confirm once. */
        val savedAt: Int = 0,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        load()
    }

    /**
     * Loads the claim set without a redundant round trip.
     *
     * The session's own account is already the UserInfo projection the SDK holds, so it
     * is used first; only when it is empty does this touch UserInfo or `/me`. Both of
     * those are cached and coalesced in the repository, so a tab switch is a no-op.
     */
    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = it.account == null, errorKind = null, errorDetail = null) }
            // sessionStatus is a cold Flow: first() reads the current emission.
            val fromSession = (sessions.sessionStatus.first() as? SessionStatus.SignedIn)?.account
                ?.takeIf { it.subject.isNotBlank() }
            if (fromSession != null) {
                // The happy path: the session already holds this projection, so mounting
                // the tab costs nothing. Anything the session cannot know about arrives
                // with the next explicit refresh.
                _state.value = UiState(loading = false, account = fromSession, emailVerified = fromSession.emailVerifiedOrNull())
                return@launch
            }

            val resolved = try {
                Result.success(sessions.refreshProfile())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                runCatchingCancellable { accounts.me(fresh = false) }
            }
            val account = resolved.getOrNull()
            _state.value = UiState(
                loading = false,
                account = account,
                emailVerified = account?.emailVerifiedOrNull(),
                // An ended session is its own state, and the screen has a surface for it;
                // anything else is a kind the screen words. A successful read is
                // failureState(null) -> no kind, which is the `account != null` case this
                // `when` used to special-case before failureState() got that right.
                errorKind = when {
                    resolved.exceptionOrNull() is AceFailure.SessionExpired -> FailureKind.SessionExpired
                    else -> failureState(resolved.exceptionOrNull()).first
                },
                errorDetail = failureState(resolved.exceptionOrNull()).second,
            )
        }
    }

    fun openEditor() {
        _state.update { it.copy(editorOpen = true, saveErrorKind = null, saveErrorDetail = null) }
    }

    fun closeEditor() {
        if (_state.value.saving) return
        _state.update { it.copy(editorOpen = false) }
    }

    /**
     * Saves a profile edit (`POST /api/me`).
     *
     * Only the changed fields are in [change]; an empty change closes the sheet without a
     * request. The response is the account document, so the state carries the saved values
     * straight away; the session's own projection is refreshed afterwards so the Overview
     * greeting and the avatar follow (a failure there does not undo the save).
     */
    fun save(change: ProfileChange) {
        if (_state.value.saving) return
        if (change.isEmpty) {
            _state.update { it.copy(editorOpen = false) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, saveErrorKind = null, saveErrorDetail = null) }
            val result = runCatchingCancellable { accounts.updateProfile(change) }
            val account = result.getOrNull()
            if (account != null) {
                runCatchingCancellable { sessions.refreshProfile() }
            }
            _state.update { current ->
                current.copy(
                    saving = false,
                    account = account ?: current.account,
                    editorOpen = account == null,
                    savedAt = if (account != null) current.savedAt + 1 else current.savedAt,
                    saveErrorKind = failureState(result.exceptionOrNull()).first,
                    saveErrorDetail = failureState(result.exceptionOrNull()).second,
                )
            }
        }
    }

    /** Explicit refresh: re-reads UserInfo (bypassing the cache) and keeps old data on failure. */
    fun refresh() {
        if (_state.value.refreshing) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true) }
            val result = runCatchingCancellable { sessions.refreshProfile() }
            _state.update { current ->
                val account = result.getOrNull() ?: current.account
                current.copy(
                    refreshing = false,
                    account = account,
                    emailVerified = account?.emailVerifiedOrNull(),
                    errorKind = failureState(result.exceptionOrNull()).first,
                    errorDetail = failureState(result.exceptionOrNull()).second,
                )
            }
        }
    }

    /**
     * Null when the claim is absent (so the screen can stay silent) but otherwise the
     * single [ProfileProjector] rule applies — `/me` sends a boolean, some providers a
     * string, and only one place should care which.
     */
    private fun Account.emailVerifiedOrNull(): Boolean? =
        if (claims.containsKey("email_verified")) ProfileProjector.isEmailVerified(claims) else null
}
