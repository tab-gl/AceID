package tab.aid.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cache exists to remove repeat traffic, so its tests are about traffic:
 * how many times the fetch ran, and what a failure leaves behind.
 */
class ClaimCacheTest {

    private val account = Account("subject-1", "Yash", "yash@example.test", "yash", null)

    @Test
    fun concurrentCallersShareOneFetch() = runTest {
        var calls = 0
        val cache = ClaimCache(scope = backgroundScope)
        val results = (1..5).map {
            async {
                cache.get { calls += 1; yield(); account }
            }
        }.awaitAll()

        assertEquals(1, calls)
        assertTrue(results.all { it == account })
    }

    @Test
    fun aCachedValueIsServedWithoutFetching() = runTest {
        var calls = 0
        var clock = 0L
        val cache = ClaimCache(scope = backgroundScope, now = { clock })
        cache.get { calls += 1; account }

        clock = 60_000
        cache.get { calls += 1; account }

        assertEquals(1, calls)
    }

    @Test
    fun theValueExpiresAfterTheTtl() = runTest {
        var calls = 0
        var clock = 0L
        val cache = ClaimCache(ttlMillis = 1_000, scope = backgroundScope, now = { clock })
        cache.get { calls += 1; account }

        clock = 1_001
        cache.get { calls += 1; account }

        assertEquals(2, calls)
    }

    @Test
    fun forceBypassesAFreshValueButNotAnInFlightOne() = runTest {
        var calls = 0
        val cache = ClaimCache(scope = backgroundScope)
        cache.get { calls += 1; account }

        cache.get(force = true) { calls += 1; account }
        assertEquals(2, calls)

        // A forced call while another is running joins it instead of doubling the request.
        val first = async { cache.get(force = true) { calls += 1; yield(); account } }
        val second = async { cache.get(force = true) { calls += 1; account } }
        first.await(); second.await()
        assertEquals(3, calls)
    }

    @Test
    fun aFailureIsNotCached() = runTest {
        var calls = 0
        val cache = ClaimCache(scope = backgroundScope)
        runCatching { cache.get { calls += 1; throw AceFailure.Offline() } }

        cache.get { calls += 1; account }

        assertEquals(2, calls)
        assertTrue(cache.peek() != null)
    }

    @Test
    fun invalidationMakesTheNextReadFetchAgain() = runTest {
        var calls = 0
        val cache = ClaimCache(scope = backgroundScope)
        cache.get { calls += 1; account }
        cache.invalidate()

        assertNull(cache.peek())
        cache.get { calls += 1; account }
        assertEquals(2, calls)
    }

    @Test
    fun aLocallyTrustedValueCanBeStoredWithoutAFetch() = runTest {
        var calls = 0
        val cache = ClaimCache(scope = backgroundScope)
        cache.put(account)

        val result = cache.get { calls += 1; account }

        assertEquals(0, calls)
        assertEquals(account, result)
    }

    @Test
    fun seedingDoesNotOverwriteAFresherValue() = runTest {
        // Restore seeds from the SDK's stored account, which can be older than a refresh
        // that already landed. Seeding is a gap-filler, not an authority.
        var clock = 0L
        val cache = ClaimCache(scope = backgroundScope, now = { clock })
        val fresh = account.copy(displayName = "Fresh")
        val stored = account.copy(displayName = "Stored from last launch")
        cache.put(fresh)

        cache.putIfAbsent(stored)

        assertEquals(fresh, cache.peek())
    }

    @Test
    fun seedingFillsAnEmptyCache() = runTest {
        val cache = ClaimCache(scope = backgroundScope)
        cache.putIfAbsent(account)
        assertEquals(account, cache.peek())
    }

    @Test
    fun seedingReplacesAnExpiredValue() = runTest {
        var clock = 0L
        val cache = ClaimCache(ttlMillis = 1_000, scope = backgroundScope, now = { clock })
        val old = account.copy(displayName = "Old")
        cache.put(old)

        clock = 5_000
        cache.putIfAbsent(account)

        assertEquals(account, cache.peek())
    }

    @Test
    fun invalidationIsVisibleImmediatelyWithNoSuspensionPoint() = runTest {
        // The bug this pins: invalidate() used to launch the clear on a dispatcher, so a
        // read that followed it without suspending still saw the dropped account. Sign-out
        // invalidates and the next screen reads; there is no suspension between them.
        val cache = ClaimCache(scope = backgroundScope)
        cache.get { account }
        assertTrue(cache.peek() != null)

        cache.invalidate()

        assertNull(cache.peek())
    }

    @Test
    fun aFetchThatWasInFlightDuringInvalidationIsNotCached() = runTest {
        // A sign-out can land while a /me fetch is still running. That answer belongs to
        // the session that has just ended, so storing it would bring a signed-out account
        // back to life for the rest of the TTL.
        val cache = ClaimCache(scope = backgroundScope)
        val pending = async { cache.get { yield(); account } }
        // Let the fetch start and suspend inside the block, then drop everything.
        yield()
        cache.invalidate()

        // The caller that asked still receives its answer...
        assertEquals(account, pending.await())
        // ...but nothing was stored.
        assertNull(cache.peek())
    }

    @Test
    fun replaceDropsWhatWasThereSoAnAccountSwitchCannotServeTheOldOne() = runTest {
        val other = account.copy(subject = "subject-2", displayName = "Someone else")
        val cache = ClaimCache(scope = backgroundScope)
        cache.get { account }

        cache.replace(other)

        assertEquals(other, cache.peek())
    }

    @Test
    fun aCancelledOldFetchCannotClearTheAccountInstalledByReplace() = runTest {
        val other = account.copy(subject = "subject-2", displayName = "Someone else")
        val cache = ClaimCache(scope = backgroundScope)
        val started = CompletableDeferred<Unit>()
        val neverCompletes = CompletableDeferred<Account>()
        val oldFetch = async {
            runCatching {
                cache.get(force = true) {
                    started.complete(Unit)
                    neverCompletes.await()
                }
            }
        }
        started.await()

        cache.replace(other)

        val outcome = oldFetch.await()
        assertTrue(outcome.exceptionOrNull() is CancellationException)
        assertEquals(other, cache.peek())
    }
}
