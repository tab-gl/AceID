package tab.aid.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** One destination in the bottom bar. */
data class AceNavItem(
    val route: String,
    val label: String,
    val symbol: AceSymbols,
)

/**
 * The bottom navigation bar.
 *
 * Ace ID's own navigation is a flat, bordered strip rather than a Material
 * NavigationBar: the app's shell is a paper page with a caption bar. Each
 * destination is a square cell; the selected one inverts to ink (the same
 * inversion as its buttons) and is announced as selected to accessibility services.
 *
 * The bar is full-bleed with a 1dp top border and sits above the navigation inset,
 * which the shell supplies.
 */
@Composable
fun AceBottomBar(
    items: List<AceNavItem>,
    currentRoute: String?,
    onNavigate: (AceNavItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = AceTheme.palette
    Column(modifier = modifier.fillMaxWidth().background(palette.background)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(AceTheme.spacing.hairline)
                .background(palette.line),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AceTheme.spacing.half, vertical = AceTheme.spacing.half),
            horizontalArrangement = Arrangement.spacedBy(AceTheme.spacing.half),
        ) {
            items.forEach { item ->
                val selected = item.route == currentRoute
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = AceTheme.spacing.minTouchTarget)
                        .background(if (selected) palette.ink else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable(role = Role.Tab) { onNavigate(item) }
                        .padding(vertical = 6.dp)
                        .semantics {
                            this.selected = selected
                            this.role = Role.Tab
                            this.contentDescription =
                                if (selected) "${item.label}, selected" else item.label
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AceIcon(
                        symbol = item.symbol,
                        size = 20.dp,
                        tint = if (selected) palette.onInk else palette.muted,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        color = if (selected) palette.onInk else palette.muted,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        letterSpacing = 0.04.em,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * A square icon button with a hairline border — the product's back/close affordance
 * (`border: 1px solid var(--line); width/height 40px`).
 *
 * [size] is the touch target, not the visual box, and defaults to the 48dp platform
 * minimum; the hairline box is drawn at [AceSpacing.iconButton] inside it. Shrinking the
 * target is what makes a control pass review and fail a real thumb.
 */
@Composable
fun AceIconButton(
    symbol: AceSymbols,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = AceTheme.spacing.minTouchTarget,
    tint: androidx.compose.ui.graphics.Color = AceTheme.palette.ink,
) {
    val palette = AceTheme.palette
    Box(
        modifier = modifier
            .size(size)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(AceTheme.spacing.iconButton)
                .border(AceTheme.spacing.hairline, palette.line, AceSquareShape),
            contentAlignment = Alignment.Center,
        ) {
            AceIcon(symbol = symbol, size = AceTheme.spacing.iconButton * 0.42f, tint = tint)
        }
    }
}

/**
 * The back affordance: the pack's chevron rotated to point left, inside the same
 * square hairline box. The pack has a single downward chevron (matching the product's
 * own registry), so rotation is the correct transform rather than a second glyph.
 */
@Composable
fun AceBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Back",
) {
    val palette = AceTheme.palette
    Box(
        modifier = modifier
            .size(AceTheme.spacing.minTouchTarget)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(AceTheme.spacing.iconButton)
                .border(AceTheme.spacing.hairline, palette.line, AceSquareShape),
            contentAlignment = Alignment.Center,
        ) {
            AceIcon(
                symbol = AceSymbols.Chevron,
                size = 16.dp,
                tint = palette.ink,
                modifier = Modifier.graphicsLayer { rotationZ = 90f },
            )
        }
    }
}
