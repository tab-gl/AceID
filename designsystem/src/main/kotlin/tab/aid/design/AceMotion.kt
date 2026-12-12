package tab.aid.design

import androidx.compose.animation.core.Easing
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Ace ID motion.
 *
 * The product's tokens are deliberately abrupt: `--ace-fast: .12s steps(3, end)` and
 * `--ace-standard: .16s steps(4, end)`. Motion lands in discrete steps, like the
 * pixel shadows and square corners, so a smooth Material easing would read as a
 * different product.
 *
 * Two rules are enforced here instead of at each call site:
 *  - stepped easing is the default anywhere motion is decorative, and
 *  - if the platform's animator duration scale is 0 (the user turned animations
 *    off), nothing animates. Android exposes that as
 *    [Settings.Global.ANIMATOR_DURATION_SCALE].
 */
object AceMotion {

    /** `.12s steps(3, end)`. */
    const val FAST_MS: Int = 120

    /** `.16s steps(4, end)`. */
    const val STANDARD_MS: Int = 160

    /** Returns true when the platform will actually run animations. */
    @Composable
    fun animationsEnabled(): Boolean {
        val context = LocalContext.current
        return remember(context) {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }
    }
}

/**
 * CSS `steps(count, end)`.
 *
 * Output is `floor(fraction * count) / count`, reaching 1 only at the end of the
 * interval — that is what `jump-end` means, and what makes a stepped rotation read as
 * eight discrete positions rather than sliding into place early.
 */
class SteppedEasing(private val count: Int) : Easing {
    override fun transform(fraction: Float): Float {
        if (count <= 1) return if (fraction >= 1f) 1f else 0f
        val clamped = fraction.coerceIn(0f, 1f)
        val stepped = kotlin.math.floor(clamped * count) / count
        return stepped.coerceIn(0f, 1f)
    }
}
