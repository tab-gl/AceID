package tab.aid.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Spacing and stroke sizes measured from Ace ID.
 *
 * Sources, all from the product's own CSS:
 *  - `--ace-space: 8px` with a 4px half step (the 4/8 rhythm).
 *  - `.card { padding: 38px }`, collapsing to `30px 20px` and then `24px 16px` on
 *    phones (`.page { padding: 14px 12px }`).
 *  - `button { min-height: 50px }`; `.social-button` and `.passkey-button` 52px.
 *  - `input { height: 50px }`, `label { font-size: 13px; margin-bottom: 8px }`.
 *  - `border: 1px solid var(--ace-line)`; featured borders use 2px.
 *  - Pixel shadows: `4px 4px 0` standard, `2px 2px 0` small, `6px 6px 0` modal.
 *  - `.brand img { width: 30px; height: 30px }`.
 *
 * Touch targets: the web buttons are 50–52px; every interactive control here is at
 * least [minTouchTarget] (48dp) as Android requires, even where the visual box is
 * smaller.
 */
@Immutable
data class AceSpacing(
    /** The 4dp half-step. */
    val half: Dp = 4.dp,
    /** `--ace-space`, the 8dp rhythm. */
    val step: Dp = 8.dp,
    val tight: Dp = 12.dp,
    val card: Dp = 16.dp,
    val field: Dp = 18.dp,
    val section: Dp = 24.dp,
    val screen: Dp = 20.dp,
    val display: Dp = 30.dp,

    /** `.card` padding on a phone (24–30px in the source; 24dp reads the same). */
    val cardPadding: Dp = 24.dp,
    /** Outer page gutter on a phone. */
    val screenGutter: Dp = 16.dp,

    /** `button { min-height: 50px }`. */
    val buttonHeight: Dp = 50.dp,
    /** `.social-button` / `.qr-login-button`, and the visual height on small screens. */
    val buttonHeightLarge: Dp = 52.dp,
    /** `input { height: 50px }`. */
    val inputHeight: Dp = 50.dp,
    /** Minimum interactive size on Android. */
    val minTouchTarget: Dp = 48.dp,
    /** Visual box of a square icon button, drawn inside a [minTouchTarget] target. */
    val iconButton: Dp = 40.dp,

    /** `.brand img`. */
    val markSize: Dp = 30.dp,
    /** `.eyebrow { font-size: 12px }` — the rule above a display heading is optical, not a token. */
    val eyebrowRule: Dp = 2.dp,

    /** Hairline border: `1px solid var(--ace-line)`. */
    val hairline: Dp = 1.dp,
    /** Featured border: `2px solid`. */
    val border: Dp = 2.dp,

    /** `box-shadow: 2px 2px 0` — small controls. */
    val shadowSmall: Dp = 2.dp,
    /** `box-shadow: 4px 4px 0` — buttons and cards. */
    val shadow: Dp = 4.dp,
    /** `box-shadow: 6px 6px 0` — modals and sheets. */
    val shadowLarge: Dp = 6.dp,
)

val LocalAceSpacing = staticCompositionLocalOf { AceSpacing() }
