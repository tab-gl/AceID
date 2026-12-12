package tab.aid.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    /**
     * Asserts that [text] is not merely composed but reachable by scrolling.
     *
     * These screens scroll. Compose only measures what fits the window, so copy further
     * down is not composed at all — and `assertIsDisplayed()` then fails with "is not
     * displayed" on perfectly correct copy. Home and Security use a scrolling Column,
     * Activity a LazyColumn; `performScrollTo` handles both, and asserting visible
     * afterwards is stronger than `assertExists`, which would pass on content clipped
     * out of view — exactly the clipping the layout work must not regress.
     */
    private fun assertReachable(text: String) {
        val node = compose.onNodeWithText(text)
        // Not every screen area scrolls: Activity puts its error and empty states beside the
        // list, not inside it. performScrollTo() throws "no parent layout with a Scroll
        // SemanticsAction" on those. Scrolling first only where a scroll exists keeps the
        // reachability assertion for list content without failing on already-visible content.
        runCatching { node.performScrollTo() }
        node.assertIsDisplayed()
    }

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
        // The eyebrow is uppercased by AceEyebrow; the page title is not. This asserted
        // "YOUR ACE ID", which is the *title* text in caps — nothing renders that, so the
        // assertion could never pass.
        assertReachable("OVERVIEW")
        assertReachable("Your Ace ID")
        assertReachable("Yash Sharma")
        assertReachable("Refresh")
        // AceStatusChip renders its label uppercased.
        assertReachable("ALL SYSTEMS OPERATIONAL")
        assertReachable("Northstar")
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
        // The banner renders failure_offline. It also used to hardcode a different English
        // sentence in the design system, which no locale could translate.
        assertReachable("You’re offline. Check your connection and try again.")
        assertReachable("Yash Sharma")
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
        assertReachable("Ace ID is having trouble right now. Try again in a moment.")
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
        assertReachable("Continue with Ace ID")
        assertReachable("Continue with Ace ID.")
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
        assertReachable("Configuration needed")
        assertReachable("Continue with Ace ID")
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
        assertReachable("Your session ended. Sign in to continue.")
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
        assertReachable("Signed in")
        assertReachable("Added a passkey")
        assertReachable("SECURITY")
        // The screen never implies it is the full record.
        assertReachable(
            "Ace ID removes sensitive metadata from these entries before they reach this device.",
        )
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
        assertReachable("No activity yet")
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
        // The resource uses a curly apostrophe.
        assertReachable("Couldn’t load activity")
        // The body comes from the shared failure copy — the state carries only the kind — so
        // the test asserts the resource's own text rather than a string it slipped into state.
        assertReachable("Ace ID is having trouble right now. Try again in a moment.")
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
        assertReachable("Waiting for Ace ID…")
    }
}
