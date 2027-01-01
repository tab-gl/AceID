package tab.aid.core

/**
 * A failure the UI can act on.
 *
 * The data layer maps transport, HTTP and SDK exceptions onto this closed set, so screens
 * never switch on raw exception types and server internals never reach the user. [message]
 * is safe to display; it never contains tokens, request bodies or stack traces.
 *
 * [message] is *not* the app's copy. It is an English fallback carried for logs and for any
 * consumer of this module that has no resources; the app composes its own wording from the
 * failure's type (see `FailureCopy.kt`), so the text a user reads follows the device
 * language even though this module cannot reach `res/values/strings.xml`.
 *
 * The distinction matters because it is the difference between translating a screen and
 * translating an app: a view model that returns English here would put an untranslated
 * sentence in a translated snackbar, which is worse than an untranslated screen — there is
 * no context around it to guess from.
 */
sealed class AceFailure(override val message: String) : Exception(message) {

    /** The kind of failure, independent of any wording. */
    abstract val kind: FailureKind

    /** No usable network connection (airplane mode, DNS failure, socket drop). */
    class Offline(message: String = "You're offline. Check your connection and try again.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.Offline
    }

    /** The request exceeded the configured timeout. */
    class Timeout(message: String = "Ace ID took too long to respond. Try again.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.Timeout
    }

    /**
     * The session is no longer usable: the provider rejected the token or there is
     * no session at all. The app must return to the sign-in screen.
     */
    class SessionExpired(message: String = "Your session has ended. Sign in to continue.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.SessionExpired
    }

    /** The provider refused the request (HTTP 403) even though the session is valid. */
    class NotPermitted(message: String = "Your Ace ID does not have access to this.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.NotPermitted
    }

    /** The requested resource does not exist (HTTP 404). */
    class NotFound(message: String = "We couldn't find that.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.NotFound
    }

    /** The identity service failed (5xx) or returned an unreadable body. */
    class ServerError(message: String = "Ace ID is having trouble right now. Try again in a moment.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.ServerError
    }

    /**
     * The TLS handshake with Ace ID failed (bad/expired certificate, MITM proxy, captive
     * portal presenting a self-signed cert). This is *not* "no internet": the network is
     * there, it just cannot be trusted. The difference matters — retrying does nothing, but
     * switching networks or checking a corporate proxy's certificate might.
     */
    class SecureConnection(message: String = "We can’t establish a secure connection to Ace ID. Try a different network or check your connection settings.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.SecureConnection
    }

    /**
     * The response arrived but broke the wire contract — a body this app could not read, or
     * a shape it does not recognise (a schema drift). Unlike [ServerError] this is not the
     * service being busy; it is the contract having moved, and retrying the same request
     * will fail the same way.
     */
    class ResponseRejected(message: String = "Ace ID sent a response this app couldn’t read. Try again, and if it keeps happening, sign out and back in.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.ResponseRejected
    }

    /** Rate limited (HTTP 429). */
    class RateLimited(message: String = "Too many requests. Wait a moment and try again.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.RateLimited
    }

    /** The person declined or cancelled the provider's authorization prompt. */
    class SignInCancelled(message: String = "That sign-in wasn’t completed. Try again when you’re ready.") : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.SignInCancelled
    }

    /** Client-side configuration problem the user can usually fix by signing in again. */
    class Configuration(message: String) : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.Configuration
    }

    /** Anything else, already sanitised by the mapper. */
    class Unknown(message: String = DEFAULT_MESSAGE) : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.Unknown

        companion object {
            /** Placeholder copy; the app replaces this with the current locale's resource. */
            const val DEFAULT_MESSAGE = "Something went wrong. Try again."
        }
    }

    /**
     * The activity cursor is stale or was issued for a different page set. Recoverable by
     * dropping the cursor and reloading page 0; its own kind so the app composes the wording
     * from resources rather than showing the English fallback this module carries for logs.
     */
    class ActivityCursorInvalid(
        message: String = "The activity list has changed. Pull to refresh to reload it.",
    ) : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.ActivityCursorInvalid
    }

    /** The device code expired before it was approved; a new code is the only fix. */
    class CodeExpired(
        message: String = "That code has expired. Get a new one.",
    ) : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.CodeExpired
    }

    /**
     * The activity log has been read to its depth cap. Older entries exist but only on the
     * web account; informational, not an error to retry.
     */
    class ActivityPageLimit(
        message: String = "Older activity is available in your Ace ID account on the web.",
    ) : AceFailure(message) {
        override val kind: FailureKind get() = FailureKind.ActivityPageLimit
    }
}

/**
 * The failure's kind, with no wording attached.
 *
 * This is the value that crosses module boundaries. `:domain` has no resource context and
 * should not pretend to; naming a kind lets the app, which does, decide what to say —
 * and lets a server-supplied message (already sanitised by the mapper) be shown for the
 * cases where the server's own words are more useful than a generic one.
 */
enum class FailureKind {
    Offline,
    Timeout,
    SessionExpired,
    NotPermitted,
    NotFound,
    ServerError,
    RateLimited,
    SignInCancelled,
    Configuration,
    /** A TLS handshake or certificate problem — not a connectivity failure. */
    SecureConnection,
    /** The response broke the wire contract (unreadable body, wrong shape). */
    ResponseRejected,
    /**
     * The activity cursor is stale or was issued for a different page set. Recoverable by
     * dropping the cursor and reloading page 0; surfaced as its own kind so the app words it
     * from resources rather than leaking an English sentence into a translated card.
     */
    ActivityCursorInvalid,
    /**
     * The activity log has been read to its depth cap. Older entries exist but only on the
     * web account; informational, not an error to retry.
     */
    ActivityPageLimit,
    /**
     * The device code (RFC 8628) expired or was refused before it was approved. Not an
     * error to retry — the screen offers a fresh code.
     */
    CodeExpired,
    Unknown,
}
