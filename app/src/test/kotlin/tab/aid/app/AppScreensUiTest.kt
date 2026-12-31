package tab.aid.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tab.aid.app.ui.applications.ApplicationsScreen
import tab.aid.app.ui.applications.ApplicationsViewModel
import tab.aid.app.ui.identity.IdentityScreen
import tab.aid.app.ui.identity.IdentityViewModel
import tab.aid.app.ui.security.SecurityScreen
import tab.aid.app.ui.security.SecurityViewModel
import tab.aid.app.ui.settings.SettingsScreen
import tab.aid.core.AppPreferences
import tab.aid.core.AceIdConfig
import tab.aid.core.AccountDevice
import tab.aid.core.ServiceHealth
import tab.aid.core.ServiceStatus
import tab.aid.core.SessionStatus
import tab.aid.core.ThemeChoice
import tab.aid.design.AceIdTheme

/** Smoke-tests every signed-in destination with populated, real-shaped state. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class AppScreensUiTest {

    @get:Rule
    val compose = createComposeRule()

    private fun assertReachable(text: String, substring: Boolean = false, index: Int = 0) {
        val node = compose.onAllNodesWithText(text, substring = substring)[index]
        runCatching { node.performScrollTo() }
        node.assertIsDisplayed()
    }

    @Test
    fun identityRendersTheProfileAndClaimRows() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                IdentityScreen(
                    state = IdentityViewModel.UiState(
                        loading = false,
                        account = TestAccounts.yash,
                        emailVerified = true,
                    ),
                    onRefresh = {},
                )
            }
        }

        assertReachable("Your profile")
        // The display name appears in both the profile header and the claim list.
        assertReachable("Yash Sharma", index = 0)
        assertReachable("Yash Sharma", index = 1)
        assertReachable("yash@example.test")
        assertReachable("ACCOUNT ID")
        assertReachable("user-1")
        assertReachable("MORE DETAILS")
        compose.onNodeWithContentDescription("Copy Account ID").performClick()
        compose.onNodeWithContentDescription("Copied").assertIsDisplayed()
    }

    @Test
    fun connectedAppsRendersGrantDetailsAndRefreshControl() {
        var refreshes = 0
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                ApplicationsScreen(
                    state = ApplicationsViewModel.UiState(
                        loading = false,
                        applications = TestAccounts.applications,
                    ),
                    onQueryChange = {},
                    onRefresh = { refreshes += 1 },
                )
            }
        }

        assertReachable("Connected apps")
        assertReachable("Northstar")
        assertReachable("northstar-client")
        assertReachable("grant-1")
        assertReachable("OPENID")
        assertReachable("NO EXTRA ACCESS")
        assertReachable("APP ID")
        assertReachable("ACCESS ID")
        assertReachable("Refresh")
        compose.onNodeWithText("Refresh").performClick()
        assertEquals(1, refreshes)
    }

    @Test
    fun securityRendersSessionHealthAndDeviceRecords() {
        var refreshes = 0
        var reauthentications = 0
        var manageActions = 0
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SecurityScreen(
                    state = SecurityViewModel.UiState(
                        loading = false,
                        status = SessionStatus.SignedIn(TestAccounts.yash),
                        serviceStatus = ServiceStatus(ServiceHealth.Operational, true, true, 0L),
                        emailVerified = true,
                        email = TestAccounts.yash.email,
                        devices = TestAccounts.devices,
                    ),
                    issuer = "https://identity.ace-base.cc",
                    onRefresh = { refreshes += 1 },
                    onOpenIdentityWeb = { manageActions += 1 },
                    onReauthenticate = { reauthentications += 1 },
                    lastSeenAgeMinutes = { if (it == null) null else 30L },
                )
            }
        }

        assertReachable("Your sign-in")
        assertReachable("You’re signed in")
        assertReachable("ACE ID ADDRESS")
        assertReachable("EMAIL")
        assertReachable("EMAIL CONFIRMED")
        assertReachable("ALL GOOD")
        assertReachable("ACE ID STATUS")
        assertReachable("Running")
        assertReachable("Taking requests")
        assertReachable("Overall")
        assertReachable("WHERE YOU’RE SIGNED IN")
        assertReachable("Pixel 9")
        assertReachable("THIS DEVICE")
        assertReachable("Trusted", substring = true)
        assertReachable("Access revoked", substring = true)
        assertReachable("Unnamed device")
        assertReachable("Check again")
        assertReachable("Sign in again")
        assertReachable("CHANGED ON THE ACE ID WEBSITE")
        assertReachable("Open your Ace ID")

        compose.onNodeWithText("Check again").performClick()
        compose.onNodeWithText("Sign in again").performScrollTo().performClick()
        compose.onNodeWithText("Open your Ace ID").performScrollTo().performClick()
        assertEquals(1, refreshes)
        assertEquals(1, reauthentications)
        assertEquals(1, manageActions)
    }

    @Test
    fun securityDistinguishesUnavailableFromAnEmptyDeviceList() {
        val devices = mutableStateOf<List<AccountDevice>?>(null)
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SecurityScreen(
                    state = SecurityViewModel.UiState(loading = false, devices = devices.value),
                    issuer = "https://identity.ace-base.cc",
                    onRefresh = {},
                    onOpenIdentityWeb = {},
                    onReauthenticate = {},
                )
            }
        }

        assertReachable("Couldn’t load your devices right now.")
        compose.runOnIdle { devices.value = emptyList() }
        assertReachable("No devices yet.")
    }

    @Test
    fun settingsLoadsEverySectionAndDispatchesItsActions() {
        val actions = mutableListOf<String>()
        var selectedTheme: ThemeChoice? = null
        var haptics: Boolean? = null
        var biometricLock: Boolean? = null
        val config = AceIdConfig(
            issuer = "https://identity.ace-base.cc",
            clientId = "test-public-client",
            redirectUri = "tab.aid.app.debug:/oauth/callback",
            scopes = "openid profile email",
        )

        compose.setContent {
            AceIdTheme(darkTheme = false) {
                SettingsScreen(
                    onBack = { actions += "back" },
                    preferences = AppPreferences(),
                    config = config,
                    biometricAvailable = true,
                    onSetTheme = { selectedTheme = it },
                    onSetHaptics = { haptics = it },
                    onSetBiometricLock = { biometricLock = it },
                    onSignOut = { actions += "signOut" },
                    onOpenPrivacy = { actions += "privacy" },
                    onOpenTerms = { actions += "terms" },
                    onOpenIdentityWeb = { actions += "manage" },
                    onOpenDeleteId = { actions += "delete" },
                )
            }
        }

        assertReachable("This device")
        assertReachable("APPEARANCE")
        assertReachable("BEHAVIOUR")
        assertReachable("APP DETAILS")
        assertReachable("SESSION")
        assertReachable("ABOUT")
        assertReachable("Haptic feedback")
        assertReachable("Unlock with biometrics")
        assertReachable("test-public-client")
        assertReachable("https://identity.ace-base.cc")
        assertReachable("tab.aid.app.debug:/oauth/callback")
        assertReachable("Sign out of this device")
        assertReachable("Privacy policy")
        assertReachable("Terms of service")
        assertReachable("Manage your Ace ID")
        assertReachable("Delete my Ace ID")

        compose.onNodeWithText("Dark").performScrollTo().performClick()
        compose.onNodeWithText("Haptic feedback").performScrollTo().performClick()
        compose.onNodeWithText("Unlock with biometrics").performScrollTo().performClick()
        compose.onNodeWithText("Sign out of this device").performScrollTo().performClick()
        compose.onNodeWithText("Privacy policy").performScrollTo().performClick()
        compose.onNodeWithText("Terms of service").performScrollTo().performClick()
        compose.onNodeWithText("Manage your Ace ID").performScrollTo().performClick()
        compose.onNodeWithText("Delete my Ace ID").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Back").performScrollTo().performClick()

        assertEquals(ThemeChoice.Dark, selectedTheme)
        assertEquals(false, haptics)
        assertEquals(true, biometricLock)
        assertEquals(listOf("signOut", "privacy", "terms", "manage", "delete", "back"), actions)
    }
}
