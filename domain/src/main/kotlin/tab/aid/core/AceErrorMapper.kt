package tab.aid.core

/**
 * Maps a transport/HTTP outcome onto [AceFailure].
 *
 * This lives in the domain module so the rules are identical for the account API
 * and the SDK gateway, and so they can be unit-tested without Android. The rules
 * follow the documented behaviour of the first-party clients:
 *
 * - 401 means the access token is no longer accepted -> the session is over.
 * - 403 is an authorisation decision about a valid session -> not permitted.
 * - 5xx bodies are never surfaced (they can leak internals).
 * - 4xx bodies may carry a developer-facing `error` string, which the API
 *   contract describes; the caller may pass it in and retain it.
 */
object AceErrorMapper {

    /**
     * Maps a status and the server's own error text onto a failure.
     *
     * Where the server says something usable, its message is carried through and the app
     * shows it verbatim: it knows more about the request than a generic sentence does.
     * Where it does not, the failure falls back to `Unknown`'s *default* message, which the
     * app does not display — `FailureKind.Unknown` is resolved to the app's own wording.
     * That is deliberate: inventing a per-status English sentence here would put copy in a
     * module that has no resources and no language, which is the bug this shape avoids.
     */
    fun fromStatus(status: Int, serverMessage: String? = null): AceFailure = when (status) {
        400, 409, 422 -> AceFailure.Unknown(serverMessage?.sanitised() ?: DEFAULT_UNKNOWN_MESSAGE)
        // 425 means the server is still processing the previous request; the client already
        // retries it, so reaching here is a timeout from the user's point of view.
        425 -> AceFailure.Timeout()
        401 -> AceFailure.SessionExpired()
        403 -> AceFailure.NotPermitted()
        404 -> AceFailure.NotFound()
        408 -> AceFailure.Timeout()
        429 -> AceFailure.RateLimited()
        in 500..599 -> AceFailure.ServerError()
        else -> AceFailure.Unknown()
    }

    /** Must match `FailureKind.Unknown`'s default so the app can recognise a placeholder. */
    private const val DEFAULT_UNKNOWN_MESSAGE = "Something went wrong. Try again."

    /**
     * Keeps a server-authored message only when it is plausibly safe: bounded
     * length, single line, and free of URLs that could have been logged from an
     * internal redirect. Returns null when the message is not safe to show.
     */
    fun String?.sanitised(): String? {
        val value = this?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (value.length > 200) return null
        if (value.contains('\n') || value.contains('\r')) return null
        if (value.contains("http://", ignoreCase = true) || value.contains("https://", ignoreCase = true)) return null
        return value
    }
}
