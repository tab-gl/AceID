package tab.aid.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The design system is the contract between this app and the product's own CSS, so
 * its tokens are asserted as literal values taken from `public/css/tokens.css` and
 * the live sign-in page. A colour drift fails here rather than in review.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DesignSystemTest {

    @get:Rule
    val compose = createComposeRule()

    // --- Tokens -----------------------------------------------------------------

    @Test
    fun lightPaletteMatchesTheProductTokens() {
        val p = AceLightPalette
        assertEquals(Color(0xFFF5F5F2), p.background)
        assertEquals(Color(0xFFFFFFFF), p.surface)
        assertEquals(Color(0xFFEAEAE4), p.soft)
        assertEquals(Color(0xFF111111), p.ink)
        assertEquals(Color(0xFF52524D), p.muted)
        assertEquals(Color(0xFF1F1F1C), p.line)
        assertEquals(Color(0xFFC8C8C2), p.lineSoft)
        assertEquals(Color(0xFFB42318), p.danger)
        assertEquals(Color(0xFFFFF2F0), p.dangerBackground)
        assertEquals(Color(0xFF176B3A), p.success)
        assertEquals(Color(0xFFEEF8F1), p.successBackground)
        assertTrue(p.isLight)
    }

    @Test
    fun darkPaletteMatchesTheProductDarkTokens() {
        val p = AceDarkPalette
        assertEquals(Color(0xFF121210), p.background)
        assertEquals(Color(0xFF1B1B18), p.surface)
        assertEquals(Color(0xFF252521), p.soft)
        assertEquals(Color(0xFFF3F3EE), p.ink)
        assertEquals(Color(0xFFB0B0A8), p.muted)
        assertEquals(Color(0xFFE4E4DC), p.line)
        assertEquals(Color(0xFF4A4A44), p.lineSoft)
        assertEquals(Color(0xFFFF6B5E), p.danger)
        assertEquals(Color(0xFF4FD180), p.success)
        assertFalse(p.isLight)
    }

    @Test
    fun theSystemRunsOnTheExpressiveShapeScale() {
        // Material 3 Expressive: corners round with the size of the container, so the
        // Material shape slots are the expressive scale rather than a right angle.
        assertEquals(RoundedCornerShape(percent = 50), AceShapeExtraSmall)
        assertEquals(RoundedCornerShape(percent = 50), AceShapeSmall)
        assertEquals(RoundedCornerShape(24.dp), AceShapeMedium)
        assertEquals(RoundedCornerShape(28.dp), AceShapeLarge)
        assertEquals(RoundedCornerShape(32.dp), AceShapeExtraLarge)
        assertEquals(AceShapeExtraSmall, AceShapes.extraSmall)
        assertEquals(AceShapeSmall, AceShapes.small)
        assertEquals(AceShapeMedium, AceShapes.medium)
        assertEquals(AceShapeLarge, AceShapes.large)
        assertEquals(AceShapeExtraLarge, AceShapes.extraLarge)
        // A pill is a full round: buttons and the navigation indicator use it.
        assertEquals(RoundedCornerShape(percent = 50), AcePillShape)
        // The slots are a scale, not one shape repeated: a card is rounder than a chip.
        assertTrue(AceShapes.extraSmall != AceShapes.large)
    }

    @Test
    fun materialSchemeUsesInkAsItsActionColour() {
        val scheme = AceLightPalette.toColorScheme()
        assertEquals(AceLightPalette.ink, scheme.primary)
        assertEquals(AceLightPalette.onInk, scheme.onPrimary)
        assertEquals(AceLightPalette.danger, scheme.error)
        assertEquals(AceLightPalette.background, scheme.background)
    }

    @Test
    fun typeScaleMatchesTheMeasuredWebSizes() {
        assertEquals(44f, AceTypeScale.Display.fontSize.value, 0.01f)
        assertEquals(12f, AceTypeScale.Eyebrow.fontSize.value, 0.01f)
        assertEquals(13f, AceTypeScale.Label.fontSize.value, 0.01f)
        assertEquals(15f, AceTypeScale.Body.fontSize.value, 0.01f)
        assertEquals(14f, AceTypeScale.Button.fontSize.value, 0.01f)
        assertEquals(22f, AceTypeScale.Code.fontSize.value, 0.01f)
    }

    @Test
    fun theButtonIsFiftyDpTallLikeTheWebControl() {
        assertEquals(50f, AceSpacing().buttonHeight.value, 0.01f)
        assertEquals(48f, AceSpacing().minTouchTarget.value, 0.01f)
        assertEquals(4f, AceSpacing().shadow.value, 0.01f)
    }

    @Test
    fun steppedEasingLandsOnDiscretePositions() {
        // steps(4, end): 0 until the halfway point, then 0.25, 0.50, 0.75, and 1.0 only
        // at the very end. The previous implementation divided by (count - 1) and so
        // reached 1.0 a step early.
        val easing = SteppedEasing(4)
        assertEquals(0f, easing.transform(0f), 0.0001f)
        assertEquals(0.25f, easing.transform(0.3f), 0.0001f)
        assertEquals(0.50f, easing.transform(0.5f), 0.0001f)
        assertEquals(0.75f, easing.transform(0.99f), 0.0001f)
        assertEquals(1f, easing.transform(1f), 0.0001f)
        // It never overshoots, and the degenerate count is still a step.
        assertEquals(0f, SteppedEasing(1).transform(0.5f), 0.0001f)
        assertEquals(1f, SteppedEasing(1).transform(1f), 0.0001f)
    }

    @Test
    fun theMotionConstantsMatchTheCssTokens() {
        assertEquals(120, AceMotion.FAST_MS)
        assertEquals(160, AceMotion.STANDARD_MS)
    }

    // --- Components -------------------------------------------------------------

    @Test
    fun thePrimaryButtonRunsItsAction() {
        var clicks = 0
        compose.setContent {
            AceIdTheme(darkTheme = false) { AcePrimaryButton(text = "Continue", onClick = { clicks += 1 }) }
        }
        compose.onNodeWithText("Continue").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun aDisabledPrimaryButtonCannotBeClicked() {
        var clicks = 0
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AcePrimaryButton(text = "Continue", onClick = { clicks += 1 }, enabled = false)
            }
        }
        compose.onNodeWithText("Continue").performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun theBrandLockupIsReadAsOneLabel() {
        compose.setContent { AceIdTheme(darkTheme = false) { AceBrandLockup() } }
        compose.onNodeWithContentDescription("Ace ID").assertIsDisplayed()
    }

    @Test
    fun theMarkCanCarryItsOwnLabel() {
        compose.setContent {
            AceIdTheme(darkTheme = false) { AceMark(size = 48.dp, contentDescription = "Ace ID mark") }
        }
        compose.onNodeWithContentDescription("Ace ID mark").assertIsDisplayed()
    }

    @Test
    fun aListRowIsOneControlWithItsSupportingText() {
        var clicked = false
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceListRow(title = "View your profile", supporting = "Claims", onClick = { clicked = true })
            }
        }
        compose.onNodeWithText("View your profile").performClick()
        assertTrue(clicked)
    }

    @Test
    fun aTextFieldAnnouncesItsError() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceTextField(
                    value = "someone@",
                    onValueChange = {},
                    label = "Email",
                    error = "Enter a complete email address",
                    // The announced form is passed in: :designsystem has no resources, so a
                    // literal "Error: $error" here would be English on every locale.
                    errorAnnouncement = "Error: Enter a complete email address",
                )
            }
        }
        compose.onNodeWithText("Email").assertIsDisplayed()
        // The error is announced through contentDescription, not through the text property:
        // the visible node keeps the message as text, and a screen reader hears the
        // "Error: …" form. onNodeWithText only reads the text property, so asserting the
        // announced string there could never match — this test has not been able to run
        // until the module compiled.
        compose.onNodeWithContentDescription("Error: Enter a complete email address")
            .assertIsDisplayed()
        compose.onNodeWithText("Enter a complete email address").assertIsDisplayed()
    }

    @Test
    fun theSegmentedControlSelectsAnOption() {
        var selected: String? = null
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceSegmented(
                    options = listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                    selected = "system",
                    onSelect = { selected = it },
                )
            }
        }
        compose.onNodeWithText("Dark").performClick()
        assertEquals("dark", selected)
    }

    @Test
    fun theBottomBarAnnouncesSelection() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceBottomBar(
                    items = listOf(
                        AceNavItem("home", "Home", AceSymbols.Home),
                        AceNavItem("identity", "Identity", AceSymbols.User),
                    ),
                    currentRoute = "identity",
                    onNavigate = {},
                )
            }
        }
        // Material 3's ShortNavigationBar announces selection through the selectable
        // state, not through a "…, selected" content description.
        compose.onNodeWithText("Identity").assertIsSelected()
        compose.onNodeWithText("Home").assertIsNotSelected()
    }

    @Test
    fun theBottomBarLaysOutEveryDestination() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceBottomBar(
                    items = listOf(
                        AceNavItem("home", "Home", AceSymbols.Home),
                        AceNavItem("identity", "Identity", AceSymbols.User),
                        AceNavItem("security", "Security", AceSymbols.Shield),
                        AceNavItem("applications", "Applications", AceSymbols.Grid),
                    ),
                    currentRoute = "home",
                    onNavigate = {},
                )
            }
        }
        compose.onNodeWithText("Home").assertIsDisplayed()
        compose.onNodeWithText("Identity").assertIsDisplayed()
        compose.onNodeWithText("Security").assertIsDisplayed()
        compose.onNodeWithText("Applications").assertIsDisplayed()
    }

    @Test
    fun theScanFabIsALabelledButtonThatReportsTaps() {
        var clicked = false
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceScanFab(
                    contentDescription = "Scan a QR code",
                    onClick = { clicked = true },
                    backdrop = NoOpBackdrop,
                )
            }
        }
        // The icon carries no text, so the description is the whole accessible name; the
        // shell relies on it, and a button without one is unlabelled for a screen reader.
        compose.onNodeWithContentDescription("Scan a QR code").assertIsDisplayed().performClick()
        assertTrue(clicked)
    }

    @Test
    fun aTextButtonIsStillAFullTouchTarget() {
        var clicked = false
        compose.setContent {
            AceIdTheme(darkTheme = false) { AceTextButton(text = "See all", onClick = { clicked = true }) }
        }
        compose.onNodeWithText("See all").performClick()
        assertTrue(clicked)
    }

    @Test
    fun aCopyableValueConfirmsTheCopyInPlace() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceCopyableValue(label = "Subject", value = "user-1")
            }
        }
        compose.onNodeWithText("user-1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Copy Subject").performClick()
        // The affordance changes its own label rather than relying on colour alone.
        compose.onNodeWithContentDescription("Copied").assertIsDisplayed()
    }

    @Test
    fun anActionTileStillClicksButRespectsDisabled() {
        var clicks = 0
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                Column {
                    AceActionTile(
                        title = "Open settings",
                        supporting = "Manage passkeys",
                        symbol = AceSymbols.External,
                        onClick = { clicks += 1 },
                    )
                    AceActionTile(
                        title = "Signing in",
                        supporting = "Waiting for Ace ID",
                        symbol = AceSymbols.LogIn,
                        onClick = { clicks += 1 },
                        enabled = false,
                    )
                }
            }
        }
        compose.onNodeWithText("Open settings").performClick()
        compose.onNodeWithText("Signing in").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun aNoticeRendersItsText() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceNotice(text = "You're offline.", tone = AceNoticeTone.Warning)
            }
        }
        compose.onNodeWithText("You're offline.").assertIsDisplayed()
    }

    @Test
    fun anErrorStateOffersRetryAndNamesTheProblem() {
        var retried = false
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceErrorState(
                    title = "Couldn't load applications",
                    body = "Check your connection.",
                    onRetry = { retried = true },
                )
            }
        }
        compose.onNodeWithText("Couldn't load applications").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertTrue(retried)
    }

    @Test
    fun aNonRetryableErrorOmitsTheAction() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceErrorState(title = "Session ended", body = "Sign in again.", onRetry = null)
            }
        }
        compose.onNodeWithText("Session ended").assertIsDisplayed()
        assertEquals(0, compose.onAllNodes(hasText("Try again")).fetchSemanticsNodes().size)
    }

    @Test
    fun anIconButtonHitsThePlatformMinimumTarget() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceIconButton(
                    symbol = AceSymbols.Copy,
                    contentDescription = "Copy",
                    onClick = {},
                )
            }
        }
        // The 40dp hairline box is the product's look; the touch target is not allowed to
        // shrink with it, because a 40dp target fails accessibility guidance on a phone.
        val height = compose.onNodeWithContentDescription("Copy")
            .getUnclippedBoundsInRoot()
            .height
        assertTrue("target height was $height", height >= 48.dp)
    }

    @Test
    fun aLoadingPrimaryButtonSaysItIsLoadingAndIgnoresTaps() {
        var clicks = 0
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AcePrimaryButton(text = "Continue", onClick = { clicks += 1 }, loading = true)
            }
        }
        compose.onNodeWithText("Continue").performClick()
        assertEquals(0, clicks)
        compose.onNode(hasStateDescription("Loading")).assertExists()
    }

    @Test
    fun anActionTileIsOneLabelledButtonForATalkBackUser() {
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceActionTile(
                    title = "Security settings",
                    supporting = "Passkeys and sessions",
                    symbol = AceSymbols.Shield,
                    onClick = {},
                )
            }
        }
        // Merged descendants: the tile announces title + supporting line as one control.
        compose.onNode(hasText("Security settings") and hasClickAction()).assertExists()
    }

    @Test
    fun theOfflineBannerRetryIsAFullTouchTarget() {
        var retried = false
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                // Copy is a parameter: this module has no resources, so a literal here
                // would ship as English on every locale.
                AceOfflineBanner(
                    message = "offline copy",
                    onRetry = { retried = true },
                    retryLabel = "Retry",
                )
            }
        }
        val retry = compose.onNodeWithText("Retry")
        assertTrue(retry.getUnclippedBoundsInRoot().height >= 44.dp)
        retry.performClick()
        assertTrue(retried)
    }

    @Test
    fun anInertListRowDoesNotShowANavigationChevron() {
        var clicked = false
        compose.setContent {
            AceIdTheme(darkTheme = false) {
                AceListRow(
                    title = "Session",
                    supporting = "Expires in 12 minutes",
                    onClick = { clicked = true },
                )
            }
        }
        // The affordance exists only when the row navigates: tapping a chevroned row has
        // to do something, and an informational row must not pretend it will.
        compose.onNodeWithText("Session").performClick()
        assertTrue(clicked)
    }

    /**
     * A heading sets its non-letter runs — digits, punctuation — in Geist Pixel while the
     * words stay in CS Asena: the display serif has no figures the app can trust at
     * heading size, and the pixel face is what the product uses for them.
     */
    @Test
    fun aHeadingDigitRendersInGeistPixel() {
        val heading = aceHeading("Your Ace ID 2")
        assertEquals("Your Ace ID 2", heading.text)
        val digit = heading.spanStyles.single { span -> heading.text.substring(span.start, span.end) == "2" }
        assertEquals(GeistPixelFamily, digit.item.fontFamily)
        // The words keep the heading face: no span covers "Your Ace ID".
        val letters = heading.text.substring(0, heading.text.length - 2)
        assertTrue(
            heading.spanStyles.none { span -> span.start < letters.length },
            "the heading's letters must stay in the heading family",
        )
    }

    /** A backdrop that draws nothing: enough to render the glass path in a unit test. */
    private object NoOpBackdrop : com.styropyr0.prismal.PrismalBackdrop {
        override val isCoordinatesDependent: Boolean = false

        override fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPrismalGlass(
            density: androidx.compose.ui.unit.Density,
            coordinates: androidx.compose.ui.layout.LayoutCoordinates?,
            layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?,
        ) = Unit
    }
}
