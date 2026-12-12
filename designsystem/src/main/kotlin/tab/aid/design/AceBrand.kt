package tab.aid.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The Ace ID brand mark.
 *
 * This is the product's own artwork — the fingerprint glyph from its logo asset —
 * not a redrawn approximation. Only the viewport is cropped to the glyph so it stays
 * legible at 20–48dp; the path data is untouched.
 *
 * The mark is decorative next to a wordmark ([AceBrandLockup]) and carries a label
 * only when it stands alone, which is what [contentDescription] is for.
 */
@Composable
fun AceMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    tint: Color = AceTheme.palette.ink,
    contentDescription: String? = null,
) {
    Image(
        painter = painterResource(R.drawable.ic_ace_mark),
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(tint),
        modifier = modifier
            .size(width = size * 0.925f, height = size)
            .then(
                if (contentDescription == null) {
                    Modifier.clearAndSetSemantics { }
                } else {
                    Modifier.semantics { this.contentDescription = contentDescription }
                },
            ),
    )
}

/**
 * The brand row: mark + "Ace ID" wordmark, exactly as the product renders it above
 * its cards (`gap: 10px`, 15px, weight 700, `letter-spacing: -.035em`).
 *
 * [onClick] is available because the web header's brand is a link home; when it is
 * null the row is plain content and is read as one label by a screen reader.
 */
@Composable
fun AceBrandLockup(
    modifier: Modifier = Modifier,
    tint: Color = AceTheme.palette.ink,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.then(
            if (onClick != null) {
                Modifier.clickable(
                    role = Role.Button,
                    onClickLabel = "Ace ID, go home",
                    onClick = onClick,
                )
            } else {
                Modifier.semantics(mergeDescendants = true) {
                    this.contentDescription = "Ace ID"
                }
            },
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AceMark(size = AceTheme.spacing.markSize, tint = tint)
        Text(
            text = "Ace ID",
            color = tint,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.035).em,
        )
    }
}
