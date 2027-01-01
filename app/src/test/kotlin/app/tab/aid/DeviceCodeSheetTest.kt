package app.tab.aid

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import app.tab.aid.ui.signin.DeviceCodeSheetContent
import app.tab.aid.ui.signin.DeviceCodeViewModel
import tab.aid.core.DeviceAuthorization

/**
 * The "sign in with a code" sheet body: the three things a person needs while the
 * code waits — the code itself, how long it lives, and the copy button.
 *
 * The body is rendered without its modal container (DeviceCodeSheetContent), so the
 * test runs on the JVM under Robolectric like the other screen tests.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class DeviceCodeSheetTest {

    @get:Rule
    val compose = createComposeRule()

    private val authorization = DeviceAuthorization(
        userCode = "ABCD1234",
        formattedUserCode = "ABCD-1234",
        verificationUri = "https://identity.ace-base.cc/device",
        verificationUriComplete = "https://identity.ace-base.cc/device?user_code=ABCD-1234",
        expiresAtEpochSeconds = 1_800_000_000L,
        intervalSeconds = 5,
    )

    private fun waitingState(remainingSeconds: Long) = DeviceCodeViewModel.UiState(
        authorization = authorization,
        remainingSeconds = remainingSeconds,
    )

    @Test
    fun theCodeIsGroupedWithItsCountdownAndACopyButton() {
        var copies = 0
        compose.setContent {
            DevTheme {
                DeviceCodeSheetContent(
                    state = waitingState(remainingSeconds = 125),
                    onCopy = { copies += 1 },
                    onOpenBrowser = {},
                    onNewCode = {},
                    onCancel = {},
                )
            }
        }

        compose.onNodeWithText("ABCD-1234").assertIsDisplayed()
        // 125 seconds is 2:05 — the countdown reads m:ss.
        compose.onNodeWithText("2:05", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Copy code").performClick()
        assertEquals(1, copies)
    }

    @Test
    fun anExpiredCodeOffersANewOne() {
        compose.setContent {
            DevTheme {
                DeviceCodeSheetContent(
                    state = waitingState(remainingSeconds = 0),
                    onCopy = {},
                    onOpenBrowser = {},
                    onNewCode = {},
                    onCancel = {},
                )
            }
        }

        compose.onNodeWithText("Get a new code").assertIsDisplayed()
        compose.onNodeWithText("ABCD-1234").assertDoesNotExist()
    }
}
