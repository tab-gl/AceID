package tab.aid.data

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import tab.aid.core.AceFailure
import tab.aid.core.LoginApprovalOutcome
import tab.aid.data.api.ApiFactory

/**
 * The QR sign-in approval routes.
 *
 * The status codes are the contract: 200 is the decision, 404 means the number did not
 * match (or the request expired — the service does not say which), and 401 on this route
 * means "sign in again first" rather than an expired session. That last one is the reason
 * the repository does not run these calls through the shared `execute` helper, and it is
 * pinned here so a later refactor cannot quietly turn it into a sign-out.
 */
class LoginApprovalRepositoryTest {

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

    private fun repository() = AceAccountRepository(
        api = ApiFactory.create(server.url("/").toString(), ApiFactory.okHttpClient(debug = false)),
        tokenProvider = { "access-token" },
        retryDelaysMillis = emptyList(),
    )

    @Test
    fun approvingPostsTheCodeAndTheRequestToTheQrApproveRoute() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"success":true}""").build())

        val outcome = repository().approveLoginApproval("request-1", "s".repeat(43), "123456")

        assertEquals(LoginApprovalOutcome.Approved, outcome)
        val recorded = server.takeRequest()
        assertEquals("/api/login/qr/approve", recorded.target)
        assertEquals("Bearer access-token", recorded.headers["Authorization"])
        val body = recorded.body?.utf8().orEmpty()
        assertTrue(body.contains("\"request\":\"request-1\""))
        assertTrue(body.contains("\"approval_code\":\"123456\""))
        // The secret travels in the body, never in the URL: a query string ends up in
        // proxy logs and crash reports.
        assertTrue(body.contains("\"secret\""))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun aWrongNumberIsNotMatchedRatherThanAnError() = runTest {
        server.enqueue(
            MockResponse.Builder().code(404)
                .body("""{"error":"request_not_found_or_number_mismatch"}""").build(),
        )

        assertEquals(
            LoginApprovalOutcome.NotMatched,
            repository().approveLoginApproval("request-1", "s".repeat(43), "000000"),
        )
    }

    @Test
    fun anOldTokenAsksForASignInRatherThanEndingTheSession() = runTest {
        server.enqueue(
            MockResponse.Builder().code(401).body("""{"error":"reauthentication_required"}""").build(),
        )

        assertEquals(
            LoginApprovalOutcome.ReauthRequired,
            repository().approveLoginApproval("request-1", "s".repeat(43), "123456"),
        )
    }

    @Test
    fun aFailedApproveIsNotRetried() = runTest {
        // Approving twice is not a harmless retry: the second request would decide a
        // request the first one may already have decided.
        server.enqueue(MockResponse.Builder().code(503).build())

        val failure = runCatching {
            repository().approveLoginApproval("request-1", "s".repeat(43), "123456")
        }.exceptionOrNull()

        assertTrue(failure is AceFailure.ServerError)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun denyingPostsToTheRejectRouteAndReportsDenied() = runTest {
        server.enqueue(MockResponse.Builder().code(200).body("""{"success":true}""").build())

        val outcome = repository().denyLoginApproval("request-1", "s".repeat(43))

        assertEquals(LoginApprovalOutcome.Denied, outcome)
        val recorded = server.takeRequest()
        assertEquals("/api/login/qr/reject", recorded.target)
        // No number on a denial: the person is refusing the request, not matching it.
        assertTrue(!recorded.body?.utf8().orEmpty().contains("approval_code"))
    }
}
