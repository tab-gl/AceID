package tab.aid.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.depth.PrismalDepthShadow
import com.styropyr0.prismal.drawPrismalGlass
import com.styropyr0.prismal.isRenderEffectSupported
import com.styropyr0.prismal.prismalGlassEffects
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.styropyr0.prismal.specular.PrismalSpecular

/**
 * Liquid glass, from styropyr0/PrismalAGSL (`com.github.styropyr0:PrismalAGSL`).
 *
 * A glass surface is not a translucent colour: it samples what is behind it, blurs it,
 * bends the edge with an AGSL lens, and catches a specular rim. That needs a *source* —
 * a recording of the content underneath — which is why the app is wired in two halves:
 *
 *  1. [rememberAceGlassBackdrop] + [Modifier.aceGlassSource] on the scrolling content,
 *     which records it into a layer (`prismalGlassLayer`);
 *  2. [AceGlassSurface] on whatever floats above that content, which samples the layer
 *     back through the effects, clipped to its own shape (`drawPrismalGlass`).
 *
 * Only surfaces that actually float over content are glass: the navigation bar and the
 * Settings affordance. A card that sits on the page background has nothing behind it
 * to refract, so it stays an ordinary paper surface.
 *
 * The library picks its own pipeline per device and skips what the platform cannot run:
 * full AGSL refraction on API 33+, `RenderEffect` blur on API 31–32, and a frosted
 * surface below that. Nothing here branches on the API level.
 */
@Composable
fun rememberAceGlassBackdrop(): PrismalGlassLayer = rememberPrismalGlassLayer()

/** Marks [this] as the content the glass surfaces above it sample. */
fun Modifier.aceGlassSource(backdrop: PrismalGlassLayer): Modifier = prismalGlassLayer(backdrop)

/**
 * A floating glass surface.
 *
 * [backdrop] is the recording made by the content behind this surface — see
 * [rememberAceGlassBackdrop]. [shape] is the glass outline; the content is clipped to it
 * by the glass modifier, so callers do not clip again.
 *
 * The recipe is the library's calibrated base ([prismalGlassEffects]): an 8dp blur, the
 * vibrancy lift that keeps a monochrome surface from going grey, and a 16dp/32dp lens
 * that bends content through the rim. The tint is [AcePalette.glass] — a whisper, not a
 * fill, so the surface is carried by the refraction, the rim and the shadow.
 *
 * Every parameter of `drawPrismalGlass` is compared by identity when the modifier is
 * updated, so the shape, effects, specular and shadow lambdas are remembered: a
 * recomposition of the screen must not re-apply the effect to a surface that did not
 * change.
 */
@Composable
fun AceGlassSurface(
    backdrop: PrismalBackdrop,
    modifier: Modifier = Modifier,
    shape: Shape = AcePillShape,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!isRenderEffectSupported()) {
        // API < 31: Prismal has no blur here, so its glass degrades to a flat white frost
        // (legacyFrostStrength) — the opaque pill that read as a bar behind the navigation,
        // the Settings disc and the Scan button. With nothing to refract, the surface draws
        // nothing at all and its content floats directly over the page.
        Box(modifier = modifier, content = content)
        return
    }

    val palette = AceTheme.palette
    val density = LocalDensity.current
    val outline: () -> Shape = remember(shape) { { shape } }
    val effects = remember(density) { prismalGlassEffects(density) }
    val specular: () -> PrismalSpecular? = remember(palette) {
        { PrismalSpecular(width = 1.5.dp, alpha = if (palette.isLight) 0.9f else 0.5f) }
    }
    val shadow: () -> PrismalDepthShadow? = remember(palette) {
        {
            PrismalDepthShadow(
                radius = 20.dp,
                color = palette.ink,
                alpha = if (palette.isLight) 0.16f else 0.5f,
            )
        }
    }
    val surface: DrawScope.() -> Unit = remember(palette) { { drawRect(palette.glass) } }

    Box(
        modifier = modifier.drawPrismalGlass(
            backdrop = backdrop,
            shape = outline,
            effects = effects,
            specular = specular,
            depthShadow = shadow,
            onDrawSurface = surface,
        ),
        content = content,
    )
}
