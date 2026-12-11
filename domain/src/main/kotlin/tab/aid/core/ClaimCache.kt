package tab.aid.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Process-wide claim cache.
 *
 * Ace ID's account object comes from three places that all describe the same thing: the
 * OIDC profile the SDK already holds (`getAccount`, a local read), `GET /me` and
 * UserInfo (`getProfile(cache = false)`), both network round trips. Before this cache
 * one journey through the shell fetched that object three times — once per screen — and
 * again on every tab switch.
 *
 * The rules that keep a cache from becoming a bug:
 *
 * - **Coalescing.** Concurrent callers share one in-flight request, so several screens
 *   mounting together produce one network call.
 * - **Short TTL.** Account data changes rarely and is not a security decision; two
 *   minutes removes the repeat traffic and is short enough that a profile edited on the
 *   web shows up without an explicit refresh.
 * - **Explicit invalidation.** Sign-out, a rejected token and an account switch all drop
 *   it, so "refresh" always means refresh. Dropping is synchronous: clearing it on a
 *   background dispatcher left a window where the next reader — or the next sign-in —
 *   was served the previous account's claims.
 * - **Failures are never cached.** A blip is retried by the next caller rather than
 *   serving a stale error for two minutes.
 */
class ClaimCache(
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob()),
) {

    private class Entry(val account: Account, val storedAt: Long)

    private val mutex = Mutex()
    private var entry: Entry? = null
    private var inFlight: Deferred<Account>? = null

    /**
     * Bumped by every [invalidate]. A fetch captures this before it starts and refuses to
     * publish when it no longer matches, so a request that was already in flight for the
     * signed-out account cannot repopulate the cache afterwards.
     *
     * Guarded by [mutex] for writes and read under it, which is why it is a plain `Long`
     * and not an atomic: every access already holds the lock.
     */
    private var generation: Long = 0

    private val _invalidations = MutableSharedFlow<Unit>(extraBufferCapacity = 1, replay = 0)
    val invalidations: SharedFlow<Unit> = _invalidations.asSharedFlow()

    private fun isFresh(candidate: Entry): Boolean = now() - candidate.storedAt <= ttlMillis

    /** A cached account that is still fresh, or null. Never triggers work. */
    suspend fun peek(): Account? = mutex.withLock { entry?.takeIf(::isFresh)?.account }

    /**
     * Returns the cached account, joins the in-flight fetch, or starts [fetch].
     *
     * [force] bypasses the freshness check but still joins an in-flight request, which is
     * what stops a pull-to-refresh from racing a screen that is already loading.
     */
    suspend fun get(force: Boolean = false, fetch: suspend () -> Account): Account {
        if (!force) {
            mutex.withLock { entry?.takeIf(::isFresh) }?.let { return it.account }
        }

        val pending: Deferred<Account>
        val owner: Boolean
        val startedIn: Long
        mutex.withLock {
            val running = inFlight
            if (running != null) {
                pending = running
                owner = false
                startedIn = generation
            } else {
                startedIn = generation
                val started = scope.async(start = CoroutineStart.LAZY) { fetch() }
                inFlight = started
                pending = started
                owner = true
            }
        }

        try {
            val account = pending.await()
            // An invalidate() during the fetch means this answer belongs to a session that
            // no longer exists. It is returned to the caller that asked for it, but not
            // stored: publishing it would resurrect a signed-out or replaced account.
            if (owner) {
                mutex.withLock {
                    if (generation == startedIn) entry = Entry(account, now())
                }
            }
            return account
        } catch (error: Throwable) {
            // Nothing failed is worth remembering: the next caller should try again.
            if (owner) mutex.withLock { entry = null }
            throw error
        } finally {
            if (owner) mutex.withLock { if (inFlight === pending) inFlight = null }
        }
    }

    /** Puts a value already trusted (for example the SDK's local session) in the cache. */
    suspend fun put(account: Account) {
        mutex.withLock { entry = Entry(account, now()) }
    }

    /**
     * Replaces whatever is cached, cancelling any fetch that was started for the previous
     * account, and waits for that cancellation to take effect.
     *
     * The suspend form exists for sign-in and account switch, where the ordering *is* the
     * correctness property: [putNow] must not be able to interleave with a fetch that is
     * still going to publish the old account.
     */
    suspend fun replace(account: Account) {
        mutex.withLock {
            generation += 1
            inFlight?.cancel()
            inFlight = null
            entry = Entry(account, now())
        }
    }

    /**
     * Seeds a value only when there is nothing fresh to keep.
     *
     * Used by session restore: the SDK's stored projection can be older than a refresh
     * that has already landed, and overwriting would regress the screen.
     */
    suspend fun putIfAbsent(account: Account) {
        mutex.withLock { if (entry?.takeIf(::isFresh) == null) entry = Entry(account, now()) }
    }

    fun putIfAbsentAsync(account: Account) {
        scope.launch { putIfAbsent(account) }
    }

    fun putAsync(account: Account) {
        scope.launch { put(account) }
    }

    /**
     * Drops everything synchronously: the cached account, any in-flight fetch, and the
     * generation the fetch would need in order to publish.
     *
     * Deliberately not a `launch`. `invalidate()` used to dispatch the clear onto [scope],
     * which meant a read immediately after it — the next screen, or the next sign-in —
     * could still be served the account that had just been dropped. Fire-and-forget is
     * only safe for work that has no observable ordering, and this is exactly the ordering
     * that matters: sign-out, token rejection and account switch all invalidate first and
     * read afterwards.
     *
     * The mutex is not taken here. Taking it would make this suspend, and a suspend clear
     * cannot be used from the non-suspending call sites that need it. Mutations below are
     * main-thread-ordered in this app; the generation check in [get] is what closes the
     * window for a fetch that is still running, and it is checked under the lock.
     */
    fun invalidate() {
        generation += 1
        entry = null
        inFlight?.cancel()
        inFlight = null
        _invalidations.tryEmit(Unit)
    }

    companion object {
        /** Long enough to cover a walk through the shell, short enough to notice edits. */
        const val DEFAULT_TTL_MILLIS: Long = 120_000
    }
}
