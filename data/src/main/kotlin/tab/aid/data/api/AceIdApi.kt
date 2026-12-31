package tab.aid.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Header
import retrofit2.http.Url

/**
 * The native account API of the Ace ID backend.
 *
 * Paths and shapes come from `docs/backend-integration.md` (the `main` branch of this
 * repository), which is the guide written against the backend for native clients:
 *
 * - `GET /api/me` — the authenticated account.
 * - `GET /api/me/logs` — the activity log: keyset cursor plus a page counter.
 * - `GET /api/me/connected-apps` — `{ "connectedApps": [...] }`.
 * - `GET /api/me/devices` — `{ "devices": [...] }`.
 *
 * The legacy `/api/account` namespace is rewritten server-side to `/api/me`; the guide
 * says new Android code must not depend on it, so none of it appears here. The browser
 * application list (`/apps`) is deliberately absent for the same reason: browser UI
 * availability is not proof of native Bearer support.
 *
 * Health probes are public and unauthenticated; they are the only calls here that do not
 * carry a token.
 */
interface AceIdApi {

    /** The authenticated account. `GET <issuer>/api/me`. */
    @GET("api/me")
    suspend fun me(@Header("Authorization") authorization: String): Response<MeResponse>

    /**
     * Update the account's profile. `POST <issuer>/api/me`.
     *
     * The response is the same account document `GET /api/me` returns, so the caller has
     * the saved values without a second read. Absent fields in the body are left alone.
     */
    @POST("api/me")
    suspend fun updateMe(
        @Header("Authorization") authorization: String,
        @Body body: ProfileUpdateRequest,
    ): Response<MeResponse>

    /**
     * The account's activity log. `GET <issuer>/api/me/logs`.
     *
     * Keyset cursor pagination, in the shape the guide documents: defaults of page `0` and
     * limit `25`, a maximum limit of `100`, and a page depth capped at `500`. Both the
     * cursor and the page number are sent — the cursor identifies where to resume, and the
     * page number is the position in that sequence, which is what the depth cap counts.
     * The cursor is opaque and goes back exactly as the server returned it.
     */
    @GET("api/me/logs")
    suspend fun activity(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int,
        @Query("page") page: Int,
        @Query("cursor") cursor: String?,
    ): Response<ActivityLogPageDto>

    /** The account's connected OIDC applications. `GET <issuer>/api/me/connected-apps`. */
    @GET("api/me/connected-apps")
    suspend fun connectedApps(
        @Header("Authorization") authorization: String,
    ): Response<ConnectedAppsResponse>

    /** The account's registered devices. `GET <issuer>/api/me/devices`. */
    @GET("api/me/devices")
    suspend fun devices(
        @Header("Authorization") authorization: String,
    ): Response<DevicesResponse>

    /** The documents behind the native account pages (`AccountPage.path`). */
    @GET("api/me/{page}")
    suspend fun accountPage(
        @Header("Authorization") authorization: String,
        @retrofit2.http.Path("page") page: String,
    ): Response<kotlinx.serialization.json.JsonObject>

    /**
     * Approve a QR sign-in. `POST <issuer>/api/login/qr/approve`.
     *
     * The route is the browser's own, and it accepts the mobile app's bearer token
     * (src/routes/login-approval.js: `recentlyAuthenticatedUser` resolves a bearer token
     * as well as a cookie). A token issued more than eight hours ago answers 401.
     */
    @POST("api/login/qr/approve")
    suspend fun approveLoginApproval(
        @Header("Authorization") authorization: String,
        @Body body: LoginApprovalRequest,
    ): Response<LoginApprovalResponse>

    /** Deny a QR sign-in. `POST <issuer>/api/login/qr/reject`. */
    @POST("api/login/qr/reject")
    suspend fun denyLoginApproval(
        @Header("Authorization") authorization: String,
        @Body body: LoginApprovalRequest,
    ): Response<LoginApprovalResponse>

    /** Public liveness probe. */
    @GET("health/live")
    suspend fun live(): Response<Unit>

    /** Public readiness probe. */
    @GET("health/ready")
    suspend fun ready(): Response<Unit>

    /** Application health response. */
    @GET("api/health")
    suspend fun health(): Response<HealthResponse>

    /** RFC 7009 revocation endpoint, URL supplied by OIDC discovery. */
    @retrofit2.http.FormUrlEncoded
    @retrofit2.http.POST
    suspend fun revoke(
        @Url endpoint: String,
        @retrofit2.http.Field("token") token: String,
        @retrofit2.http.Field("token_type_hint") hint: String,
        @retrofit2.http.Field("client_id") clientId: String,
    ): Response<Unit>
}

/** `GET /api/health`. Only the boolean is acted on; the rest is carried for diagnostics. */
@kotlinx.serialization.Serializable
data class HealthResponse(
    val ok: Boolean? = null,
    val status: String? = null,
)
