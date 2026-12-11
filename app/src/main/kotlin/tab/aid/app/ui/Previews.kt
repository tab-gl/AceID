package tab.aid.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import tab.aid.app.ui.activity.ActivityScreen
import tab.aid.app.ui.activity.ActivityViewModel
import tab.aid.app.ui.applications.ApplicationsScreen
import tab.aid.app.ui.applications.ApplicationsViewModel
import tab.aid.app.ui.home.HomeScreen
import tab.aid.app.ui.home.HomeViewModel
import tab.aid.app.ui.identity.IdentityScreen
import tab.aid.app.ui.identity.IdentityViewModel
import tab.aid.app.ui.security.SecurityScreen
import tab.aid.app.ui.security.SecurityViewModel
import tab.aid.app.ui.settings.SettingsScreen
import tab.aid.core.Account
import tab.aid.core.ConnectedApp
import tab.aid.core.AceIdConfig
import tab.aid.core.ActivityEntry
import tab.aid.core.AppPreferences
import tab.aid.core.ServiceHealth
import tab.aid.core.AccountDevice
import tab.aid.core.FailureKind
import tab.aid.core.ServiceStatus
import tab.aid.core.SessionStatus
import tab.aid.core.ThemeChoice
import tab.aid.design.AceIdTheme

/**
 * Compose previews for every screen.
 *
 * Each preview renders a *fixed* state rather than reading a ViewModel, so it is honest
 * about what the layout does with that state and cannot drift when the network layer
 * changes. They exist because the visual states that break in review — a long name, an
 * offline banner above content, an error with retry — are the ones nobody remembers to
 * open by hand. `@Preview` functions live here, not beside the screens, so the production
 * files stay free of sample data.
 *
 * Previews are compiled into debug builds only by the tooling dependency already declared
 * in `app/build.gradle.kts` (`compose.ui.tooling.preview`).
 */

private val previewAccount = Account(
    subject = "usr_01HX9ZK4Q7",
    displayName = "Yash Sharma",
    email = "yash@ace-base.cc",
    username = "yash",
    pictureUrl = null,
    claims = mapOf(
        "email_verified" to "true",
        "locale" to "en-IN",
        "zoneinfo" to "Asia/Kolkata",
    ),
)

private val previewApplications = listOf(
    ConnectedApp(
        grantId = "grant_1",
        clientId = "console_4f9a1c",
        clientName = "Ace Base Console",
        clientUri = "https://console.ace-base.cc",
        scopes = listOf("openid", "profile", "email"),
        expiresAt = "2027-11-02T09:14:00Z",
    ),
    // A grant that never expires, and one with no scope list: both are legal answers.
    ConnectedApp(
        grantId = "grant_2",
        clientId = "cli_77b2de",
        clientName = "Companion CLI",
        clientUri = null,
        scopes = emptyList(),
        expiresAt = null,
    ),
)

/**
 * Devices in the three shapes the card must survive: this device, another one with only
 * a platform, and one whose access was revoked.
 */
private val previewDevices = listOf(
    AccountDevice(
        id = "dev_1",
        name = "Pixel 9",
        platform = "Android",
        lastSeenAt = "2026-12-07T09:58:00Z",
        createdAt = "2026-10-02T11:20:00Z",
        current = true,
        trusted = true,
        revoked = false,
    ),
    AccountDevice(
        id = "dev_2",
        name = null,
        platform = "macOS",
        lastSeenAt = null,
        createdAt = null,
        current = false,
        trusted = null,
        revoked = false,
    ),
    AccountDevice(
        id = "dev_3",
        name = "Old tablet",
        platform = null,
        lastSeenAt = "2026-11-30T18:04:00Z",
        createdAt = null,
        current = false,
        trusted = false,
        revoked = true,
    ),
)

/** Fixed relative ages, so the preview is deterministic instead of drifting with the clock. */
private fun previewLastSeen(raw: String?): String? = when (raw) {
    null -> null
    "2026-12-07T09:58:00Z" -> "Active now"
    "2026-11-30T18:04:00Z" -> "Last seen 7 days ago"
    else -> null
}

private val previewHealth = ServiceStatus(
    health = ServiceHealth.Operational,
    live = true,
    ready = true,
    checkedAtEpochMillis = 0L,
)

private val previewConfig = AceIdConfig(
    issuer = "https://identity.ace-base.cc",
    clientId = "android_preview_client",
    redirectUri = "tab.aid.app:/oauth/callback",
    scopes = "openid profile email offline_access",
)

private val previewActivity = listOf(
    ActivityEntry(
        id = "log_1",
        occurredAtEpochSeconds = 1_796_000_000,
        category = "auth",
        action = "Signed in",
        detail = "Passkey · Chrome on macOS",
        securityRelevant = true,
    ),
    ActivityEntry(
        id = "log_2",
        occurredAtEpochSeconds = 1_795_940_000,
        category = "app",
        action = "Authorized an application",
        detail = "Companion CLI",
        securityRelevant = false,
    ),
    ActivityEntry(
        id = "log_3",
        occurredAtEpochSeconds = null,
        category = "security",
        action = "Password changed",
        detail = null,
        securityRelevant = true,
    ),
)

private val homeLoaded = HomeViewModel.UiState(
    loading = false,
    account = previewAccount,
    applications = previewApplications,
    serviceStatus = previewHealth,
)

@Preview(name = "Overview — loaded", showBackground = true, heightDp = 1400)
@Composable
private fun HomeLoadedPreview() {
    AceIdTheme(darkTheme = false) {
        HomeScreen(
            state = homeLoaded,
            onOpenIdentity = {},
            onOpenApplications = {},
            onOpenSecurity = {},
            onOpenActivity = {},
            onRetry = {},
            onRefresh = {},
        )
    }
}

@Preview(name = "Overview — offline", showBackground = true, heightDp = 1400)
@Composable
private fun HomeOfflinePreview() {
    AceIdTheme(darkTheme = false) {
        HomeScreen(
            state = homeLoaded.copy(offline = true, serviceStatus = null, serviceErrorKind = FailureKind.Offline),
            onOpenIdentity = {},
            onOpenApplications = {},
            onOpenSecurity = {},
            onOpenActivity = {},
            onRetry = {},
            onRefresh = {},
        )
    }
}

@Preview(name = "Overview — loading", showBackground = true, heightDp = 900)
@Composable
private fun HomeLoadingPreview() {
    AceIdTheme(darkTheme = false) {
        HomeScreen(
            state = HomeViewModel.UiState(loading = true),
            onOpenIdentity = {},
            onOpenApplications = {},
            onOpenSecurity = {},
            onOpenActivity = {},
            onRetry = {},
            onRefresh = {},
        )
    }
}

@Preview(name = "Identity", showBackground = true, heightDp = 1200)
@Composable
private fun IdentityPreview() {
    AceIdTheme(darkTheme = false) {
        IdentityScreen(
            state = IdentityViewModel.UiState(
                loading = false,
                account = previewAccount,
                emailVerified = true,
            ),
            onRefresh = {},
        )
    }
}

@Preview(name = "Security", showBackground = true, heightDp = 1200)
@Composable
private fun SecurityPreview() {
    AceIdTheme(darkTheme = false) {
        SecurityScreen(
            state = SecurityViewModel.UiState(
                loading = false,
                status = SessionStatus.SignedIn(previewAccount),
                serviceStatus = previewHealth,
                emailVerified = true,
                email = previewAccount.email,
                devices = previewDevices,
            ),
            issuer = previewConfig.issuer,
            lastSeenLabel = { previewLastSeen(it) },
            onRefresh = {},
            onOpenIdentityWeb = {},
            onReauthenticate = {},
        )
    }
}

@Preview(name = "Applications — empty", showBackground = true, heightDp = 900)
@Composable
private fun ApplicationsEmptyPreview() {
    AceIdTheme(darkTheme = false) {
        ApplicationsScreen(
            state = ApplicationsViewModel.UiState(loading = false, applications = emptyList()),
            onQueryChange = {},
            onRefresh = {},
        )
    }
}

@Preview(name = "Applications — error", showBackground = true, heightDp = 900)
@Composable
private fun ApplicationsErrorPreview() {
    AceIdTheme(darkTheme = false) {
        ApplicationsScreen(
            state = ApplicationsViewModel.UiState(
                loading = false,
                errorKind = FailureKind.ServerError,
            ),
            onQueryChange = {},
            onRefresh = {},
        )
    }
}

@Preview(name = "Activity", showBackground = true, heightDp = 1400)
@Composable
private fun ActivityPreview() {
    AceIdTheme(darkTheme = false) {
        ActivityScreen(
            state = ActivityViewModel.UiState(loading = false, entries = previewActivity, nextCursor = "cursor-3"),
            onBack = {},
            onRefresh = {},
            onLoadMore = {},
            onOpenWeb = {},
        )
    }
}

@Preview(name = "Settings", showBackground = true, heightDp = 1800)
@Composable
private fun SettingsPreview() {
    AceIdTheme(darkTheme = false) {
        SettingsScreen(
            onBack = {},
            preferences = AppPreferences(theme = ThemeChoice.System),
            config = previewConfig,
            biometricAvailable = true,
            onSetTheme = {},
            onSetHaptics = {},
            onSetBiometricLock = {},
            onSignOut = {},
            onOpenPrivacy = {},
            onOpenTerms = {},
            onOpenIdentityWeb = {},
            onOpenDeleteId = {},
        )
    }
}

/**
 * Dark theme is a real second design, not an inversion, so the most colour-dependent
 * screen is previewed in it.
 */
@Preview(name = "Overview — dark", showBackground = true, heightDp = 1400)
@Composable
private fun HomeDarkPreview() {
    AceIdTheme(darkTheme = true) {
        HomeScreen(
            state = homeLoaded,
            onOpenIdentity = {},
            onOpenApplications = {},
            onOpenSecurity = {},
            onOpenActivity = {},
            onRetry = {},
            onRefresh = {},
        )
    }
}

@Preview(name = "Settings — dark", showBackground = true, heightDp = 1800)
@Composable
private fun SettingsDarkPreview() {
    AceIdTheme(darkTheme = true) {
        SettingsScreen(
            onBack = {},
            preferences = AppPreferences(theme = ThemeChoice.Dark),
            config = previewConfig,
            biometricAvailable = false,
            onSetTheme = {},
            onSetHaptics = {},
            onSetBiometricLock = {},
            onSignOut = {},
            onOpenPrivacy = {},
            onOpenTerms = {},
            onOpenIdentityWeb = {},
            onOpenDeleteId = {},
        )
    }
}
