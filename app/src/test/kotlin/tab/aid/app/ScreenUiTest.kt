package tab.aid.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tab.aid.app.ui.activity.ActivityScreen
import tab.aid.app.ui.activity.ActivityViewModel
import tab.aid.app.ui.home.HomeViewModel
import tab.aid.app.ui.home.HomeScreen
import tab.aid.app.ui.signin.SignInScreen
import tab.aid.core.FailureKind
import tab.aid.core.ServiceHealth
import tab.aid.core.ServiceStatus
import tab.aid.design.AceIdTheme

/**
 * Screen-level Compose tests: the states a person actually meets.
 *
 * Run on the JVM through Robolectric so they gate every pull request without an
 * emulator; the same composition is exercised on-device by the instrumentation
 * test in `androidTest`.
 */
// w412dp-h915dp-xxhdpi is a Pixel-class viewport. Robolectric's default window is
// 320x470dp, which is smaller than any supported phone; because these screens scroll,
// content a user reaches by scrolling was clipped out of the test window and
// assertIsDisplayed() failed on copy that renders correctly on a device. The qualifiers
// describe the window instead of shrinking the product's padding to fit its absence, and
// assertExists() would have stopped asserting visibility at all.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScreenUiTest {

    @get:Rule
    val compose = createComposeRule()

    private fun homeState(
        loading: Boolean = false,
        offline: Boolean = false,
        error: String? = null,
    ) = HomeViewModel.UiState(
        loading = loading,
        account = TestAccounts.yash,
        applications = TestAccounts.applications,
        serviceStatus = ServiceStatus(ServiceHealth.Operational, true, true, 0L),
        applicationsErrorKind = error?.let { FailureKind.ServerError },
        applicationsErrorDetail = error,
        offline = offline,
    )

    @Test
    fun homeShowsIdentityHealthAndApplications() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                HomeScreen(
                    state = homeState(),
                    onOpenIdentity = {},
                    onOpenApplications = {},
                    onOpenSecurity = {},
                    onOpenActivity = {},
                    onRetry = {},
                    onRefresh = {},
                )
            }
        }
        compose.onNodeWithText("YOUR ACE ID").assertIsDisplayed()
        compose.onNodeWithText("Yash Sharma").assertIsDisplayed()
        compose.onNodeWithText("Refresh").assertIsDisplayed()
        compose.onNodeWithText("All systems operational".uppercase()).assertIsDisplayed()
        compose.onNodeWithText("Northstar").assertIsDisplayed()
    }

    @Test
    fun homeExplainsOfflineWithoutHidingContent() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                HomeScreen(
                    state = homeState(offline = true),
                    onOpenIdentity = {},
                    onOpenApplications = {},
                    onOpenSecurity = {},
                    onOpenActivity = {},
                    onRetry = {},
                    onRefresh = {},
                )
            }
        }
        compose.onNodeWithText("You're offline. Showing what we last loaded.").assertIsDisplayed()
        compose.onNodeWithText("Yash Sharma").assertIsDisplayed()
    }

    @Test
    fun homeApplicationErrorOffersARetry() {
        var retried = false
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                HomeScreen(
                    state = homeState(error = "Ace ID is having trouble right now. Try again in a moment."),
                    onOpenIdentity = {},
                    onOpenApplications = {},
                    onOpenSecurity = {},
                    onOpenActivity = {},
                    onRetry = { retried = true },
                    onRefresh = {},
                )
            }
        }
        compose.onNodeWithText("Ace ID is having trouble right now. Try again in a moment.").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertTrue(retried)
    }

    @Test
    fun signInExplainsThatTheBrowserHandlesThePassword() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SignInScreen(
                    signingIn = false,
                    misconfigured = false,
                    issuer = "https://identity.ace-base.cc",
                    message = null,
                    onSignIn = {},
                    onDismissMessage = {},
                    onOpenUrl = {},
                )
            }
        }
        compose.onNodeWithText("Continue with Ace ID").assertIsDisplayed()
        compose.onNodeWithText("Continue with Ace ID.").assertIsDisplayed()
    }

    @Test
    fun signInShowsTheConfigurationRemedyWhenNoClientIdIsSet() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SignInScreen(
                    signingIn = false,
                    misconfigured = true,
                    issuer = "https://identity.ace-base.cc",
                    message = null,
                    onSignIn = {},
                    onDismissMessage = {},
                    onOpenUrl = {},
                )
            }
        }
        compose.onNodeWithText("Configuration needed").assertIsDisplayed()
        compose.onNodeWithText("Continue with Ace ID").assertIsDisplayed()
    }

    @Test
    fun signInSurfacesAMessageAndCanDismissIt() {
        var dismissed = false
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SignInScreen(
                    signingIn = false,
                    misconfigured = false,
                    issuer = "https://identity.ace-base.cc",
                    message = "Your session ended. Sign in to continue.",
                    onSignIn = {},
                    onDismissMessage = { dismissed = true },
                    onOpenUrl = {},
                )
            }
        }
        compose.onNodeWithText("Your session ended. Sign in to continue.").assertIsDisplayed()
        compose.onNodeWithText("Dismiss").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun activityListsWhatTheServiceReturned() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                ActivityScreen(
                    state = ActivityViewModel.UiState(loading = false, entries = TestAccounts.activity),
                    onBack = {},
                    onRefresh = {},
                    onLoadMore = {},
                    onOpenWeb = {},
                )
            }
        }
        compose.onNodeWithText("Signed in").assertIsDisplayed()
        compose.onNodeWithText("Added a passkey").assertIsDisplayed()
        compose.onNodeWithText("Security").assertIsDisplayed()
        // The screen never implies it is the full record.
        compose.onNodeWithText(
            "Ace ID removes sensitive metadata from these entries before they reach this device.",
        ).assertIsDisplayed()
    }

    @Test
    fun activityWithNothingRecordedSaysSo() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                ActivityScreen(
                    state = ActivityViewModel.UiState(loading = false, entries = emptyList()),
                    onBack = {},
                    onRefresh = {},
                    onLoadMore = {},
                    onOpenWeb = {},
                )
            }
        }
        compose.onNodeWithText("No activity yet").assertIsDisplayed()
    }

    @Test
    fun activityFailureOffersRetryRatherThanAnEmptyList() {
        var retried = false
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                ActivityScreen(
                    state = ActivityViewModel.UiState(
                        loading = false,
                        errorKind = FailureKind.ServerError,
                    ),
                    onBack = {},
                    onRefresh = { retried = true },
                    onLoadMore = {},
                    onOpenWeb = {},
                )
            }
        }
        compose.onNodeWithText("Couldn't load activity").assertIsDisplayed()
        // The body comes from the shared failure copy — the state carries only the kind — so
        // the test asserts the resource's own text rather than a string it slipped into state.
        compose.onNodeWithText("Ace ID is having trouble right now. Try again in a moment.")
            .assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertTrue(retried)
    }

    @Test
    fun theSocialProvidersOpenTheIdentityPage() {
        val opened = mutableListOf<String>()
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SignInScreen(
                    signingIn = false,
                    misconfigured = false,
                    issuer = "https://identity.ace-base.cc",
                    message = null,
                    onSignIn = {},
                    onDismissMessage = {},
                    onOpenUrl = { opened += it },
                )
            }
        }
        compose.onNodeWithText("Continue with GitHub").performClick()
        compose.onNodeWithText("Continue with Microsoft").performClick()
        compose.onNodeWithText("Continue with Discord").performClick()
        assertEquals(
            listOf(
                "https://identity.ace-base.cc/login",
                "https://identity.ace-base.cc/login",
                "https://identity.ace-base.cc/login",
            ),
            opened,
        )
    }

    @Test
    fun signInShowsProgressWhileTheBrowserIsOpen() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SignInScreen(
                    signingIn = true,
                    misconfigured = false,
                    issuer = "https://identity.ace-base.cc",
                    message = null,
                    onSignIn = {},
                    onDismissMessage = {},
                    onOpenUrl = {},
                )
            }
        }
        compose.onNodeWithText("Waiting for Ace ID…").assertIsDisplayed()
    }
}
