package tab.aid.core

/**
 * Read access to the native account surfaces of the Ace ID backend.
 *
 * Endpoints and shapes come from `docs/backend-integration.md`, which is the guide
 * written against the backend for native clients. Every method documents the route it
 * calls. The backend remains authoritative for authorisation: this repository never
 * caches a decision, it only reports what the service returned for the current token.
 */
interface AccountRepository {

    /**
     * `GET /api/me` — the account behind the current access token.
     *
     * Implementations may serve this from a short-lived shared cache; [fresh] asks them
     * to re-read when the caller's purpose is explicitly to refresh. This is the identity
     * service's own account response and is distinct from OIDC UserInfo.
     */
    suspend fun me(fresh: Boolean = false): Account

    /**
     * `POST /api/me` — change the profile fields in [change] and return the account the
     * service answers with (the same document `GET /api/me` returns, so the caller can
     * show the saved values without a second read).
     *
     * Only the fields in [change] are sent; an empty change is not a request. The service
     * enforces its own rules — a username change cooldown answers 429 `username_cooldown`,
     * which surfaces as [AceFailure.NotPermitted] carrying the server's message.
     */
    suspend fun updateProfile(change: ProfileChange): Account

    /**
     * `GET /api/me/connected-apps` — the OIDC applications this account has granted
     * access to. Returns grants, whose ids are per-grant rather than per-application.
     */
    suspend fun connectedApps(): List<ConnectedApp>

    /**
     * `GET /api/me/devices` — the devices with a session on this account.
     *
     * The guide documents the envelope but not the entry fields, so the model is
     * deliberately sparse: an identifier, a label when the server sends one, and the
     * timestamps it carries. Nothing about the device is inferred.
     */
    suspend fun devices(): List<AccountDevice>

    /** `GET /api/me/<page.path>`, projected to rows. Read-only; secrets are never read. */
    suspend fun page(page: AccountPage): List<PageSection> = emptyList()

    /** Public health routes: `/health/live`, `/health/ready`, `/api/health`. */
    suspend fun serviceStatus(): ServiceStatus

    /**
     * `GET /api/me/logs` — the account's activity log, newest first.
     *
     * The native contract pages by **keyset cursor** and counts the position with `page`:
     * pass the previous response's [ActivityPage.nextCursor] back verbatim as `cursor`, and
     * the page number it belongs to as `page`, and stop when the cursor is null or the page
     * reaches [MAX_ACTIVITY_PAGE_DEPTH]. The cursor is opaque and cannot be reconstructed
     * from an offset; `page` is the sequence position the server's depth cap counts, not a
     * substitute for the cursor.
     *
     * The guide documents filters (`category`, `q`, `from`, `to`) and the product's public
     * page documents them too. The app has no query UI, so it does not send them: inventing
     * filter semantics would mean guessing how the server interprets a query string it
     * never documented in detail.
     */
    suspend fun activity(
        limit: Int = DEFAULT_ACTIVITY_PAGE_SIZE,
        page: Int = 0,
        cursor: String? = null,
    ): ActivityPage

    /**
     * `POST /api/login/qr/approve` — approve the sign-in whose QR code was scanned.
     *
     * [request] and [secret] come from the scanned code (the QR on the other device is
     * `<issuer>/login/qr/approve?request=…&secret=…`); [code] is the six-digit number
     * the other screen shows, which the person types to prove they are looking at it.
     *
     * The route accepts the mobile app's bearer token, and requires it to have been
     * issued recently: an older token answers 401, which is reported as
     * [LoginApprovalOutcome.ReauthRequired] rather than as an expired session — the
     * session is fine, this one action needs a fresh sign-in.
     */
    suspend fun approveLoginApproval(request: String, secret: String, code: String): LoginApprovalOutcome

    /** `POST /api/login/qr/reject` — deny the sign-in whose QR code was scanned. */
    suspend fun denyLoginApproval(request: String, secret: String): LoginApprovalOutcome

    companion object {
        /** The guide's maximum page size; larger requests are clamped server-side anyway. */
        const val MAX_ACTIVITY_PAGE_SIZE: Int = 100

        /** The guide's documented default, used as the app's page size. */
        const val DEFAULT_ACTIVITY_PAGE_SIZE: Int = 25

        /**
         * The guide caps page depth at 500. The app stops before that rather than waiting
         * for the server to refuse: a log that deep is the web page's job, and every page
         * beyond this one would be a request the service has said it will not serve.
         */
        const val MAX_ACTIVITY_PAGE_DEPTH: Int = 500
    }
}
