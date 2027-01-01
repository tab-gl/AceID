package tab.aid.design

import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The Ace ID card.
 *
 * Measured from `.card` in the product: `background: var(--surface)`,
 * `border: 1px solid var(--foreground)`, `border-radius: 0`,
 * `box-shadow: 0 18px 55px rgba(17,17,17,.055)` on the sign-in card. Two variants:
 *
 *  - flat (default): hairline [AceTheme.palette.lineSoft] border, no shadow — list
 *    containers and secondary panels;
 *  - [strong]: the ink hairline plus the product's soft ambient shadow, for the one
 *    primary panel on a screen.
 *
 * The hard offset shadow (`4px 4px 0`) is *not* used here: in the product it marks
 * pressable actions, and [AceHardShadow] applies it to those.
 */
@Composable
fun AceCard(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    contentPadding: Dp = AceTheme.spacing.cardPadding,
    containerColor: Color = AceTheme.palette.surface,
    borderColor: Color = if (strong) AceTheme.palette.line else AceTheme.palette.lineSoft,
    shape: Shape = AceShapeLarge,
    content: @Composable ColumnScope.() -> Unit,
) {
    // A Material 3 Surface, so the card gets the container colour, the content colour
    // and the tonal elevation the rest of the component set shares. The outline is the
    // Ace ID hairline, not a shadow: on paper, a line reads better than a drop shadow.
    Surface(
        modifier = modifier,
        shape = shape,
        color = containerColor,
        contentColor = AceTheme.palette.ink,
        border = BorderStroke(AceTheme.spacing.hairline, borderColor),
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Draws [content] on a solid [surface] with the product's hard offset shadow
 * (`box-shadow: 4px 4px 0 var(--ace-fg)`), clipped to [shape].
 *
 * Compose has no offset drop shadow, so the shadow is a second copy of the shape
 * behind the content. That is also what the CSS draws, so the result is exact.
 */
@Composable
fun AceHardShadow(
    modifier: Modifier = Modifier,
    shape: Shape = AceShapeLarge,
    color: Color = AceTheme.palette.surface,
    shadowColor: Color = AceTheme.palette.ink,
    offset: Dp = AceTheme.spacing.shadow,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier) {
        Box(
            Modifier
                .matchParentSize()
                .padding(start = offset, top = offset)
                .clip(shape)
                .background(shadowColor),
        )
        Box(
            Modifier
                .matchParentSize()
                .padding(end = offset, bottom = offset)
                .clip(shape)
                .background(color),
        ) { content() }
    }
}

/**
 * The uppercase eyebrow above a heading.
 *
 * `.eyebrow { font-size: 12px; font-weight: 700; letter-spacing: .12em;
 * text-transform: uppercase; color: var(--muted) }`.
 */
@Composable
fun AceEyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AceTheme.palette.muted,
) {
    Text(
        text = text.uppercase(),
        style = AceTypeScale.Eyebrow,
        color = color,
        modifier = modifier,
    )
}

/**
 * The screen heading block the product uses above its cards: eyebrow, Instrument
 * Serif display heading, and a muted subtitle.
 */
@Composable
fun AcePageHeading(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    supporting: String? = null,
) {
    val palette = AceTheme.palette
    Column(modifier = modifier.fillMaxWidth()) {
        if (eyebrow != null) {
            AceEyebrow(eyebrow)
            Spacer(Modifier.height(AceTheme.spacing.step))
        }
        Text(
            text = aceHeading(title),
            style = AceTypeScale.Display,
            color = palette.ink,
        )
        if (supporting != null) {
            Spacer(Modifier.height(AceTheme.spacing.tight))
            Text(text = supporting, style = AceTypeScale.Subtitle, color = palette.muted)
        }
    }
}

/** `border-top: 1px solid var(--ace-line-soft)`. */
@Composable
fun AceDivider(
    modifier: Modifier = Modifier,
    color: Color = AceTheme.palette.lineSoft,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(AceTheme.spacing.hairline)
            .background(color),
    )
}

/**
 * A compact badge: `padding: 3px 6px; border: 1px solid; font-size: 9px; 750;
 * letter-spacing: .06em; uppercase`. The product's badges are square and bordered,
 * never pills.
 */
@Composable
fun AceStatusChip(
    label: String,
    modifier: Modifier = Modifier,
    tone: Color = AceTheme.palette.muted,
    filled: Boolean = false,
) {
    val palette = AceTheme.palette
    Box(
        modifier = modifier
            .clip(AcePillShape)
            .background(if (filled) tone else Color.Transparent)
            .border(AceTheme.spacing.hairline, tone, AcePillShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
        Text(
            text = label.uppercase(),
            style = AceTypeScale.Chip,
            color = if (filled) palette.onInk else tone,
        )
    }
}

/** A small uppercase section label, used inside cards. */
@Composable
fun AceSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = AceTypeScale.Eyebrow,
        color = AceTheme.palette.muted,
        modifier = modifier,
    )
}

/**
 * An initials avatar.
 *
 * `.account-suggestion-avatar { width: 34px; height: 34px; border: 1px solid
 * var(--foreground); font-size: 13px; font-weight: 800 }` — square, inked border,
 * no fill by default. Ace ID does not render round avatars, so neither does this.
 */
@Composable
fun AceAvatar(
    initials: String,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    background: Color = Color.Transparent,
    foreground: Color = AceTheme.palette.ink,
    border: Color = AceTheme.palette.ink,
    imageUrl: String? = null,
) {
    val image = rememberRemoteImage(imageUrl)
    Box(
        modifier = modifier
            .size(size)
            .clip(AceCircleShape)
            .background(background)
            .border(AceTheme.spacing.hairline, border, AceCircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initials,
                color = foreground,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.02.em,
            )
        }
    }
}

/** A key/value line: muted label left, ink value right, wrapping safely. */
@Composable
fun AceKeyValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
) {
    val palette = AceTheme.palette
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AceTheme.spacing.tight),
        verticalAlignment = Alignment.Top,
    ) {
        Text(text = label, style = AceTypeScale.Small, color = palette.muted, modifier = Modifier.weight(1f))
        Text(
            text = value,
            // [mono] is for identifiers and URLs, which are read character by character
            // (a client id, an issuer, a redirect URI) rather than as prose; the tabular
            // Geist Pixel style keeps their digits aligned. It is also the branch that
            // wraps: the proportional bold style truncated long values.
            style = if (mono) {
                AceTypeScale.Identifier.copy(fontSize = 12.sp)
            } else {
                AceTypeScale.Small.copy(fontWeight = FontWeight.SemiBold)
            },
            color = palette.ink,
            modifier = Modifier.weight(1f),
        )
    }
}
