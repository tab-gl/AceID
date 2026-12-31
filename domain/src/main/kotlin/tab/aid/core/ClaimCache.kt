package tab.aid.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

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
 *   the cached entry, so "refresh" always means refresh. A fetch already in flight may
 *   finish for the caller that started it, but it is detached and cannot publish into the
 *   next session's cache.
 * - **Failures are never cached.** A blip is retried by the next caller rather than
 *   serving a stale error for two minutes. A trusted seed written while a fetch is in
 *   flight survives that fetch's failure.
 */
class ClaimCache(
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val now: () -> Long = { System.currentTimeMillis() },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob()),
) {

    private class Entry(val account: Account, val storedAt: Long, val authoritative: Boolean)

    /** All entry, generation, and in-flight mutations share this lock. */
    private val lock = Any()
    private var entry: Entry? = null
    private var inFlight: Deferred<Result<Account>>? = null

    /**
     * Bumped by invalidation and trusted replacement. A fetch captures this value before
     * it starts and refuses to publish when it no longer matches, so a request already in
     * flight for one session cannot repopulate the cache after sign-out or account switch.
     */
    private var generation: Long = 0

    /** Tracks entry writes so a failed old fetch cannot clear a newer trusted seed. */
    private var entryRevision: Long = 0

    private val _invalidations = MutableSharedFlow<Unit>(extraBufferCapacity = 1, replay = 0)
    val invalidations: SharedFlow<Unit> = _invalidations.asSharedFlow()

    private fun isFresh(candidate: Entry): Boolean = now() - candidate.storedAt <= ttlMillis

    /** A cached account that is still fresh, or null. Never triggers work. */
    suspend fun peek(): Account? = synchronized(lock) { entry?.takeIf(::isFresh)?.account }

    /**
     * Whether the fresh cached account came from a network read rather than a local seed.
     *
     * The SDK's projection is a cheap first paint, but it is not the account document:
     * `/api/me` adds fields the token does not carry (the avatar's `avatar_url`, the
     * `username` handle). A caller that needs those can ask for a network read instead of
     * trusting the seed, and does it only until one network answer has landed.
     */
    suspend fun isAuthoritative(): Boolean = synchronized(lock) {
        entry?.takeIf(::isFresh)?.authoritative == true
    }

    /**
     * Returns the cached account, joins the in-flight fetch, or starts [fetch].
     *
     * [force] bypasses the freshness check but still joins an in-flight request, which is
     * what stops a pull-to-refresh from racing a screen that is already loading. The shared
     * fetch belongs to [scope], not its first waiter, so one caller being cancelled does
     * not cancel work or make another caller start a duplicate request.
     */
    suspend fun get(force: Boolean = false, fetch: suspend () -> Account): Account {
        val (cached, pending) = synchronized(lock) {
            val fresh = if (force) null else entry?.takeIf(::isFresh)?.account
            if (fresh != null) {
                fresh to null
            } else {
                val shared = inFlight ?: startFetchLocked(fetch)
                null to shared
            }
        }
        cached?.let { return it }
        val shared = checkNotNull(pending)
        shared.start()
        // The failure travels in the Result, so it reaches this caller only: a fetch that
        // throws must not cancel the scope it was started on (a screen's scope would die
        // on one network blip).
        return shared.await().getOrThrow()
    }

    /** Must be called with [lock] held. The lazy job cannot run until a caller starts it. */
    private fun startFetchLocked(fetch: suspend () -> Account): Deferred<Result<Account>> {
        val generationAtStart = generation
        val entryRevisionAtStart = entryRevision
        val pending = scope.async(start = CoroutineStart.LAZY) {
            try {
                val account = fetch()
                synchronized(lock) {
                    // Invalidation/replacement may have happened while the request was out.
                    // It can still answer its original caller, but never seed a newer session.
                    if (generation == generationAtStart) {
                        // A network read is authoritative: it is the service's own document,
                        // not a local projection that may be missing fields.
                        entry = Entry(account, now(), authoritative = true)
                        entryRevision += 1
                    }
                }
                Result.success(account)
            } catch (error: CancellationException) {
                // Cancellation is not a failure to report: it must end the job as cancelled.
                throw error
            } catch (error: Throwable) {
                synchronized(lock) {
                    // Clear a stale entry after a failed forced refresh, but only if neither
                    // the session nor the cache entry has changed since this request began.
                    if (generation == generationAtStart && entryRevision == entryRevisionAtStart) {
                        entry = null
                        entryRevision += 1
                    }
                }
                Result.failure(error)
            }
        }
        inFlight = pending
        // Clear only after the shared fetch has completed; until then force-refresh callers
        // still join this Deferred instead of opening a duplicate request in the completion
        // window between publishing the entry and returning from the coroutine.
        pending.invokeOnCompletion {
            synchronized(lock) {
                if (inFlight === pending) inFlight = null
            }
        }
        return pending
    }

    /** Puts a value already trusted (for example the SDK's local session) in the cache. */
    suspend fun put(account: Account) = installTrusted(account)

    /**
     * Replaces whatever is cached, detaching and cancelling a fetch for the previous
     * account. The new account is visible atomically with the generation change.
     */
    suspend fun replace(account: Account) = installTrusted(account)

    private fun installTrusted(account: Account) {
        val previous = synchronized(lock) {
            generation += 1
            entryRevision += 1
            entry = Entry(account, now(), authoritative = false)
            inFlight.also { inFlight = null }
        }
        previous?.cancel()
    }

    /**
     * Seeds a value only when there is nothing fresh to keep.
     *
     * Used by session restore: the SDK's stored projection can be older than a refresh
     * that has already landed, and overwriting would regress the screen. A network fetch
     * already in flight may still replace this seed on success, but its failure will not
     * erase it.
     */
    suspend fun putIfAbsent(account: Account) {
        synchronized(lock) {
            if (entry?.takeIf(::isFresh) == null) {
                entry = Entry(account, now(), authoritative = false)
                entryRevision += 1
            }
        }
    }

    fun putIfAbsentAsync(account: Account) {
        scope.launch { putIfAbsent(account) }
    }

    fun putAsync(account: Account) {
        scope.launch { put(account) }
    }

    /**
     * Drops the cached entry synchronously and detaches any in-flight fetch. New callers
     * can start work for the new session immediately; the old request is not cancelled
     * out from underneath its original caller, but its generation prevents it from writing
     * a stale answer back into the cache.
     */
    fun invalidate() {
        synchronized(lock) {
            generation += 1
            entryRevision += 1
            entry = null
            inFlight = null
        }
        _invalidations.tryEmit(Unit)
    }

    companion object {
        /** Long enough to cover a walk through the shell, short enough to notice edits. */
        const val DEFAULT_TTL_MILLIS: Long = 120_000
    }
}
