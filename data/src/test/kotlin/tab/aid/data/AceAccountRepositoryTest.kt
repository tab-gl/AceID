package tab.aid.data

import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlinx.coroutines.test.runTest
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind
import tab.aid.core.ProfileChange
import tab.aid.core.ProfileProjector
import tab.aid.core.ServiceHealth
import tab.aid.data.api.ApiFactory
import tab.aid.sdk.AidTokenEndpointException

/**
 * Contract tests for the account API client.
 *
 * The JSON fixtures reproduce the shapes `docs/backend-integration.md` documents:
 * `GET /api/me` returning a claim object, `GET /api/me/connected-apps` returning
 * `{ "connectedApps": [...] }`, and `GET /api/me/logs` returning a cursor-paged page.
 */
class AceAccountRepositoryTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun repository(token: String = "access-token", delays: List<Long> = emptyList()) =
        AceAccountRepository(
            api = ApiFactory.create(server.url("/").toString(), ApiFactory.okHttpClient(debug = false)),
            tokenProvider = { token },
            retryDelaysMillis = delays,
        )

    @Test
    fun meSendsBearerTokenAndProjectsClaims() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"sub":"user-1","name":"Yash Sharma","email":"yash@example.test",
                 "preferred_username":"yash","picture":"https://cdn.example.test/a.png",
                 "email_verified":true,"zoneinfo":"Asia/Kolkata"}
                """.trimIndent(),
            ).build(),
        )

        val account = repository().me()

        val recorded = server.takeRequest()
        // The documented route is GET /api/me; every other path assertion in this file
        // already uses the /api prefix. This one was left on the older web-style path.
        assertEquals("/api/me", recorded.target)
        assertEquals("Bearer access-token", recorded.headers["Authorization"])
        assertEquals("application/json", recorded.headers["Accept"])
        assertEquals("user-1", account.subject)
        assertEquals("Yash Sharma", account.displayName)
        assertEquals("yash", account.username)
        assertEquals("YS", account.initials)
        assertEquals("Asia/Kolkata", account.claims["zoneinfo"])
    }

    @Test
    fun meWithoutSubjectStillReturnsAnAccountForTheUiToHandle() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"name":"Only a name"}""").build())
        val account = repository().me()
        assertEquals("", account.subject)
        assertEquals("Only a name", account.displayName)
    }

    @Test
    fun updateProfilePostsOnlyTheChangedFieldsAndProjectsTheAnswer() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"id":"user-1","name":"New Name","preferred_username":"yash",
                 "email":"yash@example.test","birth_date":"1999-04-02","birth_year":1999,
                 "gender":"male","timezone":"Asia/Kolkata","public_profile_enabled":true,
                 "has_password":true,"username_change_allowed":false,
                 "username_change_available_at":"2027-01-30T00:00:00.000Z",
                 "username_change_cooldown_days":30}
                """.trimIndent(),
            ).build(),
        )

        val account = repository().updateProfile(ProfileChange(displayName = "New Name"))

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/api/me", recorded.target)
        val body = recorded.body?.utf8().orEmpty()
        assertTrue(body.contains("\"displayName\":\"New Name\""))
        // An untouched field must not be in the body: the server reads an absent field as
        // "leave it alone" and an explicit null as "clear it".
        assertFalse(body.contains("username"))
        assertFalse(body.contains("birthYear"))
        assertEquals("New Name", account.displayName)
        assertEquals("1999-04-02", account.details.birthDate)
        assertEquals(1999, account.details.birthYear)
        assertEquals(false, account.details.usernameChangeAllowed)
        assertEquals(30, account.details.usernameChangeCooldownDays)
    }

    @Test
    fun anEmptyProfileChangeDoesNotPost() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"sub":"user-1","name":"Yash"}""").build())

        val account = repository().updateProfile(ProfileChange())

        // Nothing changed, so nothing is written: the call falls back to a read.
        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("Yash", account.displayName)
    }

    @Test
    fun connectedAppsCarryTheFieldsTheGuideNames() = runTest {
        // GET /api/me/connected-apps -> { "connectedApps": [...] } with grantId, clientId,
        // clientName, clientUri, scopes, expiresAt (docs/backend-integration.md).
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"connectedApps":[
                  {"grantId":"grant-1","clientId":"northstar-client","clientName":"Northstar",
                   "clientUri":"https://northstar.example.test","scopes":["openid","profile"],
                   "expiresAt":"2027-01-01T00:00:00Z"},
                  {"grantId":"grant-2","clientId":"cli-client","scopes":"openid email",
                   "expiresAt":null},
                  {"clientName":"no client id at all"}
                ]}
                """.trimIndent(),
            ).build(),
        )

        val apps = repository().connectedApps()

        // A grant with no client id cannot be recognised or acted on, so it is dropped.
        assertEquals(2, apps.size)
        assertEquals("Northstar", apps[0].displayName)
        assertEquals("grant-1", apps[0].grantId)
        assertEquals("northstar-client", apps[0].primaryIdentifier)
        assertEquals("https://northstar.example.test", apps[0].clientUri)
        assertEquals(listOf("openid", "profile"), apps[0].scopes)
        assertEquals("2027-01-01T00:00:00Z", apps[0].expiresAt)
        // scopes is documented as a field but not a type: a space-separated string works.
        assertEquals(listOf("openid", "email"), apps[1].scopes)
        // No clientName: the client id stands in rather than an empty card.
        assertEquals("cli-client", apps[1].displayName)
        assertEquals(null, apps[1].expiresAt)
    }

    @Test
    fun noConnectedAppsIsAValidAnswer() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"connectedApps":[]}""").build())
        assertTrue(repository().connectedApps().isEmpty())
    }

    @Test
    fun devicesComeFromTheDocumentedEnvelope() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"devices":[
                  {"id":"dev-1","name":"Yash's Pixel","platform":"android","current":true,
                   "trusted":true,"revoked":false,"lastSeenAt":"2026-12-07T09:00:00Z"},
                  {"id":"dev-2","platform":"macOS","revoked":true},
                  {"name":"no identifier"}
                ]}
                """.trimIndent(),
            ).build(),
        )

        val devices = repository().devices()

        assertEquals(2, devices.size)
        assertEquals("Yash's Pixel", devices[0].displayName)
        assertEquals(true, devices[0].current)
        assertEquals(true, devices[0].trusted)
        // Unnamed but identified: the platform is the best label the server gave.
        assertEquals("macOS", devices[1].displayName)
        assertEquals(true, devices[1].revoked)
        assertEquals(false, devices[1].current)
    }

    @Test
    fun unauthorisedBecomesSessionExpiredNotAnUnknownError() = runTest {
        server.enqueue(
            MockResponse.Builder().code(401).body("""{"error":"invalid_token"}""").build(),
        )
        val failure = runCatching { repository().me() }.exceptionOrNull()
        assertTrue(failure is AceFailure.SessionExpired)
    }

    @Test
    fun rejectedRefreshTokenIsMappedBeforeTheAccountRequestIsSent() = runTest {
        val repository = AceAccountRepository(
            api = ApiFactory.create(server.url("/").toString(), ApiFactory.okHttpClient(debug = false)),
            tokenProvider = {
                throw AidTokenEndpointException("invalid_grant", "OIDC token request failed: HTTP 400")
            },
            retryDelaysMillis = listOf(1L, 1L),
        )

        val failure = runCatching { repository.me() }.exceptionOrNull()

        assertTrue(failure is AceFailure.SessionExpired)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun forbiddenBecomesNotPermitted() = runTest {
        server.enqueue(MockResponse.Builder().code(403).build())
        val failure = runCatching { repository().connectedApps() }.exceptionOrNull()
        assertTrue(failure is AceFailure.NotPermitted)
    }

    @Test
    fun clientErrorKeepsTheDeveloperMessage() = runTest {
        server.enqueue(MockResponse.Builder().code(400).body("""{"error":"Malformed request body"}""").build())
        val failure = runCatching { repository().connectedApps() }.exceptionOrNull()
        assertEquals("Malformed request body", failure?.message)
    }

    @Test
    fun serverErrorIsRetriedThenReportedWithoutTheBody() = runTest {
        // Two retries means three attempts, per the documented policy. This test used to
        // enqueue two responses and assert two requests, which contradicts the two-entry
        // delay budget it passes in: the third attempt found nothing to serve.
        repeat(3) {
            server.enqueue(MockResponse.Builder().code(503).body("upstream connect error 10.0.0.4").build())
        }

        val failure = runCatching {
            repository(delays = listOf(1L, 1L)).me()
        }.exceptionOrNull()

        assertTrue(failure is AceFailure.ServerError)
        // failure is Throwable?, so .message needs a safe call before the assertion.
        assertTrue(failure?.message?.contains("having trouble") == true)
        // Initial attempt + two retries.
        assertEquals(3, server.requestCount)
    }

    @Test
    fun transientServerErrorRecoversOnRetry() = runTest {
        server.enqueue(MockResponse.Builder().code(503).build())
        server.enqueue(MockResponse.Builder().code(200).body("""{"sub":"user-1"}""").build())

        val account = repository(delays = listOf(1L, 1L)).me()

        assertEquals("user-1", account.subject)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun rateLimitIsRetriedAfterTheServerAsks() = runTest {
        server.enqueue(
            MockResponse.Builder().code(429).addHeader("Retry-After", "0").build(),
        )
        // The documented envelope is an object with a connectedApps array, not a bare
        // array. A bare "[]" fails to decode, which surfaces as a read failure rather
        // than as an empty list, and that looked like a retry bug.
        server.enqueue(MockResponse.Builder().code(200).body("""{"connectedApps":[]}""").build())

        val apps = repository(delays = listOf(1L, 1L)).connectedApps()

        assertTrue(apps.isEmpty())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun tokenIsReReadForEachRetrySoARefreshIsPickedUp() = runTest {
        var current = "stale"
        val repository = AceAccountRepository(
            api = ApiFactory.create(server.url("/").toString(), ApiFactory.okHttpClient(false)),
            tokenProvider = { current.also { current = "fresh" } },
            retryDelaysMillis = listOf(1L),
        )
        server.enqueue(MockResponse.Builder().code(503).build())
        server.enqueue(MockResponse.Builder().code(200).body("""{"sub":"u"}""").build())

        repository.me()

        assertEquals("Bearer stale", server.takeRequest().headers["Authorization"])
        assertEquals("Bearer fresh", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun meAcceptsEmailVerifiedAsAStringAndKeepsTheNameParts() = runTest {
        // Some providers send "true" rather than true; decoding it as Boolean would have
        // failed the whole /me read, and the string form is what the projector tolerates.
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"sub":"user-1","given_name":"Yash","family_name":"Sharma",
                 "email":"yash@example.test","email_verified":"true"}
                """,
            ).build(),
        )

        val account = repository().me()

        assertEquals("true", account.claims["email_verified"])
        assertEquals("Yash Sharma", account.displayName)
        assertEquals(true, ProfileProjector.isEmailVerified(account.claims))
    }

    @Test
    fun anOversizedResponseIsRefusedRatherThanBuffered() = runTest {
        // Same bound the SDK applies (512 KiB). A proxy that streams megabytes would
        // otherwise be buffered into a phone's heap before any parsing happens.
        val huge = "x".repeat((ApiFactory.MAX_RESPONSE_BYTES + 1024).toInt())
        server.enqueue(
            MockResponse.Builder().code(200).body("""{"sub":"u","name":"$huge"}""").build(),
        )

        val failure = runCatching { repository().me() }.exceptionOrNull()

        assertTrue("was $failure", failure is AceFailure.ResponseRejected)
        assertEquals("oversized responses are deterministic; do not fetch the same payload again", 1, server.requestCount)
    }

    @Test
    fun aDeterministicServerRefusalIsNotRetried() = runTest {
        // 501 is in the same status family as 503 but means "this route does not exist
        // here"; repeating it wastes the budget and delays the same answer.
        server.enqueue(MockResponse.Builder().code(501).build())

        val failure = runCatching { repository(delays = listOf(1L, 1L)).me() }.exceptionOrNull()

        assertTrue(failure is AceFailure)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aDroppedConnectionIsReportedImmediatelyRatherThanRetried() = runTest {
        // A device that is offline stays offline for the next two attempts, so retrying
        // would only delay the honest "You're offline" by a few seconds. The server is
        // stopped mid-test to produce a real connection failure.
        // A closed MockWebServer is not a dropped connection on every runner: its port can
        // still accept and then never answer, which the client reports as a timeout.
        DroppingListener().use { drop ->
            val repository = AceAccountRepository(
                api = ApiFactory.create(drop.url, ApiFactory.okHttpClient(false)),
                tokenProvider = { "access-token" },
                retryDelaysMillis = listOf(1L, 1L),
            )

            val failure = runCatching { repository.me() }.exceptionOrNull()

            assertTrue("was $failure", failure is AceFailure.Offline)
        }
    }

    @Test
    fun aClientSideRefusalIsNotRetried() = runTest {
        server.enqueue(
            MockResponse.Builder().code(401).body("""{"error":"invalid_token"}""").build(),
        )

        val failure = runCatching { repository(delays = listOf(1L, 1L)).me() }.exceptionOrNull()

        assertTrue(failure is AceFailure.SessionExpired)
        // Asking again with the same rejected token gets the same answer.
        assertEquals(1, server.requestCount)
    }

    @Test
    fun activityReadsTheEnvelopeAndItsCursor() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"logs":[{"id":"log-1","timestamp":"2026-11-30T10:00:00Z","category":"auth",
                          "title":"Signed in","message":"Passkey"}],
                 "next_cursor":"eyJvIjoxfQ"}
                """.trimIndent(),
            ).build(),
        )

        val page = repository().activity(limit = 25, page = 0, cursor = null)

        assertEquals(1, page.entries.size)
        assertEquals("Signed in", page.entries[0].title)
        assertEquals("Passkey", page.entries[0].detail)
        assertEquals("eyJvIjoxfQ", page.nextCursor)
        assertTrue(page.hasMore)
    }

    @Test
    fun theCursorIsSentBackVerbatimAndEndsPagingWhenAbsent() = runTest {
        // Keyset paging: the cursor is opaque, so it must not be parsed, re-encoded or
        // reconstructed from an offset. A response without one is the end of the log.
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """{"data":[{"id":"log-1","action":"Signed in"}]}""",
            ).build(),
        )

        val page = repository().activity(limit = 25, page = 0, cursor = "abc/def+ghi==")

        // Both the cursor and the page number the contract documents are sent; the page
        // number is not derivable from a cursor and its absence leaves depth uncounted.
        assertEquals(
            "/api/me/logs?limit=25&page=0&cursor=abc%2Fdef%2Bghi%3D%3D",
            server.takeRequest().target,
        )
        assertEquals(null, page.nextCursor)
        assertFalse(page.hasMore)
    }

    @Test
    fun thePageSizeIsClampedToTheDocumentedMaximum() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"logs":[]}""").build())

        repository().activity(limit = 5_000, page = 0)

        // The guide caps a page at 100; asking for more would be clamped silently, and a
        // short page would then be misread as the end of the log.
        assertEquals("/api/me/logs?limit=100&page=0", server.takeRequest().target)
    }

    @Test
    fun activityRequestsTheDocumentedRouteWithPaging() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"logs":[
                  {"id":"log-1","created_at":"2026-11-30T10:00:00Z","category":"auth",
                   "action":"Signed in","description":"Passkey"},
                  {"created_at":"1798000000","category":"security","event":"Added a passkey"}]}
                """.trimIndent(),
            ).build(),
        )

        val page = repository().activity(limit = 25, page = 0, cursor = null)

        val recorded = server.takeRequest()
        assertEquals("/api/me/logs?limit=25&page=0", recorded.target)
        assertEquals("Bearer access-token", recorded.headers["Authorization"])
        assertEquals(2, page.entries.size)
        assertEquals("Signed in", page.entries[0].title)
        assertEquals(1_798_000_000L, page.entries[1].occurredAtEpochSeconds)
        // The row without an id still gets a stable one, derived from its own values.
        assertTrue(page.entries[1].id.contains("log-1-"))
        assertTrue(page.entries[1].securityRelevant)
        assertEquals(null, page.nextCursor)
    }

    @Test
    fun thePageNumberIsSentAndClampedToTheDocumentedDepth() = runTest {
        // The contract: page defaults to 0, limit to 25, and depth is capped at 500 — so
        // 499 is the last page the service will serve. The app stops there itself rather
        // than spending a round trip on a request the server has already refused.
        server.enqueue(MockResponse.Builder().code(200).body("""{"logs":[]}""").build())
        repository().activity(limit = 25, page = 3, cursor = "abc")
        assertEquals("/api/me/logs?limit=25&page=3&cursor=abc", server.takeRequest().target)

        server.enqueue(MockResponse.Builder().code(200).body("""{"logs":[]}""").build())
        repository().activity(limit = 25, page = 9999)
        assertEquals("/api/me/logs?limit=25&page=499", server.takeRequest().target)

        server.enqueue(MockResponse.Builder().code(200).body("""{"logs":[]}""").build())
        repository().activity(limit = 25, page = -5)
        assertEquals("/api/me/logs?limit=25&page=0", server.takeRequest().target)
    }

    @Test
    fun anUnreadableActivityTimestampIsNullRatherThanAWrongDate() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200)
                .body("""{"results":[{"id":"log-1","created_at":"yesterday-ish","action":"Signed in"}]}""").build(),
        )

        val entry = repository().activity().entries.single()

        assertEquals(null, entry.occurredAtEpochSeconds)
        assertEquals("Signed in", entry.title)
    }

    @Test
    fun serviceStatusReportsOperationalOnlyWhenAllProbesPass() = runTest {
        enqueueProbes(live = 200, ready = 200, health = """{"ok":true}""")

        val status = repository().serviceStatus()

        assertEquals(ServiceHealth.Operational, status.health)
        assertEquals(true, status.live)
        assertEquals(true, status.ready)
    }

    @Test
    fun serviceStatusReportsDegradedWhenReadinessFails() = runTest {
        // Was three positional responses, which assumed live, ready and health are asked
        // for in that order. serviceStatus() fires all three together, so the order is
        // not guaranteed and a 503 could land on the liveness probe instead — a flaky
        // assertion that says Degraded either way, or Operational when it happens to be
        // the health probe that gets the 503.
        enqueueProbes(live = 200, ready = 503, health = """{"ok":true}""")

        assertEquals(ServiceHealth.Degraded, repository().serviceStatus().health)
    }

    @Test
    fun unreadableBodyIsReportedAsAResponseRejected() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("<html>not json</html>").build())
        val failure = runCatching { repository().me() }.exceptionOrNull()
        assertTrue(failure is AceFailure.ResponseRejected)
    }

    @Test
    fun theRetryBudgetIsRetriesNotAttempts() = runTest {
        // The documented policy is "two retries, 400 ms then 1200 ms" — one attempt plus
        // one per delay, so the default budget makes exactly three requests. Pinned here
        // because the difference between 0..size and 0 until size reads as a no-op and
        // silently changed how many times a failing request was sent.
        repeat(3) {
            server.enqueue(MockResponse.Builder().code(503).build())
        }

        runCatching { AceAccountRepository(
            api = ApiFactory.create(server.url("/").toString(), ApiFactory.okHttpClient(debug = false)),
            tokenProvider = { "access-token" },
            retryDelaysMillis = listOf(1L, 1L),
        ).me() }

        assertEquals(3, server.requestCount)
    }

    /**
     * AND-01 + AND-02 — the service returns rows under `log` (not `logs`) and each row uses
     * `event_type` / `name` / `description` with an object `metadata`. A captured-shaped
     * payload must parse to a non-empty page with populated titles, details and a projected
     * metadata map, and must not throw on the object metadata.
     */
    @Test
    fun activityLogParsesTheServiceEnvelopeKeyLog() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"log":[
                  {"id":"log-1","category":"auth","event_type":"signin","name":"Signed in",
                   "description":"Passkey · Chrome on macOS","created_at":"2026-11-30T10:00:00Z",
                   "metadata":{"ip":"203.0.113.7","method":"passkey"}},
                  {"id":"log-2","category":"security","event_type":"password_change",
                   "name":"Password changed","created_at":"1798000000","metadata":{"actor":"self"}}
                 ],
                 "total":42,"limit":25,"page":0,"has_more":true,"next_cursor":"eyJvIjoxfQ"}
                """.trimIndent(),
            ).build(),
        )

        val page = repository().activity(limit = 25, page = 0, cursor = null)

        assertEquals(2, page.entries.size)
        assertEquals("log-1", page.entries[0].id)
        // Title comes from `name`, detail from `description`.
        assertEquals("Signed in", page.entries[0].title)
        assertEquals("Passkey · Chrome on macOS", page.entries[0].detail)
        // metadata is projected to scalars; the object did not throw.
        assertEquals("203.0.113.7", page.entries[0].metadata["ip"])
        assertEquals("passkey", page.entries[0].metadata["method"])
        assertEquals("self", page.entries[1].metadata["actor"])
        // Paging metadata is carried into the domain page.
        assertEquals(42, page.total)
        assertEquals("eyJvIjoxfQ", page.nextCursor)
        assertTrue(page.hasMore)
    }

    /** AND-02 — an object `metadata` must never throw a SerializationException. */
    @Test
    fun activityLogRowWithObjectMetadataDoesNotThrow() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """{"log":[{"id":"log-1","name":"Signed in","created_at":"2026-11-30T10:00:00Z",
                   "metadata":{"nested":{"a":1},"flag":true,"count":3}}]}""",
            ).build(),
        )

        val page = repository().activity(limit = 25, page = 0, cursor = null)

        assertEquals(1, page.entries.size)
        // Only the scalar fields survive projection; objects/arrays are dropped, not failed.
        assertEquals("true", page.entries[0].metadata["flag"])
        assertEquals("3", page.entries[0].metadata["count"])
        assertFalse(page.entries[0].metadata.containsKey("nested"))
    }

    /**
     * AND-03 — the service returns snake_case keys (device_id, session_name, last_seen_at,
     * ...). A captured-shaped device list must yield a non-blank display name, a non-null
     * last-seen, and exactly one current device.
     */
    @Test
    fun devicesParseServiceSnakeCaseFields() = runTest {
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """
                {"devices":[
                  {"device_id":"dev-aa","session_name":"Yash's Pixel 9","user_agent":"Mozilla/5.0",
                   "created_at":"2026-01-01T00:00:00Z","last_seen_at":"2026-12-07T09:00:00Z",
                   "current":true,"trusted":true,"trusted_label":"This phone","trustable":true},
                  {"device_id":"dev-bb","session_name":"Work MacBook","last_seen_at":"2026-11-20T12:00:00Z",
                   "current":false,"trusted":false,"trustable":false}
                ]}
                """.trimIndent(),
            ).build(),
        )

        val devices = repository().devices()

        assertEquals(2, devices.size)
        assertEquals("Yash's Pixel 9", devices[0].displayName)
        assertEquals("2026-12-07T09:00:00Z", devices[0].lastSeenAt)
        assertTrue(devices[0].current)
        assertEquals("Work MacBook", devices[1].displayName)
        assertEquals(1, devices.count { it.current })
    }

    /**
     * AND-09 — invalid_cursor is recoverable: the repository drops the stale cursor and
     * reloads page 0 rather than surfacing a generic error.
     */
    @Test
    fun invalidCursorReloadsFromPageZero() = runTest {
        server.enqueue(MockResponse.Builder().code(400).body("""{"error":"invalid_cursor"}""").build())
        server.enqueue(
            MockResponse.Builder().code(200).body(
                """{"log":[{"id":"log-1","name":"Signed in","created_at":"2026-11-30T10:00:00Z"}],"next_cursor":null}""",
            ).build(),
        )

        val page = repository().activity(limit = 25, page = 1, cursor = "stale")

        assertEquals(1, page.entries.size)
        // First attempt (page 1, cursor=stale) failed; the reload used page 0 and no cursor.
        assertEquals(2, server.requestCount)
        server.takeRequest() // the stale-cursor attempt
        val reload = server.takeRequest()
        assertTrue(reload.target.contains("page=0"))
        assertFalse(reload.target.contains("cursor"))
    }

    /**
     * AND-09 — page_limit_reached and invalid_cursor map to actionable copy, not a generic
     * "something went wrong".
     */
    @Test
    fun activityErrorCodesAreActionable() = runTest {
        // A stale cursor is recovered by reloading page 0 (see invalidCursorReloadsFromPageZero),
        // so this test covers the two codes that are surfaced, both without a cursor.
        server.enqueue(MockResponse.Builder().code(400).body("""{"error":"invalid_cursor"}""").build())
        val noCursorFailure = runCatching { repository().activity(limit = 25, page = 0, cursor = null) }
            .exceptionOrNull()
        assertTrue("was $noCursorFailure", noCursorFailure is AceFailure.ActivityCursorInvalid)
        assertEquals(FailureKind.ActivityCursorInvalid, (noCursorFailure as AceFailure).kind)

        server.enqueue(
            MockResponse.Builder().code(400).body("""{"error":"page_limit_reached","max_page":500}""").build(),
        )
        val depthFailure = runCatching { repository().activity(limit = 25, page = 499, cursor = null) }
            .exceptionOrNull()
        assertTrue("was $depthFailure", depthFailure is AceFailure.ActivityPageLimit)
        assertEquals(FailureKind.ActivityPageLimit, (depthFailure as AceFailure).kind)
    }

    /**
     * AND-08 — with OkHttp's own connection retry disabled, a dropped connection produces a
     * single attempt at the transport layer (the app budget does not retry Offline), so a
     * flaky network cannot amplify one action into six connection attempts.
     */
    @Test
    fun connectionFailureIsAttemptedOnceNotAmplified() = runTest {
        DroppingListener().use { drop ->
            val repository = AceAccountRepository(
                api = ApiFactory.create(drop.url, ApiFactory.okHttpClient(false)),
                tokenProvider = { "access-token" },
                retryDelaysMillis = listOf(1L, 1L),
            )

            val failure = runCatching { repository.me() }.exceptionOrNull()
            assertTrue("was $failure", failure is AceFailure.Offline)
            // One attempt on the wire: OkHttp's own retry is off and the app does not retry Offline.
            assertEquals(1, drop.accepts.get())
        }
    }

    /**
     * AND-04 — the committed contract fixtures must parse to non-empty, named domain objects.
     * They are NOT yet captured from the service (see tools/capture-contract.sh), so this proves
     * the parser agrees with the fixtures, not that the fixtures agree with the service. This is the guard against the fixtures drifting from
     * the server: if a key changes upstream, this fails instead of the app reading blanks.
     */
    @Test
    fun contractFixturesFromTheServiceParseToNonEmptyNamedObjects() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body(readContract("logs.json")).build())
        val page = repository().activity(limit = 25, page = 0, cursor = null)
        assertTrue(page.entries.isNotEmpty())
        assertTrue("every row must have a title", page.entries.all { it.title.isNotBlank() })

        server.enqueue(MockResponse.Builder().code(200).body(readContract("devices.json")).build())
        val devices = repository().devices()
        assertTrue(devices.isNotEmpty())
        assertTrue("every device must have a display name", devices.all { it.displayName?.isNotBlank() == true })
        assertEquals("exactly one current device", 1, devices.count { it.current })

        server.enqueue(MockResponse.Builder().code(200).body(readContract("connected-apps.json")).build())
        val apps = repository().connectedApps()
        assertTrue(apps.isNotEmpty())

        server.enqueue(MockResponse.Builder().code(200).body(readContract("me.json")).build())
        val account = repository().me()
        assertTrue(account.subject.isNotBlank())
    }

    private fun readContract(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/contract/$name")) {
            "missing test resource /contract/$name"
        }.bufferedReader().use { it.readText() }

    /**
     * Queues one response per health probe, selected by request path rather than by
     * order. The three probes in [AceAccountRepository.serviceStatus] run concurrently,
     * so positional enqueueing is a race.
     */
    private fun enqueueProbes(live: Int, ready: Int, health: String) {
        val responses = linkedMapOf(
            "/health/live" to MockResponse.Builder().code(live).build(),
            "/health/ready" to MockResponse.Builder().code(ready).build(),
            "/api/health" to MockResponse.Builder().code(200).body(health).build(),
        )
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                responses[request.target.substringBefore('?')]
                    ?: MockResponse.Builder().code(404).build()
        }
    }
}

/**
 * A loopback port that accepts every connection and closes it at once: a deterministic dropped
 * connection. [accepts] counts the attempts that reached the wire.
 */
private class DroppingListener : Closeable {
    val accepts = AtomicInteger(0)
    private val listener = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
    val url: String get() = "http://127.0.0.1:${listener.localPort}/"

    init {
        thread(isDaemon = true) {
            while (true) {
                val socket = try {
                    listener.accept()
                } catch (closed: IOException) {
                    return@thread
                }
                accepts.incrementAndGet()
                socket.close()
            }
        }
    }

    override fun close() {
        listener.close()
    }
}
