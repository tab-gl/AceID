package tab.aid.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tab.aid.design.AceSymbols
import tab.aid.design.R as DesignR

/**
 * Runtime inflation checks for packaged brand assets, not just file-presence checks.
 *
 * Robolectric's legacy vector drawable shadow does not render paths. Native graphics is required
 * here so these pixel assertions exercise the same vector rendering path Android uses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AssetLoadTest {

    private fun themedContext(): Context = ContextThemeWrapper(
        ApplicationProvider.getApplicationContext(),
        R.style.Theme_AceId,
    )

    @Test
    fun everyIconAndBrandMarkInflatesAndDrawsVisiblePixels() {
        val context = themedContext()
        assertCurrentColor(context, 0xFF111111.toInt())
        assertAllSymbolsDraw(context)
    }

    @Test
    @Config(sdk = [34], qualifiers = "night")
    fun everyIconAndBrandMarkAlsoDrawsWithTheNightThemeFallback() {
        val context = themedContext()
        assertCurrentColor(context, 0xFFF3F3EE.toInt())
        assertAllSymbolsDraw(context)
    }

    private fun assertCurrentColor(context: Context, expected: Int) {
        val value = TypedValue()
        assertTrue("Theme does not resolve currentColor", context.theme.resolveAttribute(DesignR.attr.currentColor, value, true))
        assertEquals(expected, value.data)
    }

    private fun assertAllSymbolsDraw(context: Context) {
        AceSymbols.values().forEach { symbol ->
            val drawable = context.getDrawable(symbol.icon)
            assertNotNull("${symbol.name} has no drawable", drawable)
            assertVisiblePixels(requireNotNull(drawable), symbol.name)
        }
        val mark = context.getDrawable(DesignR.drawable.ic_ace_mark)
        assertNotNull("Ace ID brand mark has no drawable", mark)
        assertVisiblePixels(requireNotNull(mark), "Ace ID brand mark")
    }

    @Test
    fun launcherForegroundAndAdaptiveIconsInflateAndDraw() {
        val context = themedContext()
        listOf(
            "launcher foreground" to R.drawable.ic_launcher_foreground,
            "launcher icon" to R.mipmap.ic_launcher,
            "round launcher icon" to R.mipmap.ic_launcher_round,
        ).forEach { (label, resourceId) ->
            val drawable = context.getDrawable(resourceId)
            assertNotNull("$label has no drawable", drawable)
            assertVisiblePixels(requireNotNull(drawable), label)
        }
    }

    @Test
    fun everyBundledTypefaceLoadsThroughAndroidResources() {
        val context = themedContext()
        val fonts = listOf(
            DesignR.font.figtree_regular,
            DesignR.font.figtree_medium,
            DesignR.font.figtree_semibold,
            DesignR.font.figtree_bold,
            DesignR.font.figtree_extrabold,
            DesignR.font.instrument_serif_regular,
            DesignR.font.instrument_serif_italic,
        )

        fonts.forEach { resourceId ->
            assertNotNull("Font resource $resourceId did not load", context.resources.getFont(resourceId))
        }
    }

    private fun assertVisiblePixels(drawable: Drawable, label: String) {
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, bitmap.width, bitmap.height)
        drawable.draw(canvas)

        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertTrue("$label inflated but rendered fully transparent", pixels.any { android.graphics.Color.alpha(it) > 0 })
        bitmap.recycle()
    }
}
