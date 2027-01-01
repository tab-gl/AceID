package app.tab.aid.ui.activity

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
import tab.aid.core.ActivityEntry
import tab.aid.core.FailureKind

/**
 * Activity state (`GET /api/me/logs`).
 *
 * Paging is keyset: the opaque cursor from the previous page goes back verbatim, and the
 * page number that cursor belongs to travels beside it because the contract's depth cap
 * counts pages, not rows. Nothing is derived from a page's length — a short page is a page,
 * not a promise that the log has ended, and only a missing cursor ends it.
 */
class ActivityViewModel(
    private val accounts: AccountRepository,
) : ViewModel() {

    data class UiState(
        val loading: Boolean = true,
        val loadingMore: Boolean = false,
        /** Stops scrolling from re-requesting a page that just failed; a tap retries. */
        val loadMoreFailed: Boolean = false,
        val entries: List<ActivityEntry> = emptyList(),
        /** The server's cursor for the next page; null means the log is exhausted. */
        val nextCursor: String? = null,
        /** The page number that cursor belongs to, sent with the next request. */
        val nextPage: Int = 1,
        /** The kind of read failure, with the producer's detail when it has one. */
        val errorKind: FailureKind? = null,
        val errorDetail: String? = null,
        val offline: Boolean = false,
        val sessionEnded: Boolean = false,
        val refreshing: Boolean = false,
        /** The service's total row count, when it reports one (AND-09: "x of y"). */
        val total: Int? = null,
        /**
         * The service refused a page past its depth cap. Older rows exist but only on the
         * web, so this is informational, not an error to retry.
         */
        val depthLimited: Boolean = false,
    ) {
        /** Same rule as Applications: only an answer from the service can be empty. */
        val isEmpty: Boolean get() = !loading && !offline && errorKind == null && entries.isEmpty()
        /**
         * A cursor alone is not "more": at the contract's depth cap the app stops asking, so
         * the screen must stop offering. Promising a page that will never arrive shows a
         * footer spinner that spins forever.
         */
        val hasMore: Boolean
            get() = nextCursor != null && nextPage < AccountRepository.MAX_ACTIVITY_PAGE_DEPTH && !depthLimited
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = it.entries.isEmpty(), errorKind = null, errorDetail = null, sessionEnded = false) }
            runCatchingCancellable { accounts.activity(page = 0) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            loading = false,
                            entries = page.entries,
                            nextCursor = page.nextCursor,
                            nextPage = 1,
                            total = page.total,
                            depthLimited = false,
                            loadMoreFailed = false,
                            errorKind = null,
                            errorDetail = null,
                            offline = false,
                            // A page that loads proves the session is alive again; without
                            // this the screen stays in its "session ended" state for good.
                            sessionEnded = false,
                        )
                    }
                }
                .onFailure { error -> _state.update { it.afterFailure(error) } }
        }
    }

    fun loadMore() {
        val current = _state.value
        val cursor = current.nextCursor ?: return
        // Depth is bounded by the contract, so the app stops at the cap rather than asking
        // for a page the service will refuse.
        if (current.nextPage >= AccountRepository.MAX_ACTIVITY_PAGE_DEPTH) return
        if (current.loadingMore || current.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loadingMore = true, loadMoreFailed = false) }
            // Keyset paging: the cursor is opaque and goes back exactly as it arrived, with
            // the page number that cursor belongs to.
            val requestedPage = current.nextPage
            runCatchingCancellable { accounts.activity(page = requestedPage, cursor = cursor) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            loadingMore = false,
                            // The service is newest-first; a page can overlap the previous
                            // one if rows are written mid-pagination, so ids are de-duplicated.
                            entries = (it.entries + page.entries).distinctBy { entry -> entry.id },
                            nextCursor = page.nextCursor,
                            // The page just served was requestedPage; the cursor that came
                            // back belongs to the one after it. Resetting this to 1 made the
                            // app ask for page 1 forever: two pages looked right, and the
                            // third was a duplicate request the tests never made.
                            nextPage = requestedPage + 1,
                            total = page.total,
                            errorKind = null,
                            errorDetail = null,
                            offline = false,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        if (error is AceFailure.ActivityPageLimit) {
                            // Not a failure to retry: stop asking and say where the rest is.
                            it.copy(loadingMore = false, nextCursor = null, depthLimited = true)
                        } else {
                            it.copy(loadMoreFailed = true).afterFailure(error)
                        }
                    }
                }
        }
    }

    /** Pull-to-refresh: keeps the rows on screen, guarded against a double pull. */
    fun refresh() {
        val current = _state.value
        if (current.refreshing || current.loading) return
        viewModelScope.launch {
            _state.update { it.copy(refreshing = true, errorKind = null, errorDetail = null) }
            runCatchingCancellable { accounts.activity(page = 0) }
                .onSuccess { page ->
                    _state.update {
                        it.copy(
                            refreshing = false,
                            entries = page.entries,
                            nextCursor = page.nextCursor,
                            nextPage = 1,
                            total = page.total,
                            depthLimited = false,
                            loadMoreFailed = false,
                            errorKind = null,
                            errorDetail = null,
                            offline = false,
                            sessionEnded = false,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(refreshing = false).afterFailure(error)
                    }
                }
        }
    }

    private fun UiState.afterFailure(error: Throwable): UiState = copy(
        loading = false,
        loadingMore = false,
        // Offline and an ended session have their own surfaces; they are not an error card.
        errorKind = when (error) {
            is AceFailure.Offline, is AceFailure.SessionExpired -> null
            else -> failureState(error).first
        },
        errorDetail = failureState(error).second,
        offline = error is AceFailure.Offline,
        sessionEnded = error is AceFailure.SessionExpired,
    )
}
