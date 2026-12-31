package tab.aid.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The four states the product's feedback class supports. */
enum class AceNoticeTone { Info, Success, Error, Warning }

/**
 * An inline notice.
 *
 * The product's `.form-error`: `padding: 12px 13px; border: 1px solid
 * var(--foreground); background: var(--soft); font-size: 12px; font-weight: 600` —
 * a bordered block, not a coloured toast. Errors additionally use the danger tokens
 * and a glyph, so the state never depends on colour alone (WCAG 1.4.1).
 *
 * [tone] also drives how a screen reader announces it: an error is assertive, the
 * rest are polite.
 */
@Composable
fun AceNotice(
    text: String,
    modifier: Modifier = Modifier,
    tone: AceNoticeTone = AceNoticeTone.Info,
    title: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val palette = AceTheme.palette
    val (background, border, foreground, symbol) = when (tone) {
        AceNoticeTone.Info -> NoticeStyle(palette.soft, palette.line, palette.ink, AceSymbols.Alert)
        AceNoticeTone.Success -> NoticeStyle(palette.successBackground, palette.success, palette.success, AceSymbols.Check)
        AceNoticeTone.Error -> NoticeStyle(palette.dangerBackground, palette.danger, palette.danger, AceSymbols.Alert)
        AceNoticeTone.Warning -> NoticeStyle(palette.soft, palette.ink, palette.ink, AceSymbols.Alert)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(AceShapeMedium)
            .background(background)
            .border(AceTheme.spacing.hairline, border, AceShapeMedium)
            .padding(horizontal = 13.dp, vertical = 12.dp)
            .semantics {
                liveRegion = if (tone == AceNoticeTone.Error) LiveRegionMode.Assertive else LiveRegionMode.Polite
            },
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        AceIcon(symbol = symbol, size = 16.dp, tint = foreground)
        Column(Modifier.weight(1f)) {
            if (title != null) {
                Text(
                    text = title,
                    style = AceTypeScale.Small.copy(fontWeight = FontWeight.Bold),
                    color = foreground,
                )
                Spacer(Modifier.height(2.dp))
            }
            Text(
                text = text,
                style = AceTypeScale.Small.copy(fontWeight = FontWeight.Medium),
                color = foreground,
            )
            if (action != null) {
                Spacer(Modifier.height(AceTheme.spacing.step))
                action()
            }
        }
    }
}

private data class NoticeStyle(
    val background: androidx.compose.ui.graphics.Color,
    val border: androidx.compose.ui.graphics.Color,
    val foreground: androidx.compose.ui.graphics.Color,
    val symbol: AceSymbols,
)

/**
 * The empty state: a glyph tile, an ink title, muted body copy and an optional action.
 * The tile is [acePixelShape] — Material 3 Expressive's pixel-stepped circle, the one
 * silhouette in the system that is not a rounded rectangle, and the one that keeps the
 * product's pixel character.
 */
@Composable
fun AceEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    symbol: AceSymbols = AceSymbols.Grid,
    action: (@Composable () -> Unit)? = null,
) {
    val palette = AceTheme.palette
    val pixelShape = acePixelShape()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = AceTheme.spacing.display),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(pixelShape)
                .background(palette.soft)
                .border(AceTheme.spacing.hairline, palette.lineSoft, pixelShape),
            contentAlignment = Alignment.Center,
        ) {
            AceIcon(symbol = symbol, size = 20.dp, tint = palette.muted)
        }
        Spacer(Modifier.height(AceTheme.spacing.card))
        Text(text = title, style = AceTypeScale.BodyStrong, color = palette.ink)
        Spacer(Modifier.height(4.dp))
        Text(
            text = body,
            style = AceTypeScale.Small,
            color = palette.muted,
            modifier = Modifier.padding(horizontal = AceTheme.spacing.card),
        )
        if (action != null) {
            Spacer(Modifier.height(AceTheme.spacing.card))
            action()
        }
    }
}

/**
 * The error state: what went wrong, what to do about it, and one retry action if the
 * failure is retryable. [onRetry] null means "not retryable" (for example a rejected
 * session) and the action is omitted rather than shown disabled.
 */
@Composable
fun AceErrorState(
    title: String,
    body: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
    retryLabel: String = "Try again",
) {
    val palette = AceTheme.palette
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AceShapeMedium,
        color = palette.surface,
        border = BorderStroke(AceTheme.spacing.hairline, palette.danger),
    ) {
        Column(modifier = Modifier.padding(AceTheme.spacing.card)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AceIcon(symbol = AceSymbols.Alert, size = 16.dp, tint = palette.danger)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = AceTypeScale.BodyStrong,
                    color = palette.danger,
                    modifier = Modifier.semantics {
                        liveRegion = LiveRegionMode.Assertive
                    },
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(text = body, style = AceTypeScale.Small, color = palette.muted)
            if (onRetry != null) {
                Spacer(Modifier.height(AceTheme.spacing.card))
                AceSecondaryButton(text = retryLabel, onClick = onRetry, enabled = true)
            }
        }
    }
}

/**
 * A loading placeholder: a soft rectangle. The product dims rather than shimmers, so
 * there is no sweeping highlight — only a subtle pulse that respects the animator
 * duration scale.
 */
/**
 * One loading bar: a soft block with a light sweeping across it.
 *
 * The sweep is a gradient that travels left to right and repeats — the Skullet-style
 * shimmer, drawn in Compose rather than a library. It runs on an infinite transition and
 * stops dead when the system animator scale is off ([AceMotion.animationsEnabled]), where
 * the block is simply flat.
 */
@Composable
fun AceSkeleton(
    modifier: Modifier = Modifier,
    height: Dp = 16.dp,
    corner: androidx.compose.ui.graphics.Shape = AceShapeSmall,
) {
    val palette = AceTheme.palette
    val sweep = if (AceMotion.animationsEnabled()) {
        val transition = rememberInfiniteTransition(label = "aceSkeleton")
        transition.animateFloat(
            initialValue = -0.4f,
            targetValue = 1.4f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "aceSkeletonSweep",
        ).value
    } else {
        0f
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(corner)
            .drawBehind {
                drawRect(palette.soft)
                if (sweep != 0f) {
                    val band = size.width * 0.45f
                    val centre = size.width * sweep
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                palette.soft,
                                palette.lineSoft.copy(alpha = 0.55f),
                                palette.soft,
                            ),
                            startX = centre - band,
                            endX = centre + band,
                        ),
                    )
                }
            },
    )
}

/** A card-shaped skeleton with a few text lines, for a list that is still loading. */
@Composable
fun AceListSkeleton(
    modifier: Modifier = Modifier,
    rows: Int = 5,
    showLeading: Boolean = true,
) {
    AceCard(modifier = modifier.fillMaxWidth(), contentPadding = AceTheme.spacing.cardPadding) {
        repeat(rows) { index ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showLeading) {
                    AceSkeleton(height = 34.dp, modifier = Modifier.width(34.dp))
                    Spacer(Modifier.width(AceTheme.spacing.card))
                }
                Column(Modifier.weight(1f)) {
                    AceSkeleton(height = 13.dp, modifier = Modifier.fillMaxWidth(0.55f))
                    Spacer(Modifier.height(6.dp))
                    AceSkeleton(height = 10.dp, modifier = Modifier.fillMaxWidth(0.35f))
                }
            }
            if (index != rows - 1) Spacer(Modifier.height(AceTheme.spacing.card))
        }
    }
}

/**
 * The offline banner. It sits above retained content rather than replacing it: Ace ID
 * keeps showing what it already loaded, which is the behaviour its own console has.
 *
 * [message] and [retryLabel] are parameters, not literals. This module has no resources —
 * `:app` owns them — so a literal here shipped as English on every locale: the banner read
 * "You're offline. Showing what was last loaded." in Hindi and German, next to translated
 * screens. Copy is passed in so a translation pass can see it.
 */
@Composable
fun AceOfflineBanner(
    message: String,
    onRetry: (() -> Unit)?,
    modifier: Modifier = Modifier,
    retryLabel: String = "",
) {
    val palette = AceTheme.palette
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(AceShapeMedium)
            .background(palette.soft)
            .border(AceTheme.spacing.hairline, palette.line, AceShapeMedium)
            .padding(horizontal = 13.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        AceIcon(symbol = AceSymbols.Globe, size = 16.dp, tint = palette.ink)
        Text(
            text = message,
            style = AceTypeScale.Small,
            color = palette.ink,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) {
            // Was a bare 6dp-padded label: roughly 30dp tall, well under the 44dp a
            // thumb needs, and the smallest target on any screen that shows it.
            Text(
                text = retryLabel,
                style = AceTypeScale.Small.copy(fontWeight = FontWeight.Bold),
                color = palette.ink,
                modifier = Modifier
                    .defaultMinSize(minHeight = AceTheme.spacing.minTouchTarget)
                    .clickable(role = Role.Button, onClick = onRetry)
                    .padding(horizontal = AceTheme.spacing.step),
            )
        }
    }
}
