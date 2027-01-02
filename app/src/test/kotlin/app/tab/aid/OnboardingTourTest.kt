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
import app.tab.aid.ui.onboarding.OnboardingStep
import app.tab.aid.ui.onboarding.OnboardingTour

/**
 * The welcome tour: the web tour's four steps, swipeable, with Next and Back, and Skip
 * that ends it at once. The steps are passed in so the test does not depend on the
 * translated copy.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class OnboardingTourTest {

    @get:Rule
    val compose = createComposeRule()

    private val steps = listOf(
        OnboardingStep("Welcome · 1 of 4", "Welcome to Ace ID", "Body one", listOf("One")),
        OnboardingStep("Protect · 2 of 4", "Protect your Ace ID", "Body two", listOf("Two")),
    )

    @Test
    fun nextMovesToTheSecondStepAndSkipEndsTheTour() {
        var done = 0
        compose.setContent {
            DevTheme {
                OnboardingTour(onDone = { done += 1 }, steps = steps)
            }
        }

        compose.onNodeWithText("Welcome to Ace ID").assertIsDisplayed()
        compose.onNodeWithText("Next").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Protect your Ace ID").assertIsDisplayed()
        compose.onNodeWithText("Get started").assertIsDisplayed()
        compose.onNodeWithText("Get started").performClick()
        compose.waitForIdle()
        assertEquals(1, done)

        compose.onNodeWithText("Skip").performClick()
        compose.waitForIdle()
        assertEquals(2, done)
    }
}
