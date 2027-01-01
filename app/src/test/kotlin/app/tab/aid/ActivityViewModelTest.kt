package app.tab.aid

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import app.tab.aid.ui.activity.ActivityViewModel
import tab.aid.core.AccountRepository
import tab.aid.core.AceFailure
import tab.aid.core.ActivityPage
import tab.aid.core.FailureKind

/**
 * Activity paging and failure behaviour.
 *
 * The endpoint is offset-paged with no documented cursor, so the only paging rule the
 * app can stand behind is "fetch the next offset while pages come back full". These
 * tests pin that rule down, plus the two failure modes the rest of the app treats
 * specially: offline (keep what we have) and session expiry (end the session).
 */
class ActivityViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsTheFirstPageOnStart() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.loading)
        assertEquals(TestAccounts.activity.size, state.entries.size)
        assertNull(state.errorKind)
        // Page 0 is requested with no cursor, at the contract's documented default size.
        assertEquals(listOf(Triple(25, 0, null)), accounts.activityCalls)
        // No cursor in the answer means there is nothing more to ask for.
        assertFalse(state.hasMore)
    }

    @Test
    fun aCursorOffersTheNextPageAndIsSentBackVerbatim() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            activityResult = { limit, _, cursor ->
                // Two pages of `limit` rows, with a cursor at the end of the first only.
                val startIndex = if (cursor == "cursor-1") limit else 0
                val page = (startIndex until startIndex + limit).map { index ->
                    TestAccounts.activity.first().copy(id = "log-$index")
                }
                ActivityPage(
                    entries = page,
                    nextCursor = if (cursor == null) "cursor-1" else null,
                )
            }
        }
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.hasMore)

        viewModel.loadMore()
        advanceUntilIdle()

        // The opaque cursor goes back unchanged, with the page number it belongs to;
        // nothing is derived from an offset.
        assertEquals(
            listOf(Triple(25, 0, null), Triple(25, 1, "cursor-1")),
            accounts.activityCalls,
        )
        assertEquals(50, viewModel.state.value.entries.size)
        // De-duplication keeps ids unique even if the service overlaps pages.
        assertEquals(50, viewModel.state.value.entries.map { it.id }.distinct().size)
    }

    // Two pages is the case that hides a counter that never advances: page 0 then page 1
    // looks correct, and page 2 silently asks for page 1 again. Three pages is the minimum
    // that can tell the two apart.
    @Test
    fun thePageCounterAdvancesWithEachPage() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            activityResult = { limit, _, cursor ->
                val index = cursor?.removePrefix("cursor-")?.toInt() ?: 0
                ActivityPage(
                    entries = (0 until limit).map { offset ->
                        TestAccounts.activity.first().copy(id = "log-$index-$offset")
                    },
                    nextCursor = if (index < 3) "cursor-${index + 1}" else null,
                )
            }
        }
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()
        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(
            listOf(Triple(25, 0, null), Triple(25, 1, "cursor-1"), Triple(25, 2, "cursor-2")),
            accounts.activityCalls,
        )
    }

    @Test
    fun theDepthCapStopsPagingBeforeTheServerRefuses() = runTest(dispatcher) {
        // Every page claims there is another, so only the app's own depth guard can stop it.
        // Pages are empty to keep 500 rounds of de-duplication cheap.
        val accounts = FakeAccountRepository().apply {
            activityResult = { _, page, _ -> ActivityPage(entries = emptyList(), nextCursor = "c-$page") }
        }
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()

        // Each call must settle before the next: the guard reads state that the previous
        // request writes, so queueing them all against one snapshot would test nothing.
        repeat(AccountRepository.MAX_ACTIVITY_PAGE_DEPTH + 5) {
            viewModel.loadMore()
            advanceUntilIdle()
        }

        val pages = accounts.activityCalls.map { it.second }
        assertTrue("no request may exceed the cap: $pages", pages.all { it < AccountRepository.MAX_ACTIVITY_PAGE_DEPTH })
        // It stops at the last servable page rather than a page before it.
        assertEquals(AccountRepository.MAX_ACTIVITY_PAGE_DEPTH - 1, pages.last())
        // And the screen stops offering more, rather than showing a footer that never loads.
        assertFalse(viewModel.state.value.hasMore)
    }

    @Test
    fun aPageLimitStopsPagingAndIsNotAnError() = runTest(dispatcher) {
        // The first page offers more; the second is refused at the depth cap.
        val accounts = FakeAccountRepository().apply {
            activityResult = { _, page, _ ->
                if (page == 0) ActivityPage(entries = emptyList(), nextCursor = "c-0", total = 730)
                else throw AceFailure.ActivityPageLimit()
            }
        }
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()
        assertEquals(730, viewModel.state.value.total)

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.depthLimited)
        assertNull(state.errorKind)
        assertFalse(state.hasMore)
    }

    @Test
    fun aFailedOlderPageIsFlaggedSoScrollingDoesNotRetryIt() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        accounts.activityResult = { _, _, _ -> ActivityPage(TestAccounts.activity, nextCursor = "next") }
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()

        accounts.activityResult = { _, _, _ -> throw AceFailure.Offline() }
        viewModel.loadMore()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.loadMoreFailed)
        assertEquals(TestAccounts.activity.size, viewModel.state.value.entries.size)
    }

    @Test
    fun offlineKeepsTheEntriesItAlreadyHad() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()

        accounts.activityResult = { _, _, _ -> throw AceFailure.Offline() }
        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.offline)
        assertNull(state.errorKind)
        assertEquals(TestAccounts.activity.size, state.entries.size)
    }

    @Test
    fun anExpiredSessionIsReportedForTheShellToEnd() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            activityResult = { _, _, _ -> throw AceFailure.SessionExpired() }
        }
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.sessionEnded)
        assertNull(state.errorKind)
        assertTrue(state.entries.isEmpty())
    }

    @Test
    fun aServerErrorIsShownWithoutSoundingLikeAnEmptyList() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            activityResult = { _, _, _ -> throw AceFailure.ServerError("The log service is down.") }
        }
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()

        val state = viewModel.state.value
        // The kind is ServerError, not Unknown: AceFailure.ServerError maps to its own
        // FailureKind, and Unknown is only for a 400/409/422 answer or an unmapped throw.
        // Asserting Unknown here would have meant the screen had to use the detail to
        // decide what to say, which is the thing FailureKind exists to avoid.
        assertEquals(FailureKind.ServerError, state.errorKind)
        // The detail is dropped for this kind: failureMessage() has a translatable
        // sentence for ServerError, and a server-authored English string placed above it
        // would be untranslated copy on six locales.
        assertEquals(null, state.errorDetail)
        assertFalse(state.isEmpty)
    }

    @Test
    fun refreshKeepsTheRowsOnScreenAndAsksForFreshData() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()
        // The rows must still be there *while* the pull is in flight, so the refresh has to
        // be held open. Letting it complete and then reading `refreshing` asserts nothing:
        // an in-memory fake finishes the whole call inside one runCurrent(), which is why
        // this asserted a mid-flight state that had already passed.
        val refreshGate = CompletableDeferred<Unit>()
        accounts.activityGate = refreshGate

        val beforeRefresh = accounts.activityCalls.size

        viewModel.refresh()
        runCurrent()

        // Mid-flight the list must still be there; a pull-to-refresh that blanks the
        // screen looks like data loss on a slow connection.
        assertEquals(TestAccounts.activity.size, viewModel.state.value.entries.size)
        assertTrue(viewModel.state.value.refreshing)
        // `loading` gates the *initial* load, so a pull over an already-loaded list must
        // not raise it — that is what would blank the screen.
        assertFalse(viewModel.state.value.loading)

        refreshGate.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.refreshing)
        // Exactly one refresh request: the pull asked for fresh data once, not more.
        assertEquals(beforeRefresh + 1, accounts.activityCalls.size)
    }

    @Test
    fun aSecondPullWhileRefreshingIsIgnored() = runTest(dispatcher) {
        val accounts = FakeAccountRepository()
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()

        val refreshGate = CompletableDeferred<Unit>()
        accounts.activityGate = refreshGate
        val beforeRefresh = accounts.activityCalls.size

        // The guard is "a second pull while refreshing is ignored", so the second pull has
        // to happen while the first is still in flight — hence the gate.
        viewModel.refresh()
        runCurrent()
        viewModel.refresh()
        runCurrent()

        refreshGate.complete(Unit)
        advanceUntilIdle()

        // Two pulls, one request: the second was dropped. Counting from zero treated the
        // constructor's initial load as one of them and expected 2 for two requests.
        assertEquals(beforeRefresh + 1, accounts.activityCalls.size)
    }

    @Test
    fun aSuccessfulLoadClearsAnEarlierSessionEndedNotice() = runTest(dispatcher) {
        val accounts = FakeAccountRepository().apply {
            activityResult = { _, _, _ -> throw AceFailure.SessionExpired() }
        }
        val viewModel = ActivityViewModel(accounts)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.sessionEnded)

        // The repository takes (limit, page, cursor); the page is unused here because this
        // test only recovers the first one.
        accounts.activityResult = { limit, _, _ ->
            ActivityPage(entries = TestAccounts.activity.take(limit), nextCursor = null)
        }
        viewModel.load()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.sessionEnded)
        assertEquals(TestAccounts.activity.size, viewModel.state.value.entries.size)
    }
}
