package tab.aid.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The gooey half of the motion system: squash, stretch and rubber band.
 *
 * Material 3 Expressive's scheme already springs anything it animates itself. What it does
 * not do is make a *control* react to the finger: a press is a colour change. The two
 * modifiers here add the physical part — a pressed control squashes under the finger and
 * springs back through its rest size when released, and content arriving on a screen rises
 * into place a beat after the one before it.
 *
 * Everything is driven by the same two springs ([AceSprings]) so a button and a card never
 * disagree about how soft the interface is, and everything checks
 * [AceMotion.animationsEnabled]: with animations turned off in the system settings the
 * modifiers do nothing at all.
 */
object AceSprings {

    /**
     * The press spring: under-damped on purpose (damping 0.42), so a release overshoots
     * its rest size and settles — the rubber band. A critically damped spring here reads
     * as a plain scale, which is the thing this is replacing.
     */
    val bouncy: SpringSpec<Float> = spring(dampingRatio = 0.42f, stiffness = 520f)

    /** The arrival spring: a little softer, so a page does not wobble in the hand. */
    val settle: SpringSpec<Float> = spring(dampingRatio = 0.68f, stiffness = 360f)
}

/**
 * Squash on press, spring back on release.
 *
 * [interactionSource] must be the one the control itself uses, otherwise the modifier
 * never sees the press: `Button(interactionSource = …)` and [AceIconButton] already take
 * one. [pressedScale] below 1 squashes uniformly; use [stretch] for a wide, flat squash
 * (the FAB) instead.
 */
@Composable
fun Modifier.aceSquash(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.95f,
    stretch: Boolean = false,
): Modifier {
    if (!AceMotion.animationsEnabled()) return this
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = AceSprings.bouncy,
        label = "aceSquash",
    )
    return graphicsLayer {
        // A stretch keeps the area roughly constant: the control flattens under the
        // finger (wider, shorter) and pops back tall, which is squash-and-stretch in the
        // animation-principle sense rather than a plain shrink.
        if (stretch) {
            scaleX = scale
            scaleY = 1f + (1f - scale) * 0.6f
        } else {
            scaleX = scale
            scaleY = scale
        }
    }
}

/**
 * Rise into place, a beat after the item before it.
 *
 * [index] is the item's position in its group; each one waits 40 ms longer than the last,
 * so a card stack assembles instead of appearing all at once. The offset is short (20dp)
 * and the scale starts at 0.94, so the movement is a settle rather than a slide.
 */
@Composable
fun Modifier.aceStagger(index: Int = 0): Modifier {
    if (!AceMotion.animationsEnabled()) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (index > 0) delay(index * 40L)
        progress.animateTo(1f, AceSprings.settle)
    }
    return graphicsLayer {
        val value = progress.value
        alpha = value.coerceIn(0f, 1f)
        translationY = (1f - value) * 20.dp.toPx()
        val scale = 0.94f + 0.06f * value
        scaleX = scale
        scaleY = scale
    }
}
