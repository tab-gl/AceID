package tab.aid.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The Ace ID palette.
 *
 * Every value is taken from the product's own token file (`public/css/tokens.css`
 * in the Ace ID web app), which the live sign-in page also inlines verbatim. Ace ID
 * is a **paper-and-ink** system: warm paper, near-black ink, a strong 1–2dp outline,
 * zero corner radius and hard offset shadows. There is no brand accent colour —
 * the ink *is* the accent — so the palette is deliberately monochrome apart from
 * the semantic error/success pairs.
 *
 * The SDK's provider-selection sheet is a related but different palette (lime
 * accent, blue focus) and is **not** used here: this app matches the product.
 */
@Immutable
data class AcePalette(
    // Surfaces — tokens.css: --ace-bg, --ace-surface, --ace-soft
    val background: Color,       // --ace-bg, page
    val surface: Color,          // --ace-surface, cards
    val soft: Color,             // --ace-soft, secondary surface / pressed

    // Ink — --ace-fg, --ace-muted
    val ink: Color,              // --ace-fg, primary text and borders
    val muted: Color,            // --ace-muted, secondary text
    val onInk: Color,            // text drawn on an ink-filled control

    // Lines — --ace-line (strong), --ace-line-soft (subtle)
    val line: Color,
    val lineSoft: Color,

    // Semantic — --ace-danger* and --ace-success*
    val danger: Color,
    val dangerBackground: Color,
    val success: Color,
    val successBackground: Color,

    // Modal scrim behind sheets/dialogs
    val scrim: Color,

    // The tint drawn over a liquid-glass surface (AceGlass.kt), on top of the blurred
    // and refracted content behind it. A whisper of paper, not a fill: at the earlier
    // 40% white the capsule read as a solid white bar lying on the page. The surface is
    // carried by the refraction, the rim highlight and the shadow; the tint only keeps
    // the glass from being invisible on a flat patch of background.
    val glass: Color,

    val isLight: Boolean,
)

/**
 * Light theme, verbatim from `public/css/tokens.css` (`:root`).
 *
 * Contrast: `--ace-fg` on `--ace-bg` is 17.9:1, `--ace-muted` on `--ace-bg` is
 * 7.4:1, and both semantic pairs clear 4.5:1 for text. Ink-on-ink inverse
 * (`onInk` = `--ace-surface`) is 18.9:1.
 */
val AceLightPalette = AcePalette(
    background = Color(0xFFF5F5F2),
    surface = Color(0xFFFFFFFF),
    soft = Color(0xFFEAEAE4),
    ink = Color(0xFF111111),
    muted = Color(0xFF52524D),
    onInk = Color(0xFFFFFFFF),
    line = Color(0xFF1F1F1C),
    lineSoft = Color(0xFFC8C8C2),
    danger = Color(0xFFB42318),
    dangerBackground = Color(0xFFFFF2F0),
    success = Color(0xFF176B3A),
    successBackground = Color(0xFFEEF8F1),
    scrim = Color(0x6B111111),
    glass = Color(0x14FFFFFF),
    isLight = true,
)

/** Dark theme, verbatim from the `.dark` block of `public/css/tokens.css`. */
val AceDarkPalette = AcePalette(
    background = Color(0xFF121210),
    surface = Color(0xFF1B1B18),
    soft = Color(0xFF252521),
    ink = Color(0xFFF3F3EE),
    muted = Color(0xFFB0B0A8),
    onInk = Color(0xFF121210),
    line = Color(0xFFE4E4DC),
    lineSoft = Color(0xFF4A4A44),
    danger = Color(0xFFFF6B5E),
    dangerBackground = Color(0xFF2C1715),
    success = Color(0xFF4FD180),
    successBackground = Color(0xFF14281C),
    scrim = Color(0x99000000),
    glass = Color(0x2E1B1B18),
    isLight = false,
)

/** The active palette; provided by [AceIdTheme]. */
val LocalAcePalette = staticCompositionLocalOf { AceLightPalette }
