package tab.aid.core

/** Account pages the app renders natively, each backed by one `GET /api/me/<path>`. */
enum class AccountPage(val path: String) {
    SignInMethods("login-methods"),
    TrustedBrowsers("trusted-browsers"),
    Webhooks("webhooks"),
}

enum class PageSectionKind { Passkeys, Emails, Providers, Authenticator, Browsers, Webhooks }

data class PageRow(
    val title: String,
    val detail: String? = null,
    val on: Boolean? = null,
    val current: Boolean = false,
)

data class PageSection(val kind: PageSectionKind, val rows: List<PageRow>)
