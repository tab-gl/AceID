package tab.aid.design

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember

/**
 * Ace ID motion.
 *
 * The theme runs on Material 3 Expressive's motion scheme (`MotionScheme.expressive()`):
 * springs that overshoot slightly when something moves on screen (a sheet, a selected
 * indicator) and gentler effects curves for colour and fade. Components read it
 * themselves; [spatial] and [effects] expose the same specs to hand-written motion so a
 * custom animation does not fall back to a plain tween.
 *
 * The product's stepped tokens (`--ace-fast: .12s steps(3, end)`) are kept for the
 * things that should still land in discrete steps — the reduced-motion path and the
 * stepped easing the web app uses — and the animator duration scale still wins: if the
 * user turned animations off, [animationsEnabled] is false and nothing animates.
 */
object AceMotion {

    /** `.12s steps(3, end)`. */
    const val FAST_MS: Int = 120

    /** `.16s steps(4, end)`. */
    const val STANDARD_MS: Int = 160

    /**
     * Material 3 Expressive's default spatial spec: movement that changes shape or
     * position (the bouncy one).
     */
    @Composable
    @ReadOnlyComposable
    fun <T> spatial(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.defaultSpatialSpec()

    /**
     * Material 3 Expressive's default effects spec: fades, colour and elevation changes,
     * which should not overshoot.
     */
    @Composable
    @ReadOnlyComposable
    fun <T> effects(): FiniteAnimationSpec<T> = MaterialTheme.motionScheme.defaultEffectsSpec()

    /** The full scheme, for a caller that needs the fast or slow variants too. */
    @Composable
    @ReadOnlyComposable
    fun scheme(): MotionScheme = MaterialTheme.motionScheme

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
