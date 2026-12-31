package tab.aid.core

/**
 * What the identity service answered for a QR sign-in approval.
 *
 * The approval endpoints answer with HTTP statuses rather than a body the UI can read
 * (a 404 covers both "no such request" and "the number did not match"), so the data
 * layer resolves the status here and the screens switch on this closed set instead of
 * on numbers. A transport failure still throws [AceFailure] — only an answer from the
 * service becomes an outcome.
 */
enum class LoginApprovalOutcome {
    /** The sign-in was approved: the other device can finish signing in. */
    Approved,

    /** The sign-in was denied. */
    Denied,

    /**
     * The number did not match the one on the other screen, or the request has expired
     * or was already handled. The service answers 404 for all three and does not say
     * which, so the app does not either.
     */
    NotMatched,

    /**
     * The session is valid but was not signed in recently enough for this action
     * (HTTP 401 `reauthentication_required`). Not a sign-out: the person signs in again
     * and retries the approval.
     */
    ReauthRequired,
}
