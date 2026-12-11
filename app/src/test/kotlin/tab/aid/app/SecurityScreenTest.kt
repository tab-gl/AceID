package tab.aid.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tab.aid.app.ui.security.SecurityScreen
import tab.aid.app.ui.security.SecurityViewModel
import tab.aid.core.ServiceHealth
import tab.aid.core.ServiceStatus
import tab.aid.core.SessionStatus
import tab.aid.design.AceIdTheme

/**
 * Security screen behaviour around the one action this client can honestly offer
 * for factor management: re-authenticating in the browser.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun useAPhoneSizedWindow() = usePhoneSizedWindow()

    private fun state(status: SessionStatus = SessionStatus.SignedIn(TestAccounts.yash)) =
        SecurityViewModel.UiState(
            loading = false,
            status = status,
            serviceStatus = ServiceStatus(ServiceHealth.Operational, true, true, 0L),
        )

    @Test
    fun aSignedInSessionCanReauthenticate() {
        var reauthenticated = 0
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SecurityScreen(
                    state = state(),
                    issuer = "https://identity.ace-base.cc",
                    onRefresh = {},
                    onOpenIdentityWeb = {},
                    onReauthenticate = { reauthenticated += 1 },
                )
            }
        }
        compose.onNodeWithText("Sign in again").assertIsDisplayed()
        compose.onNodeWithText("Sign in again").performClick()
        assertEquals(1, reauthenticated)
    }

    @Test
    fun whileTheBrowserIsOpenTheActionIsNotOfferedTwice() {
        var reauthenticated = 0
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SecurityScreen(
                    state = state(),
                    issuer = "https://identity.ace-base.cc",
                    onRefresh = {},
                    onOpenIdentityWeb = {},
                    onReauthenticate = { reauthenticated += 1 },
                    reauthenticating = true,
                )
            }
        }
        compose.onNodeWithText("Waiting for Ace ID…").assertIsDisplayed()
        compose.onNodeWithText("Waiting for Ace ID…").performClick()
        assertEquals(0, reauthenticated)
    }

    @Test
    fun signedOutThereIsNothingToReauthenticate() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SecurityScreen(
                    state = state(SessionStatus.SignedOut),
                    issuer = "https://identity.ace-base.cc",
                    onRefresh = {},
                    onOpenIdentityWeb = {},
                    onReauthenticate = {},
                )
            }
        }
        assertTrue(
            compose.onAllNodesWithText("Sign in again").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun factorManagementIsDescribedAsManagedByTheService() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SecurityScreen(
                    state = state(),
                    issuer = "https://identity.ace-base.cc",
                    onRefresh = {},
                    onOpenIdentityWeb = {},
                    onReauthenticate = {},
                )
            }
        }
        compose.onNodeWithText("Manage your Ace ID").assertIsDisplayed()
    }
}
