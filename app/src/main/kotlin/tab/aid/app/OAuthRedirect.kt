package tab.aid.app

import android.net.Uri

/**
 * The one rule that decides whether an inbound intent is *our* OAuth callback.
 *
 * This lives in its own object, rather than inline in `MainActivity`, because it is a
 * security boundary and a boundary that exists only inside an Activity can only be tested by
 * re-implementing it. A test that restates the rule proves the test agrees with itself; it
 * cannot notice when the real guard changes. `MainActivity` calls [matches] and nothing else,
 * so the tests exercise the same code the app runs.
 *
 * What it enforces:
 * - the scheme must equal the configured one, case-insensitively (URI schemes are
 *   case-insensitive; the path is not);
 * - the path must equal the configured one exactly after one leading slash is removed, so
 *   `tab.aid.app:/oauth/callback/../../x` and `tab.aid.app:/oauth/callbackx` are both refused;
 * - nothing about the query is inspected here. The `state` and the authorization code are the
 *   SDK's to validate, and it validates them against the transaction it persisted. Duplicating
 *   that check in the app would create a second, weaker source of truth.
 *
 * Deliberately **not** accepted: a URI whose host is non-empty. `tab.aid.app:/oauth/callback`
 * (the registered form) parses with a null host; `//something/` would introduce one, and the
 * SDK's token exchange is only expecting the registered string.
 */
object OAuthRedirect {

    /** True when [uri] is the callback for [configured] (e.g. `tab.aid.app:/oauth/callback`). */
    fun matches(uri: Uri, configured: String): Boolean {
        val scheme = configured.substringBefore(":", missingDelimiterValue = "")
        if (scheme.isEmpty()) return false
        // An authority form exists to point at a host: `scheme://host/path`,
        // `scheme:///path` or `scheme://`. Refuse it on the raw string, before parsing.
        // `Uri.host` is not a reliable test for this — it is null for `scheme:///path` and
        // for an empty authority, which is exactly the shape that would otherwise slip
        // through, so the guard has to look at what follows the colon.
        val afterScheme = uri.schemeSpecificPart.orEmpty()
        if (afterScheme.startsWith("//")) return false
        val expectedPath = configured.substringAfter(":").removePrefix("/")
        if (expectedPath.isEmpty()) return false

        if (!uri.scheme.equals(scheme, ignoreCase = true)) return false
        // Belt and braces for a parser that keeps an empty authority's host as `""`:
        // the registered redirect has no host, so any host at all is someone else's URI.
        if (!uri.host.isNullOrEmpty()) return false
        return uri.path?.removePrefix("/") == expectedPath
    }

    /**
     * A fingerprint for diagnostics: the scheme and path only.
     *
     * The full URI carries `code` and `state`, which are single-use secrets; a log line, a
     * crash report or an analytics event that captured them would hand out a completed
     * authorization. This exists so a rejection can be reported without ever doing that.
     */
    fun describe(uri: Uri): String {
        val scheme = uri.scheme ?: ""
        val path = uri.path ?: ""
        return "$scheme:$path"
    }
}
