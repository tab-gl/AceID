package app.tab.aid.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.tab.aid.R
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind

/**
 * Failure copy, resolved in the one module that has resources.
 *
 * `:domain` and the view models carry a [FailureKind] and, for two kinds only, the text
 * their producer supplied. They cannot say what a user reads: `:domain` has no resource
 * context at all, and a view model that emitted a sentence would put English into a
 * translated snackbar or error card — worse than an untranslated screen, because a card or
 * a snackbar has no surrounding context to guess the meaning from.
 *
 * Two kinds deliberately keep their producer's words:
 *
 * - [FailureKind.Configuration] is a developer instruction ("set aceid.clientId"), which
 *   this layer must not paraphrase into "something went wrong".
 * - [FailureKind.Unknown] may carry a sanitised server message that is more specific than
 *   anything generic. The mapper guarantees it is single-line, short and URL-free.
 *
 * Everything else is a kind, and the words for it live in `res/values/strings.xml`.
 */

/**
 * The message for a state that could not read something, from the kind the view model kept
 * and the detail it kept with it.
 *
 * A null kind means the producer had a message but no kind (a raw exception, or a state
 * built before kinds existed); [detail] is then all there is.
 */
@Composable
fun failureMessage(kind: FailureKind?, detail: String? = null): String {
    if (kind == null) return detail.orEmpty()
    if (kind == FailureKind.Configuration || kind == FailureKind.Unknown) {
        return detail?.takeIf { it.isNotBlank() } ?: stringResource(R.string.failure_unknown)
    }
    return when (kind) {
        FailureKind.Offline -> stringResource(R.string.failure_offline)
        FailureKind.Timeout -> stringResource(R.string.failure_timeout)
        FailureKind.SessionExpired -> stringResource(R.string.failure_session_expired)
        FailureKind.NotPermitted -> stringResource(R.string.failure_not_permitted)
        FailureKind.NotFound -> stringResource(R.string.failure_not_found)
        FailureKind.ServerError -> stringResource(R.string.failure_server_error)
        FailureKind.RateLimited -> stringResource(R.string.failure_rate_limited)
        FailureKind.SignInCancelled -> stringResource(R.string.event_sign_in_abandoned)
        FailureKind.SecureConnection -> stringResource(R.string.failure_secure_connection)
        FailureKind.ResponseRejected -> stringResource(R.string.failure_response_rejected)
        FailureKind.ActivityCursorInvalid -> stringResource(R.string.failure_activity_cursor_invalid)
        FailureKind.ActivityPageLimit -> stringResource(R.string.failure_activity_page_limit)
        FailureKind.CodeExpired -> stringResource(R.string.failure_code_expired)
        // Handled above; listed so the compiler asks for a decision if a kind is added.
        FailureKind.Configuration, FailureKind.Unknown -> detail.orEmpty()
    }
}

/** The message for a throwable, when a call site still holds one rather than a kind. */
@Composable
fun failureMessage(failure: Throwable?): String? {
    val ace = failure as? AceFailure
    if (ace != null) return failureMessage(kind = ace.kind, detail = ace.message)
    return failure?.let { stringResource(R.string.failure_unknown) }
}

/**
 * The kind a state should keep for a throwable, and the one detail worth keeping.
 *
 * Used at the boundary: a view model turns its exception into these two fields and never
 * into a sentence. `Unknown`'s default placeholder is dropped, because keeping it would let
 * a generic English string travel through the app and be shown by any consumer that forgot
 * to resolve the kind.
 */
fun failureState(failure: Throwable?): Pair<FailureKind?, String?> {
    // No failure is not an unknown failure. Call sites build a state from whatever came
    // back — often `failureState(result.exceptionOrNull())` on a *successful* read — and
    // mapping null to Unknown put "Something went wrong" on every screen that refreshed
    // successfully, over the top of data that had just loaded. Callers that want a kind for
    // a non-Ace throwable should use failureMessage(Throwable?), which words it.
    if (failure == null) return null to null
    val ace = failure as? AceFailure ?: return FailureKind.Unknown to null
    val detail = when (ace.kind) {
        FailureKind.Configuration -> ace.message
        FailureKind.Unknown -> ace.message.takeIf { it != AceFailure.Unknown.DEFAULT_MESSAGE }
        else -> null
    }
    return ace.kind to detail
}

/**
 * The wording for a [FailureKind], for code that is not a composable — the event collector
 * in `AceIdApp`, which is a `LaunchedEffect` and cannot call `stringResource`.
 */
data class FailureCopy(
    val offline: String,
    val timeout: String,
    val sessionExpired: String,
    val notPermitted: String,
    val notFound: String,
    val serverError: String,
    val rateLimited: String,
    val signInCancelled: String,
    val secureConnection: String,
    val responseRejected: String,
    val activityCursorInvalid: String,
    val activityPageLimit: String,
    val codeExpired: String,
    val unknown: String,
) {
    /** The message for [kind], or null when the kind carries its own text. */
    fun messageFor(kind: FailureKind): String? = when (kind) {
        FailureKind.Offline -> offline
        FailureKind.Timeout -> timeout
        FailureKind.SessionExpired -> sessionExpired
        FailureKind.NotPermitted -> notPermitted
        FailureKind.NotFound -> notFound
        FailureKind.ServerError -> serverError
        FailureKind.RateLimited -> rateLimited
        FailureKind.SignInCancelled -> signInCancelled
        FailureKind.SecureConnection -> secureConnection
        FailureKind.ResponseRejected -> responseRejected
        FailureKind.ActivityCursorInvalid -> activityCursorInvalid
        FailureKind.ActivityPageLimit -> activityPageLimit
        FailureKind.CodeExpired -> codeExpired
        FailureKind.Unknown, FailureKind.Configuration -> null
    }

    /** The message for [kind], falling back to [detail] and then to generic text. */
    fun message(kind: FailureKind, detail: String? = null): String =
        messageFor(kind) ?: detail?.takeIf { it.isNotBlank() } ?: unknown

    companion object {
        @Composable
        fun fromResources(): FailureCopy = FailureCopy(
            offline = stringResource(R.string.failure_offline),
            timeout = stringResource(R.string.failure_timeout),
            sessionExpired = stringResource(R.string.failure_session_expired),
            notPermitted = stringResource(R.string.failure_not_permitted),
            notFound = stringResource(R.string.failure_not_found),
            serverError = stringResource(R.string.failure_server_error),
            rateLimited = stringResource(R.string.failure_rate_limited),
            signInCancelled = stringResource(R.string.event_sign_in_abandoned),
            secureConnection = stringResource(R.string.failure_secure_connection),
            responseRejected = stringResource(R.string.failure_response_rejected),
            activityCursorInvalid = stringResource(R.string.failure_activity_cursor_invalid),
            activityPageLimit = stringResource(R.string.failure_activity_page_limit),
            codeExpired = stringResource(R.string.failure_code_expired),
            unknown = stringResource(R.string.failure_unknown),
        )
    }
}

/**
 * The confirmations and the one non-error notice, resolved once for the event collector.
 *
 * Kept apart from [FailureCopy] because these are not failures: a snackbar that read
 * "something went wrong" in the tone of "signed in" would be the same bug reversed.
 */
data class EventCopy(
    val signedIn: String,
    val signedInAgain: String,
    val signedOut: String,
    val finishInBrowser: String,
    val signInAbandoned: String,
    val redirectRejected: String,
) {
    fun done(event: AppViewModel.AppEvent.Done): String = when (event) {
        AppViewModel.AppEvent.Done.SignedIn -> signedIn
        AppViewModel.AppEvent.Done.SignedInAgain -> signedInAgain
        AppViewModel.AppEvent.Done.SignedOut -> signedOut
        AppViewModel.AppEvent.Done.FinishSignInInBrowser -> finishInBrowser
    }

    companion object {
        @Composable
        fun fromResources(): EventCopy = EventCopy(
            signedIn = stringResource(R.string.event_signed_in),
            signedInAgain = stringResource(R.string.event_signed_in_again),
            signedOut = stringResource(R.string.event_signed_out),
            finishInBrowser = stringResource(R.string.event_finish_in_browser),
            signInAbandoned = stringResource(R.string.event_sign_in_abandoned),
            redirectRejected = stringResource(R.string.event_redirect_rejected),
        )
    }
}
