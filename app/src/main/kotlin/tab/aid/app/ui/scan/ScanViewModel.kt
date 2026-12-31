package tab.aid.app.ui.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tab.aid.core.AccountRepository
import tab.aid.core.AceFailure
import tab.aid.core.FailureKind
import tab.aid.core.LoginApprovalOutcome
import java.net.URI
import java.net.URLDecoder

/** The two values a scanned Ace ID sign-in QR carries. */
data class ApprovalLink(val request: String, val secret: String)

/**
 * The scan-and-approve screen: scan the QR the other device shows, type the six-digit
 * number it displays, approve (or deny).
 *
 * The flow is the one the Ace ID website runs, moved onto the phone: the website shows
 * `<issuer>/login/qr/approve?request=…&secret=…` as a QR code and a number to match, and
 * the approving device posts the decision. A request lives for five minutes and can be
 * used once.
 *
 * Nothing here decides what a person reads: failures keep their [FailureKind] and the
 * screen resolves the wording from resources, as everywhere else in the app.
 */
class ScanViewModel(
    private val accounts: AccountRepository,
    private val issuer: String,
) : ViewModel() {

    data class UiState(
        /** The approval request being decided, or null while the camera is scanning. */
        val request: String? = null,
        val secret: String? = null,
        /** What has been typed of the six-digit number. */
        val code: String = "",
        val submitting: Boolean = false,
        /** The service's answer, once it has given one. */
        val outcome: LoginApprovalOutcome? = null,
        val failureKind: FailureKind? = null,
    ) {
        /** The code is six digits; the service rejects anything else without looking. */
        val codeComplete: Boolean get() = code.length == CODE_LENGTH
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    /**
     * A QR was decoded. Only the first valid code counts: the analyzer keeps delivering
     * frames until the camera stops, and the second frame must not replace a request the
     * person is already deciding.
     */
    fun onScanned(raw: String) {
        val current = _state.value
        if (current.request != null) return
        val link = parseApprovalLink(raw, issuer) ?: return
        _state.value = current.copy(
            request = link.request,
            secret = link.secret,
            code = "",
            outcome = null,
            failureKind = null,
        )
    }

    fun onCodeChange(text: String) {
        val digits = text.filter { it.isDigit() }.take(CODE_LENGTH)
        _state.value = _state.value.copy(code = digits, failureKind = null)
    }

    fun approve() {
        val current = _state.value
        val request = current.request ?: return
        val secret = current.secret ?: return
        if (current.submitting || !current.codeComplete) return
        submit(current) { accounts.approveLoginApproval(request, secret, current.code) }
    }

    fun deny() {
        val current = _state.value
        val request = current.request ?: return
        val secret = current.secret ?: return
        if (current.submitting) return
        submit(current) { accounts.denyLoginApproval(request, secret) }
    }

    /** Back to the camera: a new QR, or the same one scanned again. */
    fun scanAgain() {
        _state.value = UiState()
    }

    private fun submit(current: UiState, call: suspend () -> LoginApprovalOutcome) {
        _state.value = current.copy(submitting = true, failureKind = null)
        viewModelScope.launch {
            try {
                val outcome = call()
                _state.value = _state.value.copy(submitting = false, outcome = outcome)
            } catch (cancellation: kotlinx.coroutines.CancellationException) {
                throw cancellation
            } catch (failure: AceFailure) {
                // The kind only: the screen resolves the wording from resources, as every
                // other failure in the app does (FailureCopy.kt).
                _state.value = _state.value.copy(submitting = false, failureKind = failure.kind)
            } catch (error: Throwable) {
                _state.value = _state.value.copy(submitting = false, failureKind = FailureKind.Unknown)
            }
        }
    }

    companion object {
        const val CODE_LENGTH: Int = 6

        /**
         * Reads the QR's contents into a request and a secret, or null when the code is
         * not an Ace ID sign-in code for this issuer.
         *
         * The host is checked against the configured issuer so a QR made for another
         * site (or a look-alike host) cannot be approved against this account, and the
         * path is checked so no other Ace ID URL is mistaken for a sign-in request.
         * [java.net.URI] rather than `android.net.Uri`, so this parses in a plain JVM
         * test with no Android runtime.
         */
        fun parseApprovalLink(raw: String, issuer: String): ApprovalLink? {
            val uri = try {
                URI(raw.trim())
            } catch (error: Exception) {
                return null
            }
            val expected = try {
                URI(issuer)
            } catch (error: Exception) {
                return null
            }
            if (!"https".equals(uri.scheme, ignoreCase = true)) return null
            if (!uri.host.equals(expected.host, ignoreCase = true)) return null
            if (uri.path?.trimEnd('/') != "/login/qr/approve") return null
            val query = uri.rawQuery ?: return null
            val params = query.split('&').mapNotNull { part ->
                val at = part.indexOf('=')
                if (at <= 0) {
                    null
                } else {
                    decode(part.substring(0, at)) to decode(part.substring(at + 1))
                }
            }.toMap()
            val request = params["request"]?.takeIf { it.isNotBlank() } ?: return null
            val secret = params["secret"]?.takeIf { it.isNotBlank() } ?: return null
            return ApprovalLink(request = request, secret = secret)
        }

        private fun decode(value: String): String = try {
            URLDecoder.decode(value, "UTF-8")
        } catch (error: IllegalArgumentException) {
            value
        }
    }
}
