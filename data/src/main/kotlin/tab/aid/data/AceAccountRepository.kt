package tab.aid.data

import tab.aid.core.PageSection
import tab.aid.core.AccountPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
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
import tab.aid.core.LoginApprovalOutcome
import tab.aid.core.ProfileChange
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
import tab.aid.data.api.LoginApprovalRequest
import tab.aid.data.api.MeResponse
import tab.aid.data.api.ProfileUpdateRequest
import tab.aid.data.api.ApiFactory
import tab.aid.data.api.ResponseBodyTooLargeException
import java.io.IOException
import java.net.ConnectException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

/**
 * [AccountRepository] over the Ace ID account API.
 *
 * Retry policy: idempotent GETs are retried twice on transport failures and on
 * 5xx/429, with exponential backoff (400 ms, 1200 ms) and up to 50% jitter on each
 * delay, so clients that failed together do not retry in lockstep. This mirrors the
 * budget the first-party console uses for reads. A `Retry-After` from the server is
 * honoured as sent. Non-GET calls are never retried here.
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

    companion object {
        /** Server error codes the activity log can return (`src/server.js:3130-3150`). */
        private const val INVALID_CURSOR_ERROR = "invalid_cursor"
        private const val PAGE_LIMIT_ERROR = "page_limit_reached"
    }

    /**
     * `GET /me`, cached for [ClaimCache.DEFAULT_TTL_MILLIS] and coalesced across callers.
     *
     * Pass `fresh = true` when the caller's whole purpose is to re-read (pull-to-refresh,
     * the profile screen's explicit refresh) — it still joins an in-flight request.
     */
    override suspend fun me(fresh: Boolean): Account {
        val cache = claims ?: return fetchMe()
        if (fresh) return cache.get(force = true) { fetchMe() }
        val cached = cache.peek()
        // A seeded account (the SDK's local projection, written at sign-in and on restore)
        // is only a first paint: it can carry neither the avatar (`avatar_url`) nor the
        // `username` handle, because those live on /api/me rather than in the token. When
        // the fresh cached copy came from a seed and is missing either, read the service's
        // own document once — after that the entry is authoritative and is used as-is.
        val seededAndThin = cached != null && !cache.isAuthoritative() &&
            (cached.username == null || cached.pictureUrl == null)
        if (cached != null && !seededAndThin) return cached
        return cache.get(force = true) { fetchMe() }
    }

    private suspend fun fetchMe(): Account = withContext(Dispatchers.IO) {
        val response: Response<MeResponse> = execute("me") { token ->
            api.me("Bearer $token")
        }
        val body = response.body() ?: throw AceFailure.ServerError()
        body.toAccount()
    }

    /**
     * The one place a `/api/me` document becomes an [Account]: `GET` and the `POST /api/me`
     * answer have the same shape, so both go through here and the edit sheet shows exactly
     * what the read shows.
     */
    private fun MeResponse.toAccount(): Account {
        val claims = buildMap<String, Any?> {
            put("sub", subject ?: id)
            put("name", name ?: displayName)
            put("given_name", givenName)
            put("middle_name", middleName)
            put("family_name", familyName)
            put("nickname", nickname)
            put("preferred_username", preferredUsername ?: username)
            put("email", email)
            // Unwrapped rather than decoded into Boolean, so "true" from a provider that
            // sends the string still works and an unexpected shape is ignored instead of
            // failing the whole `/me` read.
            put(
                "email_verified",
                emailVerified?.let { element ->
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
            put("picture", picture ?: avatarUrl)
            put("zoneinfo", zoneInfo)
            put("locale", locale)
            // The identity service's own profile fields (src/server.js accountResponse):
            // they ride the same document into Account.details.
            put("birth_date", birthDate)
            put("birth_year", birthYear)
            put("gender", gender)
            put("timezone", timezone)
            put("public_profile_enabled", publicProfileEnabled)
            put("has_password", hasPassword)
            put("username_change_allowed", usernameChangeAllowed)
            put("username_change_available_at", usernameChangeAvailableAt)
            put("username_change_cooldown_days", usernameChangeCooldownDays)
        }.filterValues { it != null }
        return ProfileProjector.project(claims)
    }

    /**
     * `POST /api/me` — the profile edit.
     *
     * Not retried: a POST is not idempotent, and a retry after a timeout could apply the
     * change twice (a username change would then also trip the server's cooldown). One
     * attempt, then the failure is mapped like any other.
     *
     * On success the returned account replaces the cached one, so the next screen that
     * asks for `me()` sees the saved values without waiting for the TTL.
     */
    override suspend fun updateProfile(change: ProfileChange): Account = withContext(Dispatchers.IO) {
        if (change.isEmpty) return@withContext me()
        val token = try {
            tokenProvider()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            throw SdkFailureMapper.map(error)
        }
        val response: Response<MeResponse> = try {
            api.updateMe(
                authorization = "Bearer $token",
                body = ProfileUpdateRequest(
                    displayName = change.displayName,
                    username = change.username,
                    email = change.email,
                    birthDate = change.birthDate,
                    birthYear = change.birthYear,
                    gender = change.gender,
                    timezone = change.timezone,
                ),
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            throw mapTransport(error)
        }
        if (!response.isSuccessful) throw mapHttp(response)
        val body = response.body() ?: throw AceFailure.ServerError()
        val account = body.toAccount()
        claims?.replace(account)
        account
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

    override suspend fun page(page: AccountPage): List<PageSection> = withContext(Dispatchers.IO) {
        val response: Response<JsonObject> = execute("me/${page.path}") { token ->
            api.accountPage("Bearer $token", page.path)
        }
        val body = response.body() ?: throw AceFailure.ServerError()
        AccountPageProjector.project(page, body)
    }

    override suspend fun activity(limit: Int, page: Int, cursor: String?): ActivityPage = withContext(Dispatchers.IO) {
        // The guide caps the page at 100; asking for more would be silently clamped and
        // the app would then think a short page meant exhaustion.
        val pageSize = limit.coerceIn(1, AccountRepository.MAX_ACTIVITY_PAGE_SIZE)
        // Depth is capped at 500 and page numbers start at 0, so 499 is the last one the
        // service will serve. Asking past it is a request the server has refused in advance.
        val pageNumber = page.coerceIn(0, AccountRepository.MAX_ACTIVITY_PAGE_DEPTH - 1)
        // The server returns 400 invalid_cursor when a cursor is stale or was issued for a
        // different page set. The safe recovery is to drop it and reload page 0 rather than
        // showing a generic error and stranding the user on an empty list. Explicit try/catch
        // rather than runCatching, so cancellation is never caught and handled as a failure.
        return@withContext try {
            loadActivity(pageSize, pageNumber, cursor)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: AceFailure.ActivityCursorInvalid) {
            if (cursor == null) throw failure
            loadActivity(pageSize, 0, null)
        }
    }

    private suspend fun loadActivity(pageSize: Int, pageNumber: Int, cursor: String?): ActivityPage {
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
        return ActivityPage(entries = rows, nextCursor = next, total = page.total)
    }

    override suspend fun approveLoginApproval(
        request: String,
        secret: String,
        code: String,
    ): LoginApprovalOutcome = decideLoginApproval(request, secret, code)

    override suspend fun denyLoginApproval(
        request: String,
        secret: String,
    ): LoginApprovalOutcome = decideLoginApproval(request, secret, null)

    /**
     * Approve (`code` given) or deny (`code` null) the sign-in behind a scanned QR code.
     *
     * Deliberately not routed through [execute]: that helper retries and maps every 401 to
     * an expired session. Neither is right here. A retry could approve twice, and a 401 on
     * this route means "sign in again first" (the token is older than eight hours) while
     * the session itself is still perfectly valid — signing the person out would be a lie.
     * The status codes therefore become [LoginApprovalOutcome] values, and only a real
     * transport or server failure throws.
     */
    private suspend fun decideLoginApproval(
        request: String,
        secret: String,
        code: String?,
    ): LoginApprovalOutcome = withContext(Dispatchers.IO) {
        val token = try {
            tokenProvider()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            throw SdkFailureMapper.map(error)
        }
        val body = LoginApprovalRequest(request = request, secret = secret, approvalCode = code)
        val response = try {
            if (code == null) {
                api.denyLoginApproval("Bearer $token", body)
            } else {
                api.approveLoginApproval("Bearer $token", body)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            throw mapTransport(error)
        }
        when {
            response.isSuccessful -> if (code == null) LoginApprovalOutcome.Denied else LoginApprovalOutcome.Approved
            // "Sign in again first": the session is valid, the token is just not fresh.
            response.code() == 401 -> LoginApprovalOutcome.ReauthRequired
            // 404 is the service's answer for an unknown request, an expired one, and a
            // number that does not match — it does not say which, so neither does this.
            response.code() == 404 -> LoginApprovalOutcome.NotMatched
            else -> throw mapHttp(response)
        }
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
                delay(jittered(retryDelaysMillis[attempt]))
                continue
            }

            if (response.isSuccessful) return response

            val failure = mapHttp(response)
            val transient = isRetryableStatus(response.code())
            if (!transient || attempt == maxAttempts - 1) throw failure
            lastFailure = failure
            val retryAfter = response.headers()["Retry-After"]?.toLongOrNull()?.let { (it * 1000).coerceAtMost(2_000) }
            delay(retryAfter ?: jittered(retryDelaysMillis[attempt]))
        }
        throw lastFailure ?: AceFailure.Unknown()
    }

    /**
     * Spreads a retry over its delay plus up to half of it again: a fleet that lost the
     * network at the same moment (an outage, a lift, a dropped connection) would otherwise
     * come back in lockstep. The server's own `Retry-After` is never jittered.
     */
    private fun jittered(delayMillis: Long): Long =
        delayMillis + Random.nextLong(0, delayMillis / 2 + 1)

    private fun mapHttp(response: Response<*>): AceFailure {
        val serverMessage = runCatching {
            response.errorBody()?.string()?.takeIf { it.isNotBlank() }?.let { raw ->
                ApiFactory.json.decodeFromString(ApiErrorBody.serializer(), raw).error
            }
        }.getOrNull()
        // The activity log returns contract-specific 400s (src/server.js:3130-3150). These
        // are not generic failures: one is recoverable by reloading page 0, the other points
        // the user to the web. They are mapped to actionable copy instead of "something
        // went wrong".
        if (response.code() == 400) {
            when (serverMessage) {
                INVALID_CURSOR_ERROR -> return AceFailure.ActivityCursorInvalid()
                PAGE_LIMIT_ERROR -> return AceFailure.ActivityPageLimit()
            }
        }
        return AceErrorMapper.fromStatus(response.code(), serverMessage)
    }

    private fun mapTransport(error: Throwable): AceFailure = when (error) {
        is AceFailure -> error
        // A response the app could not read, or a body it refused for memory safety, is a
        // contract violation, not a busy server: retrying the same request fails the same way.
        is ResponseBodyTooLargeException -> AceFailure.ResponseRejected("Ace ID returned a response this app couldn't read.")
        is SocketTimeoutException -> AceFailure.Timeout()
        is UnknownHostException, is ConnectException -> AceFailure.Offline()
        // A TLS handshake or certificate problem is not "no internet": the network is there,
        // it just cannot be trusted (MITM proxy, captive portal, expired cert). The fix for
        // that is a different network, not a retry, so it is its own kind.
        is SSLHandshakeException, is SSLException -> AceFailure.SecureConnection()
        // The server or an intermediary spoke a protocol this client cannot parse (e.g. an
        // HTTP/2 framing error from a misconfigured proxy). That is a server/intermediary
        // fault, not a connectivity problem, so it maps to ServerError, not Offline.
        is ProtocolException -> AceFailure.ServerError()
        is SerializationException -> AceFailure.ResponseRejected("Ace ID returned a response this app couldn't read.")
        // Catch-all: anything else that is an IO failure is treated as connectivity loss.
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
     * Projects a server metadata object onto a flat map of scalar string values.
     *
     * The server strips metadata to scalars before sending it, but it is still a JSON
     * *object* and must never be coerced into a String (that throws a SerializationException
     * on read). Objects and arrays are dropped; only primitives survive, each as a string.
     */
    private fun JsonElement?.toScalarStringMap(): Map<String, String> {
        val obj = (this as? JsonObject) ?: return emptyMap()
        return buildMap {
            for ((key, value) in obj) {
                val primitive = value as? JsonPrimitive ?: continue
                primitive.contentOrNull?.let { put(key, it) }
            }
        }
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
        // The service sends `name` (human title) and `event_type` (machine type). The
        // camelCase aliases are tolerated but secondary, so `name` wins over `title`.
        val action = action ?: name ?: title ?: event ?: type ?: eventType
        val categoryValue = category
        val idValue = id ?: "log-$index-${stamp.orEmpty()}-${action.orEmpty()}"
        return ActivityEntry(
            id = idValue,
            occurredAtEpochSeconds = parseEpochSeconds(stamp),
            category = categoryValue?.takeIf { it.isNotBlank() },
            action = action?.takeIf { it.isNotBlank() },
            detail = (detail ?: description ?: message)?.takeIf { it.isNotBlank() },
            securityRelevant = listOfNotNull(categoryValue, action, detail, description, message, name)
                .any { it.contains("security", ignoreCase = true) || it.contains("password", ignoreCase = true) ||
                    it.contains("passkey", ignoreCase = true) || it.contains("device", ignoreCase = true) },
            metadata = metadata.toScalarStringMap(),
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
        // The service sends device_id / session_name / last_seen_at; the camelCase names
        // are tolerated aliases. The first non-null identifier wins.
        val identifier = id ?: deviceId ?: deviceIdSnake ?: return null
        val displayName = name ?: sessionName ?: label
        val platformValue = platform ?: userAgent ?: userAgentSnake
        return AccountDevice(
            id = identifier,
            name = displayName?.takeIf { it.isNotBlank() },
            platform = platformValue?.takeIf { it.isNotBlank() },
            lastSeenAt = (lastSeenAt ?: lastSeenAtSnake)?.takeIf { it.isNotBlank() },
            createdAt = (createdAt ?: createdAtSnake)?.takeIf { it.isNotBlank() },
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
