package tab.aid.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * Liquid glass, from Kyant0/AndroidLiquidGlass (`io.github.kyant0:backdrop`).
 *
 * A glass surface is not a translucent colour: it redraws what is behind it through a
 * blur, bends the edge with a lens, and catches a specular rim. That needs a *source*
 * — a recording of the content underneath — which is why the app is wired in two
 * halves:
 *
 *  1. [rememberAceGlassBackdrop] + [Modifier.aceGlassSource] on the scrolling content,
 *     which records it into a layer;
 *  2. [AceGlassSurface] on whatever floats above that content, which draws the layer
 *     back through the effects, clipped to its own shape.
 *
 * Only surfaces that actually float over content are glass: the navigation bar and the
 * Settings affordance. A card that sits on the page background has nothing behind it
 * to refract, so it stays an ordinary paper surface.
 *
 * The effects degrade safely: `lens` needs a runtime shader (API 33+), `blur` needs
 * RenderEffect (API 31+), and the library skips each one where it is unavailable, so
 * older devices get the tinted translucent surface and nothing crashes.
 */
@Composable
fun rememberAceGlassBackdrop(): LayerBackdrop = rememberLayerBackdrop()

/** Marks [this] as the content the glass surfaces above it refract. */
fun Modifier.aceGlassSource(backdrop: LayerBackdrop): Modifier = layerBackdrop(backdrop)

/**
 * The glass recipe: lift the colours, soften them, then bend the edge.
 *
 * A top-level value, not an inline lambda, so every glass surface runs the same recipe
 * and none of them allocates a new effects block per recomposition.
 */
private val AceGlassEffects: BackdropEffectScope.() -> Unit = {
    // Lifts the colours behind the glass before the blur softens them, which is what
    // keeps a monochrome surface from going grey.
    vibrancy()
    blur(6.dp.toPx())
    // The refraction band at the edge: 18dp deep, bending content by 32dp — the wider
    // band is what makes the rim read as glass over a mostly paper-coloured page.
    lens(18.dp.toPx(), 32.dp.toPx())
}

/**
 * A floating glass surface.
 *
 * [backdrop] is the recording made by the content behind this surface — see
 * [rememberAceGlassBackdrop]. [shape] is the glass outline; the content is clipped to
 * it by the backdrop modifier, so callers do not clip again.
 *
 * Every parameter of `drawBackdrop` is compared by identity when the modifier is
 * updated, so the shape, highlight, shadow and surface lambdas are remembered: a
 * recomposition of the screen must not re-apply the effect to a surface that did not
 * change.
 */
@Composable
fun AceGlassSurface(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = AcePillShape,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = AceTheme.palette
    val outline: () -> Shape = remember(shape) { { shape } }
    val highlight: () -> Highlight? = remember(palette) {
        { Highlight(width = 1.5.dp, alpha = if (palette.isLight) 0.9f else 0.5f) }
    }
    val shadow: () -> Shadow? = remember(palette) {
        {
            Shadow(
                radius = 20.dp,
                color = palette.ink.copy(alpha = if (palette.isLight) 0.16f else 0.5f),
            )
        }
    }
    val surface: DrawScope.() -> Unit = remember(palette) { { drawRect(palette.glass) } }

    Box(
        modifier = modifier.drawBackdrop(
            backdrop = backdrop,
            shape = outline,
            effects = AceGlassEffects,
            highlight = highlight,
            shadow = shadow,
            onDrawSurface = surface,
        ),
        content = content,
    )
}
