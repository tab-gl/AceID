package tab.aid.data

import kotlinx.coroutines.CancellationException
import tab.aid.core.AceFailure
import tab.aid.sdk.AidConfigurationException
import tab.aid.sdk.AidDiscoveryException
import tab.aid.sdk.AidException
import tab.aid.sdk.AidTokenEndpointException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Collections
import java.util.IdentityHashMap

/**
 * Converts SDK failures into the app's closed, safe-to-display failure set.
 *
 * The SDK intentionally keeps provider descriptions and request URLs out of user copy.
 * This mapper inspects only status codes, exception types, and a short allow-list of OAuth
 * error codes; it never forwards an arbitrary provider description, URL, or token.
 */
internal object SdkFailureMapper {

    private const val HTTP_STATUS_PATTERN = "\\bHTTP\\s+(\\d{3})\\b"
    private const val AUTHORIZATION_ERROR_PREFIX = "OIDC authorization failed:"
    private const val MAX_CAUSE_DEPTH = 8

    fun map(error: Throwable): AceFailure {
        val causes = causeChain(error)
        causes.filterIsInstance<CancellationException>().firstOrNull()?.let { throw it }
        if (error is AceFailure) return error

        val tokenError = causes.filterIsInstance<AidTokenEndpointException>().firstOrNull()
        val oauthErrorCode = tokenError?.errorCode?.lowercase()
            ?: authorizationErrorCode(causes)
        val status = httpStatus(causes)

        // A cancelled provider prompt is an expected end to sign-in, not an outage.
        if (oauthErrorCode != null && oauthErrorCode in USER_CANCELLATION_CODES) {
            return AceFailure.SignInCancelled()
        }

        if (causes.any { it is SocketTimeoutException } ||
            causes.any { it.message.orEmpty().contains("timeout", ignoreCase = true) ||
                it.message.orEmpty().contains("timed out", ignoreCase = true) }
        ) {
            return AceFailure.Timeout()
        }

        when (oauthErrorCode) {
            "invalid_grant" -> return AceFailure.SessionExpired()
            "slow_down" -> return AceFailure.RateLimited()
            "expired_token" -> return AceFailure.CodeExpired()
            "server_error", "temporarily_unavailable" -> return AceFailure.ServerError()
        }

        if (oauthErrorCode != null && oauthErrorCode in CONFIGURATION_ERROR_CODES) {
            return AceFailure.Configuration("Ace ID rejected this app's sign-in configuration.")
        }

        if (status != null) {
            when (status) {
                401 -> return AceFailure.SessionExpired()
                403 -> return AceFailure.NotPermitted()
                404 -> return AceFailure.NotFound()
                408 -> return AceFailure.Timeout()
                429 -> return AceFailure.RateLimited()
                in 500..599 -> return AceFailure.ServerError()
            }
        }

        if (causes.any { it is UnknownHostException || it is ConnectException || it is IOException }) {
            return AceFailure.Offline()
        }

        val sdkMessage = causes.filterIsInstance<AidException>()
            .firstOrNull()?.message.orEmpty()
        if (sdkMessage.contains("no authenticated", ignoreCase = true)) {
            return AceFailure.SessionExpired()
        }
        if (causes.any { it is AidConfigurationException || it is AidDiscoveryException } ||
            sdkMessage.contains("configuration", ignoreCase = true)
        ) {
            return AceFailure.Configuration("Ace ID sign-in is not configured correctly for this build.")
        }

        // A missing or mismatched class is a packaging defect (a dependency the SDK needs
        // that the build did not ship), not something the user can retry: saying so beats
        // "Something went wrong". The sign-in that used to hit this was androidx.browser,
        // which the flatDir AAR cannot pull in itself.
        if (causes.any { it is LinkageError }) {
            return AceFailure.Configuration("Ace ID sign-in is not configured correctly for this build.")
        }

        // The browser handoff needs something that can open an https URL. A device with no
        // browser (or one that has been disabled) throws here, and "try again" would loop:
        // say what is missing instead.
        if (causes.any { it is android.content.ActivityNotFoundException }) {
            return AceFailure.Unknown(
                "No browser is available to finish signing in. Install a browser and try again.",
            )
        }

        // Avoid leaving the user with the same generic banner when the SDK can identify a
        // known race. The app's state machine prevents a second tap, but a restored or
        // process-death flow can still reach this SDK guard.
        if (sdkMessage.contains("login is already in progress", ignoreCase = true)) {
            return AceFailure.Unknown("A sign-in is already in progress. Wait for it to finish, then try again.")
        }

        return AceFailure.Unknown()
    }

    private fun authorizationErrorCode(causes: List<Throwable>): String? {
        val message = causes.filterIsInstance<AidException>()
            .firstOrNull { it.message.orEmpty().startsWith(AUTHORIZATION_ERROR_PREFIX, ignoreCase = true) }
            ?.message ?: return null
        return message.substringAfter(':', missingDelimiterValue = "")
            .trim()
            .lowercase()
            .takeIf { it in KNOWN_PROVIDER_ERROR_CODES }
    }

    private fun httpStatus(causes: List<Throwable>): Int? {
        val pattern = Regex(HTTP_STATUS_PATTERN, RegexOption.IGNORE_CASE)
        return causes.asSequence()
            .mapNotNull { cause -> pattern.find(cause.message.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull() }
            .firstOrNull()
    }

    private fun causeChain(error: Throwable): List<Throwable> {
        val visited = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        val result = ArrayList<Throwable>(MAX_CAUSE_DEPTH)
        var current: Throwable? = error
        while (current != null && result.size < MAX_CAUSE_DEPTH && visited.add(current)) {
            result += current
            current = current.cause
        }
        return result
    }

    private val USER_CANCELLATION_CODES = setOf("access_denied", "user_cancelled", "user_canceled")
    private val CONFIGURATION_ERROR_CODES = setOf(
        "invalid_client",
        "unauthorized_client",
        "unsupported_grant_type",
        "invalid_scope",
    )

    /** Only codes the SDK itself can put after its fixed prefix are considered here. */
    private val KNOWN_PROVIDER_ERROR_CODES = USER_CANCELLATION_CODES + CONFIGURATION_ERROR_CODES + setOf(
        "interaction_required",
        "login_required",
        "account_selection_required",
        "consent_required",
        "invalid_request",
        "invalid_scope",
        "server_error",
        "temporarily_unavailable",
    )
}
