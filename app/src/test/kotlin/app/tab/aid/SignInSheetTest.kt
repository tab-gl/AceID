package app.tab.aid

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import app.tab.aid.ui.signin.SignInSheetContent

/**
 * The sign-in sheet — the Credential Manager shape: three plain ways to sign in, each a
 * row, offered when the automatic sign-in from the browser's session does not land.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SignInSheetTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theSheetOffersTheThreeWaysAndEachOneCallsBack() {
        var browser = 0
        var code = 0
        var create = 0
        compose.setContent {
            DevTheme {
                SignInSheetContent(
                    onBrowser = { browser += 1 },
                    onCode = { code += 1 },
                    onCreate = { create += 1 },
                    onMore = {},
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithText("Sign in to Ace ID").assertIsDisplayed()
        compose.onNodeWithText("Continue with Ace ID").performClick()
        compose.onNodeWithText("Sign in with a code").performClick()
        compose.onNodeWithText("Create an Ace ID").performClick()

        assertEquals(1, browser)
        assertEquals(1, code)
        assertEquals(1, create)
    }
}
