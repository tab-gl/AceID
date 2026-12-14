package tab.aid.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.Response
import tab.aid.core.Account
import tab.aid.core.AccountDevice
import tab.aid.core.AccountRepository
import tab.aid.core.AceErrorMapper
import tab.aid.core.AceFailure
import tab.aid.core.ActivityEntry
import tab.aid.core.ActivityPage
import tab.aid.core.ClaimCache
import tab.aid.core.ConnectedApp
import tab.aid.core.ProfileProjector
import tab.aid.core.ServiceHealth
import tab.aid.core.ServiceStatus
import tab.aid.data.api.AceIdApi
import tab.aid.data.api.ActivityLogDto
import tab.aid.data.api.ActivityLogPageDto
import tab.aid.data.api.ApiErrorBody
import tab.aid.data.api.ConnectedAppDto
import tab.aid.data.api.ConnectedAppsResponse
import tab.aid.data.api.DeviceDto
import tab.aid.data.api.DevicesResponse
import tab.aid.data.api.MeResponse
import tab.aid.data.api.ApiFactory
import tab.aid.data.api.ResponseBodyTooLargeException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * [AccountRepository] over the Ace ID account API.
 *
 * Retry policy: idempotent GETs are retried twice on transport failures and on
 * 5xx/429, with exponential backoff (400 ms, 1200 ms). This mirrors the budget
 * the first-party console uses for reads. Non-GET calls are never added here.
 *
 * Authorisation failures are not retried and 401 is reported as
 * [AceFailure.SessionExpired] so the caller can end the session.
 */
class AceAccountRepository(
    private val api: AceIdApi,
    private val tokenProvider: suspend () -> String,
    private val retryDelaysMillis: List<Long> = listOf(400L, 1_200L),
    private val now: () -> Long = { System.currentTimeMillis() },
    /**
     * Shared claim cache. `GET /me` is the same object every screen asks for, so the
     * repository — not each screen — is the right place to coalesce it.
     */
    private val claims: ClaimCache? = null,
) : AccountRepository {

    /**
     * `GET /me`, cached for [ClaimCache.DEFAULT_TTL_MILLIS] and coalesced across callers.
     *
     * Pass `fresh = true` when the caller's whole purpose is to re-read (pull-to-refresh,
     * the profile screen's explicit refresh) — it still joins an in-flight request.
     */
    override suspend fun me(fresh: Boolean): Account {
        val cache = claims ?: return fetchMe()
        return cache.get(force = fresh) { fetchMe() }
    }

    private suspend fun fetchMe(): Account = withContext(Dispatchers.IO) {
        val response: Response<MeResponse> = execute("me") { token ->
            api.me("Bearer $token")
        }
        val body = response.body() ?: throw AceFailure.ServerError()
        val claims = buildMap<String, Any?> {
            put("sub", body.subject)
            put("name", body.name)
            put("given_name", body.givenName)
            put("middle_name", body.middleName)
            put("family_name", body.familyName)
            put("nickname", body.nickname)
            put("preferred_username", body.preferredUsername ?: body.username)
            put("email", body.email)
            // Unwrapped rather than decoded into Boolean, so "true" from a provider that
            // sends the string still works and an unexpected shape is ignored instead of
            // failing the whole `/me` read.
            put(
                "email_verified",
                body.emailVerified?.let { element ->
                    // booleanOrNull/contentOrNull are JsonPrimitive extensions, and the
                    // field is a JsonElement, so the primitive is unwrapped first. A
                    // non-primitive (an object or array) yields null here and is dropped
                    // by the filterValues below rather than failing the read.
                    (element as? JsonPrimitive)?.let { primitive ->
                        primitive.booleanOrNull
                            ?: primitive.contentOrNull?.equals("true", ignoreCase = true)
                    }
                },
            )
            put("picture", body.picture)
            put("zoneinfo", body.zoneInfo)
            put("locale", body.locale)
        }.filterValues { it != null }
        ProfileProjector.project(claims)
    }

    override suspend fun connectedApps(): List<ConnectedApp> = withContext(Dispatchers.IO) {
        val response: Response<ConnectedAppsResponse> = execute("me/connected-apps") { token ->
            api.connectedApps("Bearer $token")
        }
        // body() is nullable and `orEmpty()` has no overload for a nullable response body,
        // so the empty case is spelled out. Both loops shared the same mistake.
        val body = response.body() ?: ConnectedAppsResponse()
        body.connectedApps.mapNotNull { it.toDomain() }
    }

    override suspend fun devices(): List<AccountDevice> = withContext(Dispatchers.IO) {
        val response: Response<DevicesResponse> = execute("me/devices") { token ->
            api.devices("Bearer $token")
        }
        val body = response.body() ?: DevicesResponse()
        body.devices.mapNotNull { it.toDomain() }
    }

    override suspend fun activity(limit: Int, page: Int, cursor: String?): ActivityPage = withContext(Dispatchers.IO) {
        // The guide caps the page at 100; asking for more would be silently clamped and
        // the app would then think a short page meant exhaustion.
        val pageSize = limit.coerceIn(1, AccountRepository.MAX_ACTIVITY_PAGE_SIZE)
        // Depth is capped at 500 and page numbers start at 0, so 499 is the last one the
        // service will serve. Asking past it is a request the server has refused in advance.
        val pageNumber = page.coerceIn(0, AccountRepository.MAX_ACTIVITY_PAGE_DEPTH - 1)
        val response: Response<ActivityLogPageDto> = execute("me/logs") { token ->
            api.activity("Bearer $token", limit = pageSize, page = pageNumber, cursor = cursor)
        }
        val page = response.body() ?: ActivityLogPageDto()
        val rows = page.rows.mapIndexed { index, dto -> dto.toDomain(index) }
        // Stop exactly when the server says to stop. A cursor is opaque: it is passed back
        // untouched, and its absence ends paging. The old code derived offsets from page
        // sizes, which re-read or skipped rows whenever the server's own page size differed
        // from the one requested.
        val next = (page.nextCursor ?: page.nextCursorCamel ?: page.cursor)?.takeIf { it.isNotBlank() }
        ActivityPage(entries = rows, nextCursor = next)
    }

    override suspend fun serviceStatus(): ServiceStatus = withContext(Dispatchers.IO) {
        // Three independent probes, run together: sequential probes made the dashboard's
        // health card take three timeouts to say "unreachable" instead of one.
        val liveDeferred = async { probe { api.live().isSuccessful }.getOrNull() }
        val readyDeferred = async { probe { api.ready().isSuccessful }.getOrNull() }
        val applicationDeferred = async { probe { api.health() } }
        val live = liveDeferred.await()
        val ready = readyDeferred.await()
        val application = applicationDeferred.await()
        val applicationOk = application.getOrNull()?.takeIf { it.isSuccessful }?.body()?.ok
        val health = when {
            live == true && ready == true && applicationOk != false -> ServiceHealth.Operational
            live == false || ready == false || applicationOk == false -> ServiceHealth.Degraded
            live == null && ready == null && application.isFailure -> ServiceHealth.Unavailable
            else -> ServiceHealth.Unknown
        }
        ServiceStatus(
            health = health,
            live = live,
            ready = ready,
            checkedAtEpochMillis = now(),
        )
    }

    /** Keeps expected probe failures as values without turning coroutine cancellation into data. */
    private suspend fun <T> probe(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Throwable) {
        Result.failure(error)
    }

    /**
     * Runs an authenticated GET with the read retry budget.
     *
     * [label] names the call in diagnostics only; it is never logged with a token.
     * [call] receives the bearer token, which is re-read for every attempt so a
     * refresh that happens between retries is picked up.
     */
    private suspend fun <T> execute(
        label: String,
        call: suspend (String) -> Response<T>,
    ): Response<T> {
        var lastFailure: AceFailure? = null
        // `retryDelaysMillis` is a retry budget, not an attempt budget: the documented
        // policy is "two retries, 400 ms then 1200 ms", so the default two-entry list
        // means one initial attempt plus two retries. Spelled out rather than inlined so
        // the inclusive bound below is obviously right.
        val maxAttempts = retryDelaysMillis.size + 1
        for (attempt in 0 until maxAttempts) {
            // The SDK may need to refresh a token here. Map that separate boundary before
            // making an account request so an SDK/OAuth exception cannot escape raw into
            // screens, and do not retry a one-time refresh-token exchange in this layer.
            val token = try {
                tokenProvider()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                throw SdkFailureMapper.map(error)
            }
            val response = try {
                call(token)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                val mapped = mapTransport(error)
                // This is a deterministic response-contract violation, not a transient
                // transport failure: retrying the same oversized payload repeats the
                // memory risk without changing the outcome.
                val retryable = error !is ResponseBodyTooLargeException && isTransient(mapped)
                if (!retryable || attempt == maxAttempts - 1) throw mapped
                lastFailure = mapped
                delay(retryDelaysMillis[attempt])
                continue
            }

            if (response.isSuccessful) return response

            val failure = mapHttp(response)
            val transient = isRetryableStatus(response.code())
            if (!transient || attempt == maxAttempts - 1) throw failure
            lastFailure = failure
            val retryAfter = response.headers()["Retry-After"]?.toLongOrNull()?.let { (it * 1000).coerceAtMost(2_000) }
            delay(retryAfter ?: retryDelaysMillis[attempt])
        }
        throw lastFailure ?: AceFailure.Unknown()
    }

    private fun mapHttp(response: Response<*>): AceFailure {
        val serverMessage = runCatching {
            response.errorBody()?.string()?.takeIf { it.isNotBlank() }?.let { raw ->
                ApiFactory.json.decodeFromString(ApiErrorBody.serializer(), raw).error
            }
        }.getOrNull()
        return AceErrorMapper.fromStatus(response.code(), serverMessage)
    }

    private fun mapTransport(error: Throwable): AceFailure = when (error) {
        is AceFailure -> error
        is ResponseBodyTooLargeException -> AceFailure.ServerError("Ace ID returned a response this app couldn't read.")
        is SocketTimeoutException -> AceFailure.Timeout()
        is UnknownHostException, is ConnectException -> AceFailure.Offline()
        is SerializationException -> AceFailure.ServerError("Ace ID returned a response this app couldn't read.")
        is IOException -> AceFailure.Offline()
        else -> AceFailure.Unknown()
    }

    /**
     * The same status set the official SDK retries (`src/core/http.ts`,
     * `isRetryableStatus`): 408, 425, 429 and 5xx except 501 and 505. 501 (not
     * implemented) and 505 (version not supported) are deterministic refusals, so
     * repeating them only delays the error.
     */
    private fun isRetryableStatus(code: Int): Boolean =
        code == 408 || code == 425 || code == 429 ||
            (code in 500..599 && code != 501 && code != 505)

    /**
     * Retried: a 5xx or a rate limit, where waiting and asking again is the documented
     * answer.
     *
     * Deliberately not retried: a 4xx (asking again gets the same refusal) and a dropped
     * connection. A device that is offline will stay offline for the next two attempts,
     * so retrying only adds seconds of spinner before the same "You're offline" screen.
     */
    private fun isTransient(failure: AceFailure): Boolean = when (failure) {
        is AceFailure.ServerError, is AceFailure.RateLimited -> true
        else -> false
    }

    /**
     * Formats a server timestamp for display without assuming a locale-specific
     * pattern. The backend sends RFC 3339 (`created_at`); an unparseable value is
     * returned as-is rather than shown as an epoch number.
     */
    /**
     * Maps a log row onto [ActivityEntry].
     *
     * The service does not publish this schema, so field names are accepted as
     * alternatives and an unreadable timestamp becomes `null` rather than a fabricated
     * date. The identifier is the server's when present; otherwise it is derived from
     * the row's position and content so `LazyColumn` still has a stable key.
     */
    private fun ActivityLogDto.toDomain(index: Int): ActivityEntry {
        val stamp = createdAt ?: occurredAt ?: timestamp
        val action = action ?: title ?: event ?: type
        val categoryValue = category
        val idValue = id ?: "log-$index-${stamp.orEmpty()}-${action.orEmpty()}"
        return ActivityEntry(
            id = idValue,
            occurredAtEpochSeconds = parseEpochSeconds(stamp),
            category = categoryValue?.takeIf { it.isNotBlank() },
            action = action?.takeIf { it.isNotBlank() },
            detail = (detail ?: description ?: message ?: metadata)?.takeIf { it.isNotBlank() },
            securityRelevant = listOfNotNull(categoryValue, action, detail, description, message)
                .any { it.contains("security", ignoreCase = true) || it.contains("password", ignoreCase = true) ||
                    it.contains("passkey", ignoreCase = true) || it.contains("device", ignoreCase = true) },
        )
    }

    /**
     * RFC 3339 or a bare epoch-seconds/epoch-millis number. Anything else is `null`:
     * the UI then shows the row without a time rather than a wrong one.
     */
    private fun parseEpochSeconds(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        raw.toLongOrNull()?.let { value -> return if (value > 100_000_000_000L) value / 1000 else value }
        return runCatching { java.time.Instant.parse(raw).epochSecond }.getOrNull()
            ?: runCatching { java.time.OffsetDateTime.parse(raw).toInstant().epochSecond }.getOrNull()
    }

    /**
     * A grant needs an identifier to be actionable and a client to be recognisable, so a
     * row missing both is dropped rather than rendered as an empty card. Nothing else is
     * required: the server decides which of the optional fields it sends.
     */
    private fun ConnectedAppDto.toDomain(): ConnectedApp? {
        val client = clientId?.takeIf { it.isNotBlank() } ?: return null
        val grant = grantId?.takeIf { it.isNotBlank() } ?: client
        return ConnectedApp(
            grantId = grant,
            clientId = client,
            clientName = clientName?.takeIf { it.isNotBlank() } ?: client,
            clientUri = clientUri?.takeIf { it.isNotBlank() },
            scopes = scopes.toStringList(),
            expiresAt = expiresAt?.takeIf { it.isNotBlank() },
        )
    }

    private fun DeviceDto.toDomain(): AccountDevice? {
        val identifier = id ?: deviceId ?: return null
        return AccountDevice(
            id = identifier,
            name = (name ?: label)?.takeIf { it.isNotBlank() },
            platform = platform?.takeIf { it.isNotBlank() },
            lastSeenAt = lastSeenAt?.takeIf { it.isNotBlank() },
            createdAt = createdAt?.takeIf { it.isNotBlank() },
            current = current == true,
            trusted = trusted,
            revoked = revoked == true,
        )
    }

    /** `scopes` is documented as a field but not as a type: an array or a space-separated string. */
    private fun JsonElement?.toStringList(): List<String> = when {
        this == null -> emptyList()
        this is JsonArray -> mapNotNull { it.jsonPrimitive.contentOrNull }
        else -> (this as? JsonPrimitive)?.contentOrNull?.split(' ')?.filter { it.isNotBlank() }.orEmpty()
    }
}
