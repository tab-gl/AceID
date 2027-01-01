package tab.aid.design

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.PrismalBackdrop

/** One destination in the bottom bar. */
data class AceNavItem(
    val route: String,
    val label: String,
    val symbol: AceSymbols,
)

/**
 * The bottom navigation bar: Material 3 Expressive's [ShortNavigationBar] inside a
 * floating liquid-glass capsule.
 *
 * The capsule is the Prismal recipe ([AceGlassSurface]): the page behind it — paper grid
 * included, which is what makes the glass read as glass — is recorded into a layer and
 * sampled back through an 8dp blur, the vibrancy lift and a 16dp/32dp AGSL lens, with a
 * specular rim and a depth shadow. It is inset from the screen edges by the shell, so it
 * floats over the page instead of being welded to the bottom.
 *
 * [backdrop] is that recording. A caller with nothing behind the bar (a preview, a test)
 * passes null and gets the plain strip, which is still legible.
 */
@Composable
fun AceBottomBar(
    items: List<AceNavItem>,
    currentRoute: String?,
    onNavigate: (AceNavItem) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: PrismalBackdrop? = null,
) {
    // The width is on the container, never on the bar itself. ShortNavigationBar's
    // measure policy splits constraints.maxWidth between its items and then constrains
    // each one to the incoming minWidth — with fillMaxWidth on the bar, minWidth equals
    // maxWidth, so every item is forced to the full width and only the first is on
    // screen (the "single Home pill" bug).
    if (backdrop != null) {
        AceGlassSurface(
            backdrop = backdrop,
            modifier = modifier.fillMaxWidth(),
            shape = AcePillShape,
        ) {
            AceNavigationBar(
                items = items,
                currentRoute = currentRoute,
                onNavigate = onNavigate,
            )
        }
    } else {
        Box(modifier.fillMaxWidth()) {
            AceNavigationBar(
                items = items,
                currentRoute = currentRoute,
                onNavigate = onNavigate,
            )
        }
    }
}

@Composable
private fun AceNavigationBar(
    items: List<AceNavItem>,
    currentRoute: String?,
    onNavigate: (AceNavItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    ShortNavigationBar(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = palette.ink,
        // The shell pads for the navigation bar itself; the component must not pad again.
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        items.forEach { item ->
            val selected = item.route == currentRoute
            // The beat the destination plays when it becomes current, after the gestures
            // of the hugeicons-animated collection: home squashes and hops, the person's
            // head bobs, the shield bounces, the grid ripples. One progress 0..1 drives
            // the keyframes, so every glyph's beat is data, not code. Only the newly
            // selected item animates; the others sit at rest.
            val beat = remember(item.symbol) { navBeat(item.symbol) }
            val progress = remember { Animatable(1f) }
            // The filled cut is the destination's resting state; it lands when the beat is
            // over, so the glyph animates as an outline and settles as a solid.
            var filled by remember { mutableStateOf(false) }
            // Read in the composition: animationsEnabled() is composable, and the effect
            // below is not.
            val animate = AceMotion.animationsEnabled()
            LaunchedEffect(selected, animate) {
                if (selected && animate) {
                    filled = false
                    progress.snapTo(0f)
                    progress.animateTo(1f, tween(durationMillis = beat.durationMs, easing = LinearEasing))
                    filled = true
                } else {
                    progress.snapTo(1f)
                    filled = selected
                }
            }
            ShortNavigationBarItem(
                selected = selected,
                onClick = { onNavigate(item) },
                icon = {
                    AceIcon(
                        symbol = item.symbol,
                        size = 22.dp,
                        tint = if (selected) palette.ink else palette.muted,
                        // The filled cut for the destination you are on, once its beat is
                        // over; the linear cut for the rest and while it animates.
                        filled = filled,
                        modifier = Modifier.graphicsLayer {
                            val t = progress.value
                            scaleX = beat.scaleX.at(beat.times, t)
                            scaleY = beat.scaleY.at(beat.times, t)
                            translationY = beat.translateY.at(beat.times, t) * size.height
                        },
                    )
                },
                // The label's weight follows the selection, so the selected destination
                // reads as one weight with its bold icon instead of a thin label under a
                // heavy glyph.
                label = {
                    Text(
                        text = item.label,
                        maxLines = 1,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    )
                },
                colors = ShortNavigationBarItemDefaults.colors(
                    selectedIconColor = palette.ink,
                    selectedTextColorTopIconPosition = palette.ink,
                    selectedTextColorStartIconPosition = palette.ink,
                    selectedIndicatorColor = palette.soft,
                    unselectedIconColor = palette.muted,
                    unselectedTextColor = palette.muted,
                ),
            )
        }
    }
}

/**
 * The scan button: a floating glass circle that squashes under the finger.
 *
 * This is the one surface in the shell that keeps a liquid-glass body, and it is the
 * Prismal recipe applied as the library intends: the content behind is recorded into a
 * layer, then sampled back through `blur → vibrancy → lens` with a specular rim and a
 * depth shadow, so the page scrolling underneath bends through the edge instead of being
 * covered by a white disc. [AceGlassSurface] does the drawing; this adds the press
 * reaction — a wide, flat squash that springs back — and the 48dp touch target.
 *
 * [backdrop] is the shell's recording. A preview (or any caller with nothing behind the
 * button) passes null and gets an opaque circle that is still legible.
 */
@Composable
fun AceScanFab(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: PrismalBackdrop? = null,
    symbol: AceSymbols = AceSymbols.Qr,
    label: String? = null,
    expanded: Boolean = false,
) {
    val palette = AceTheme.palette
    val interaction = remember { MutableInteractionSource() }
    val body: @Composable BoxScope.() -> Unit = {
        Row(
            modifier = Modifier
                .height(56.dp)
                .widthIn(min = 56.dp)
                .clip(AceCircleShape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { this.contentDescription = contentDescription }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            AceIcon(symbol = symbol, size = 24.dp, tint = palette.ink, filled = true)
            AnimatedVisibility(visible = expanded && label != null) {
                Text(
                    text = label.orEmpty(),
                    style = AceTypeScale.Button,
                    color = palette.ink,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
    // Squash flatter than tall (stretch = true): a round button pressed reads better as a
    // pressed disc than as a smaller disc.
    val squashed = modifier.aceSquash(interaction, pressedScale = 0.88f, stretch = true)
    if (backdrop != null) {
        AceGlassSurface(
            backdrop = backdrop,
            modifier = squashed,
            shape = AceCircleShape,
            content = body,
        )
    } else {
        Box(
            modifier = squashed
                .clip(AceCircleShape)
                .background(palette.surface),
            contentAlignment = Alignment.Center,
            content = body,
        )
    }
}

/**
 * A round icon button — Material 3's [IconButton], not a drawn box.
 *
 * [size] is the touch target (48dp by default, the platform minimum). The icon inside
 * scales with it, so a 40dp button still reads at the same optical weight. The button
 * squashes on press like every other control ([aceSquash]).
 */
@Composable
fun AceIconButton(
    symbol: AceSymbols,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = AceTheme.spacing.minTouchTarget,
    tint: Color = AceTheme.palette.ink,
) {
    val interaction = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        // The size is applied here, not left to the component: M3's IconButton measures
        // 40dp and its 48dp touch target comes from a separate minimum-size modifier that
        // does not survive into a caller's layout. A 40dp target fails accessibility
        // guidance on a phone, so AceIconButton owns the box.
        modifier = modifier
            .size(size)
            .aceSquash(interaction)
            .semantics { this.contentDescription = contentDescription },
        shape = AceCircleShape,
        colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
        interactionSource = interaction,
    ) {
        AceIcon(symbol = symbol, size = size * 0.46f, tint = tint)
    }
}

/**
 * The back affordance: the pack's chevron rotated to point left, in the same round
 * icon button. The pack has a single downward chevron (matching the product's own
 * registry), so rotation is the correct transform rather than a second glyph.
 */
@Composable
fun AceBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Back",
) {
    val palette = AceTheme.palette
    val interaction = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        modifier = modifier
            .aceSquash(interaction)
            .semantics { this.contentDescription = contentDescription },
        shape = AceCircleShape,
        colors = IconButtonDefaults.iconButtonColors(contentColor = palette.ink),
        interactionSource = interaction,
    ) {
        AceIcon(
            symbol = AceSymbols.Chevron,
            size = 18.dp,
            tint = palette.ink,
            modifier = Modifier.graphicsLayer { rotationZ = 90f },
        )
    }
}


/**
 * One tab icon's beat: the keyframes a glyph plays when its destination becomes current.
 *
 * The numbers are the hugeicons-animated gestures (enesgules/hugeicons-animated, MIT),
 * in icon fractions: [translateY] is a share of the glyph's height and the scales are
 * multipliers around its centre. [times] runs 0..1 over [durationMs]. Values between
 * keyframes are interpolated linearly, which is what the collection's `times` + ease
 * lists amount to at 60fps on a 22dp glyph.
 */
internal class NavBeat(
    val durationMs: Int,
    val times: List<Float>,
    val translateY: List<Float>,
    val scaleX: List<Float>,
    val scaleY: List<Float>,
)

/** The value of this keyframe list at [progress], piecewise linear over [times]. */
private fun List<Float>.at(times: List<Float>, progress: Float): Float {
    if (progress <= times.first()) return first()
    for (i in 1 until times.size) {
        if (progress <= times[i]) {
            val span = times[i] - times[i - 1]
            val f = if (span <= 0f) 1f else (progress - times[i - 1]) / span
            return this[i - 1] + (this[i] - this[i - 1]) * f
        }
    }
    return last()
}

/**
 * The beat for [symbol]; a plain pop for anything without its own gesture.
 *
 * The four tab glyphs use the exact keyframes and timings of the hugeicons-animated
 * components (enesgules/hugeicons-animated, MIT): home-01's welcoming hop, user's head
 * bob, shield-02's bounce and grid-view's tile ripple, with their pixel offsets divided
 * by the 24-unit viewBox so they read as icon fractions.
 */
internal fun navBeat(symbol: AceSymbols): NavBeat = when (symbol) {
    // home-01 — 0.85s, HOME_TIMES [0, .18, .42, .6, .78, 1].
    AceSymbols.Home -> NavBeat(
        durationMs = 850,
        times = listOf(0f, 0.18f, 0.42f, 0.6f, 0.78f, 1f),
        translateY = listOf(0f, 0f, -0.08f, 0f, 0f, 0f),
        scaleX = listOf(1f, 1.06f, 0.97f, 1.05f, 0.99f, 1f),
        scaleY = listOf(1f, 0.9f, 1.05f, 0.93f, 1.02f, 1f),
    )
    // user — 0.8s, HOP_TRANSITION times [0, .14, .4, .64, .82, 1], head translateY in px.
    AceSymbols.User -> NavBeat(
        durationMs = 800,
        times = listOf(0f, 0.14f, 0.4f, 0.64f, 0.82f, 1f),
        translateY = listOf(0f, 0.4f / 24f, -1.9f / 24f, 0.45f / 24f, -0.1f / 24f, 0f),
        scaleX = listOf(1f, 1f, 0.99f, 1f, 1f, 1f),
        scaleY = listOf(1f, 0.95f, 1.03f, 0.93f, 1f, 1f),
    )
    // shield-02 — 1s, y [0, .45, -1.1, -1.1, .2, 0] px at [0, .12, .3, .66, .84, 1].
    AceSymbols.Shield -> NavBeat(
        durationMs = 1000,
        times = listOf(0f, 0.12f, 0.3f, 0.66f, 0.84f, 1f),
        translateY = listOf(0f, 0.45f / 24f, -1.1f / 24f, -1.1f / 24f, 0.2f / 24f, 0f),
        scaleX = listOf(1f, 1f, 1f, 1f, 1f, 1f),
        scaleY = listOf(1f, 1f, 1f, 1f, 1f, 1f),
    )
    // grid-view — 0.6s, a tile ducks to 0.74, pops to 1.1 and settles; the glyph plays
    // the first tile's pass, since the four tiles are one path here.
    AceSymbols.Grid -> NavBeat(
        durationMs = 600,
        times = listOf(0f, 0.2f, 0.6f, 1f),
        translateY = listOf(0f, 1.4f / 24f, -0.4f / 24f, 0f),
        scaleX = listOf(1f, 0.74f, 1.1f, 1f),
        scaleY = listOf(1f, 0.74f, 1.1f, 1f),
    )
    else -> NavBeat(
        durationMs = 420,
        times = listOf(0f, 0.5f, 1f),
        translateY = listOf(0f, 0f, 0f),
        scaleX = listOf(1f, 1.18f, 1f),
        scaleY = listOf(1f, 1.18f, 1f),
    )
}
