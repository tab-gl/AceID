package tab.aid.design

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
            // The icon pops when its destination is picked: it swells past full size on an
            // under-damped spring and settles back, so the tap lands on the icon as well
            // as on the indicator. Only the newly selected item animates — the others just
            // return to rest.
            val pop = remember { Animatable(1f) }
            // Read in the composition: animationsEnabled() is composable, and the effect
            // below is not.
            val animate = AceMotion.animationsEnabled()
            LaunchedEffect(selected, animate) {
                if (selected && animate) {
                    pop.animateTo(1.22f, spring(dampingRatio = 0.34f, stiffness = 760f))
                    pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 520f))
                } else {
                    pop.animateTo(1f, AceSprings.settle)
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
                        // Bold cut for the destination you are on, linear for the rest.
                        filled = selected,
                        modifier = Modifier.graphicsLayer {
                            scaleX = pop.value
                            scaleY = pop.value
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
