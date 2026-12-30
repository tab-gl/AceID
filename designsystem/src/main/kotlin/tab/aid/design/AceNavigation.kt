package tab.aid.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop

/** One destination in the bottom bar. */
data class AceNavItem(
    val route: String,
    val label: String,
    val symbol: AceSymbols,
)

/**
 * The bottom navigation bar.
 *
 * Material 3 Expressive's [ShortNavigationBar] — the official component — inside a
 * liquid-glass capsule ([AceGlassSurface]) that floats over the page instead of sitting
 * on a docked strip. The bar's own container is transparent so the glass shows through;
 * the selected destination is marked by the component's pill indicator, in `soft`, with
 * an ink icon and label.
 *
 * [backdrop] is the recording of the content behind the bar (see [AceGlass.kt]). When
 * it is null — a preview, or a screen with nothing behind the bar to refract — the
 * bar is drawn on its own and stays legible.
 */
@Composable
fun AceBottomBar(
    items: List<AceNavItem>,
    currentRoute: String?,
    onNavigate: (AceNavItem) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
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
                    )
                },
                label = { Text(text = item.label, maxLines = 1) },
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
 * A round icon button — Material 3's [IconButton], not a drawn box.
 *
 * [size] is the touch target (48dp by default, the platform minimum). The icon inside
 * scales with it, so a 40dp button still reads at the same optical weight.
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
    IconButton(
        onClick = onClick,
        // The size is applied here, not left to the component: M3's IconButton measures
        // 40dp and its 48dp touch target comes from a separate minimum-size modifier that
        // does not survive into a caller's layout. A 40dp target fails accessibility
        // guidance on a phone, so AceIconButton owns the box.
        modifier = modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription },
        shape = AceCircleShape,
        colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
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
    IconButton(
        onClick = onClick,
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        shape = AceCircleShape,
        colors = IconButtonDefaults.iconButtonColors(contentColor = palette.ink),
    ) {
        AceIcon(
            symbol = AceSymbols.Chevron,
            size = 18.dp,
            tint = palette.ink,
            modifier = Modifier.graphicsLayer { rotationZ = 90f },
        )
    }
}
