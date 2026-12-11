package tab.aid.app

import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowDisplay

/**
 * Pins a screen test to a phone-sized window before it composes.
 *
 * Robolectric's default display is 320x470dp. That is smaller than any phone the app
 * supports, and these screens scroll — so content that a user reaches by scrolling was
 * clipped out of the test window and `assertIsDisplayed()` failed on copy that renders
 * correctly on a device. Growing the window is what the test actually needs; adding
 * `assertExists()` instead would stop asserting that the copy is visible at all, and
 * resizing the product's padding to fit a 470dp window would be the tail wagging the dog.
 *
 * 412x915dp is a Pixel-class viewport at a 2x density, so the dp and px numbers agree and a
 * failure here is a real layout problem rather than a scaling artefact.
 *
 * Must run on the main thread (Robolectric's LooperMode.PAUSED marshals the display update
 * through the looper), which is where a JUnit @Before on a Robolectric test already runs.
 */
fun usePhoneSizedWindow() {
    val display = ShadowDisplay.getDefaultDisplay()
    display.setWidth(PHONE_WIDTH_PX)
    display.setHeight(PHONE_HEIGHT_PX)
    display.setDensity(2f)
    ShadowLooper.idleMainLooper()
}

const val PHONE_WIDTH_PX = 824
const val PHONE_HEIGHT_PX = 1830
