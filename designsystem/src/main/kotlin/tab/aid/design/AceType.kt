package tab.aid.design

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Typefaces.
 *
 * Ace ID pairs **Figtree** (interface + body; variable 300–900) with **Instrument
 * Serif** (editorial headings, weight 400 only). Both are declared by the live sign-in
 * page (`@font-face` for `/fonts/Figtree-Variable.woff2` and
 * `/fonts/InstrumentSerif-Regular.woff2`) and named in the product's typography
 * tokens. The binaries in `res/font` are the SIL OFL 1.1 releases from Fontsource,
 * converted from WOFF2 to TTF; the licences ship beside them.
 */
val FigtreeFamily = FontFamily(
    Font(R.font.figtree_regular, weight = FontWeight.Normal),
    Font(R.font.figtree_medium, weight = FontWeight.Medium),
    Font(R.font.figtree_semibold, weight = FontWeight.SemiBold),
    Font(R.font.figtree_bold, weight = FontWeight.Bold),
    Font(R.font.figtree_extrabold, weight = FontWeight.ExtraBold),
)

val InstrumentSerifFamily = FontFamily(
    Font(R.font.instrument_serif_regular, weight = FontWeight.Normal, style = FontStyle.Normal),
    Font(R.font.instrument_serif_italic, weight = FontWeight.Normal, style = FontStyle.Italic),
)

/**
 * The type scale.
 *
 * Sizes and tracking are measured from the live sign-in page, not invented:
 * - `h1 { font-family: "Instrument Serif"; font-size: clamp(48px,8vw,60px);
 *   line-height: .9; letter-spacing: -.045em }` — [Display]. The phone override is
 *   `clamp(44px,15vw,52px)`, which is why a phone-first port starts at 44sp.
 * - `.qr-dialog h2 { font-size:42px }` — [Title].
 * - `.eyebrow { font-size:12px; font-weight:700; letter-spacing:.12em;
 *   text-transform:uppercase }` — [Eyebrow], rendered uppercase by the component.
 * - `label { font-size:13px; font-weight:650 }` — [Label].
 * - `input { font-size:15px }`, `.subtitle { font-size:14px; line-height:1.5 }`.
 * - `button { font-size:14px; font-weight:700 }` — [Button].
 * - `.passkey-button small { font-size:9px; font-weight:750; letter-spacing:.06em }`
 *   — [Chip].
 * - `.qr-match strong { font-size:22px; letter-spacing:.12em }` — [Code], for the
 *   matching-number and verification codes (tabular, wide tracking).
 */
object AceTypeScale {
    val Display = TextStyle(
        fontFamily = InstrumentSerifFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 44.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.02).em,
    )
    val Title = TextStyle(
        fontFamily = InstrumentSerifFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.02).em,
    )
    val Section = TextStyle(
        fontFamily = InstrumentSerifFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.01).em,
    )
    val Body = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    )
    val BodyStrong = Body.copy(fontWeight = FontWeight.SemiBold)
    /** `.subtitle` — 14px, `line-height: 1.5`, muted. */
    val Subtitle = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    )
    /** `label { font-size: 13px; font-weight: 650 }`. */
    val Label = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
    val Small = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
    /** `.eyebrow` — 12px, 700, +0.12em, uppercase. */
    val Eyebrow = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.12.em,
    )
    /** `.passkey-button small` — 9px, 750, +0.06em, uppercase. */
    val Chip = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 9.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.06.em,
    )
    /** `button` — 14px, 700. */
    val Button = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    )
    /** `.qr-match strong` — 22px, +0.12em, tabular. */
    val Code = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.12.em,
        fontFeatureSettings = "tnum",
    )
    val Metric = TextStyle(
        fontFamily = FigtreeFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.03).em,
    )
    val Mono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
}

/**
 * Material 3 typography mapped onto the product scale, so every Material component
 * (dialogs, snackbars, text fields) inherits Figtree instead of falling back to
 * Roboto, and headline slots use Instrument Serif like the product's own headings.
 */
val AceTypography = Typography(
    displayLarge = AceTypeScale.Display,
    displayMedium = AceTypeScale.Title,
    headlineLarge = AceTypeScale.Title,
    headlineMedium = AceTypeScale.Section,
    headlineSmall = AceTypeScale.Section.copy(fontSize = 21.sp, lineHeight = 25.sp),
    titleLarge = AceTypeScale.BodyStrong.copy(fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = AceTypeScale.BodyStrong,
    titleSmall = AceTypeScale.Small.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = AceTypeScale.Body,
    bodyMedium = AceTypeScale.Subtitle,
    bodySmall = AceTypeScale.Small,
    labelLarge = AceTypeScale.Button,
    labelMedium = AceTypeScale.Eyebrow,
    labelSmall = AceTypeScale.Chip,
)

/** Tracking helper: `letterSpacing = 0.16.em` reads like the CSS source. */
private fun Double.em(): TextUnit = TextUnit(this.toFloat(), TextUnitType.Em)
