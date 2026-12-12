package tab.aid.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import tab.aid.app.ui.signin.SignInScreen
import tab.aid.design.AceIdTheme

/**
 * On-device composition test.
 *
 * The JVM suite already renders these screens through Robolectric; this test
 * exists to catch device-only problems (font loading, custom shapes, text
 * measurement) on a real renderer. It is deliberately small: the instrumentation
 * runner is the slowest gate in CI.
 */
@RunWith(JUnit4::class)
class SignInInstrumentedTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun signInRendersWithTheBrandFacesAndShape() {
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
}
