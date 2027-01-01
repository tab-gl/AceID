package tab.aid.design

import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.AnnotatedString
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
 * The faces are the product's own, the same files the web app serves from `/fonts`:
 * **CS Asena Pixel** (demo cut — A–Z, a–z and space) for display headings, and
 * **Geist Pixel** for everything else. Both are single-weight faces (Geist Pixel's
 * variable axis is ELSH, a corner shape, not a weight), which is exactly how the web
 * uses them: it declares `font-weight: 400` and lets the browser synthesise the bold
 * that the CSS asks for. Compose does the same through `FontSynthesis`, so registering
 * one face per family — at Normal — keeps the heavier weights looking like the web's
 * rather than thinner than it.
 *
 * Geist Pixel is the Vercel font under SIL OFL 1.1; the CS Asena Pixel demo cut is the
 * author's own. Both licences ship in `assets/font-licences`.
 */
val GeistPixelFamily = FontFamily(
    Font(R.font.geist_pixel, weight = FontWeight.Normal),
)

val CsAsenaPixelFamily = FontFamily(
    Font(R.font.cs_asena_pixel, weight = FontWeight.Normal),
)

/**
 * CS Asena for headings, Geist Pixel for everything else — including the glyphs the CS
 * Asena demo cut does not have (digits, punctuation, any non-Latin name).
 *
 * The cut carries only A-Z, a-z and space, so a heading that falls outside that range
 * would drop to whatever the system falls back to. It is set in Geist Pixel instead:
 * the same face the rest of the screen uses, so a digit in a heading matches the body
 * text around it rather than switching to a third face.
 */
fun aceHeading(text: String): AnnotatedString = buildAnnotatedString {
    append(text)
    Regex("[^A-Za-z ]+").findAll(text).forEach {
        addStyle(SpanStyle(fontFamily = GeistPixelFamily), it.range.first, it.range.last + 1)
    }
}

/**
 * The type scale.
 *
 * Sizes and tracking are measured from the live sign-in page, not invented:
 * - `h1 { font-family: "CS Asena Pixel Demo"; font-size: clamp(48px,8vw,60px);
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
        fontFamily = CsAsenaPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 44.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.02).em,
    )
    val Title = TextStyle(
        fontFamily = CsAsenaPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.02).em,
    )
    val Section = TextStyle(
        fontFamily = CsAsenaPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.01).em,
    )
    val Body = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    )
    val BodyStrong = Body.copy(fontWeight = FontWeight.SemiBold)
    /** `.subtitle` — 14px, `line-height: 1.5`, muted. */
    val Subtitle = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    )
    /** `label { font-size: 13px; font-weight: 650 }`. */
    val Label = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
    val Small = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
    /** `.eyebrow` — 12px, 700, +0.12em, uppercase. */
    val Eyebrow = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.12.em,
    )
    /** `.passkey-button small` — 9px, 750, +0.06em, uppercase. */
    val Chip = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 9.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.06.em,
    )
    /** `button` — 14px, 700. */
    val Button = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    )
    /** `.qr-match strong` — 22px, +0.12em, tabular. */
    val Code = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.12.em,
        fontFeatureSettings = "tnum",
    )
    val Metric = TextStyle(
        fontFamily = GeistPixelFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.03).em,
    )
    /**
     * Identifiers and URLs — a client id, an issuer, a redirect URI — read character by
     * character, so tabular figures keep the digits aligned. Geist Pixel, not a third
     * face: the app sets two faces only, CS Asena for headings and Geist Pixel for the
     * rest.
     */
    val Identifier = TextStyle(
        fontFamily = GeistPixelFamily,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    )
}

/**
 * Material 3 typography mapped onto the product scale, so every Material component
 * (dialogs, snackbars, text fields) inherits Geist Pixel instead of falling back to
 * Roboto, and headline slots use CS Asena Pixel like the product's own headings.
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
