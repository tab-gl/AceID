package tab.aid.design

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Material 3 slots filled from the Ace ID palette, so stock components (dialogs,
 * snackbars, ripples, text selection) inherit the brand instead of Material's
 * purple. `primary` is ink, because in Ace ID the ink *is* the action colour.
 */
fun AcePalette.toColorScheme(): ColorScheme = if (isLight) {
    lightColorScheme(
        primary = ink,
        onPrimary = onInk,
        primaryContainer = soft,
        onPrimaryContainer = ink,
        secondary = muted,
        onSecondary = surface,
        secondaryContainer = soft,
        onSecondaryContainer = ink,
        tertiary = success,
        onTertiary = successBackground,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = soft,
        onSurfaceVariant = muted,
        surfaceContainerLowest = surface,
        surfaceContainerLow = background,
        surfaceContainer = soft,
        surfaceContainerHigh = soft,
        surfaceContainerHighest = lineSoft,
        surfaceTint = ink,
        outline = muted,
        outlineVariant = lineSoft,
        error = danger,
        onError = surface,
        errorContainer = dangerBackground,
        onErrorContainer = danger,
        inverseSurface = ink,
        inverseOnSurface = surface,
        inversePrimary = muted,
        scrim = scrim,
    )
} else {
    darkColorScheme(
        primary = ink,
        onPrimary = onInk,
        primaryContainer = soft,
        onPrimaryContainer = ink,
        secondary = muted,
        onSecondary = surface,
        secondaryContainer = soft,
        onSecondaryContainer = ink,
        tertiary = success,
        onTertiary = successBackground,
        background = background,
        onBackground = ink,
        surface = surface,
        onSurface = ink,
        surfaceVariant = soft,
        onSurfaceVariant = muted,
        surfaceContainerLowest = background,
        surfaceContainerLow = background,
        surfaceContainer = soft,
        surfaceContainerHigh = soft,
        surfaceContainerHighest = lineSoft,
        surfaceTint = ink,
        outline = muted,
        outlineVariant = lineSoft,
        error = danger,
        onError = surface,
        errorContainer = dangerBackground,
        onErrorContainer = danger,
        inverseSurface = ink,
        inverseOnSurface = background,
        inversePrimary = muted,
        scrim = scrim,
    )
}

/**
 * Material shape slots mapped to Ace ID geometry.
 *
 * Ace ID has `--ace-radius: 0`: every corner is square. The single exception is
 * nothing at all — the system does not round anything, so neither do the slots.
 * The stepped/pixel-notched silhouette is a separate, opt-in shape used on brand
 * frames and the app mark, not a global radius.
 */
// Built with copy(), not the constructor. compose-material3 in this BOM maps the
// eight-slot `Shapes(...)` constructor to an internal overload, so calling it fails with
// "Cannot access 'constructor(...)': it is internal in 'androidx.compose.material3.Shapes'"
// — a message that names the constructor but not the cause. copy() is public, takes the
// same slots, and leaves the slots Ace ID does not override at their defaults.
val AceShapes = Shapes().copy(
    extraSmall = AceSquareShape,
    small = AceSquareShape,
    medium = AceSquareShape,
    large = AceSquareShape,
    extraLarge = AceSquareShape,
)

/**
 * Root theme.
 *
 * [darkTheme] defaults to the system setting, matching the web app's behaviour of
 * following `prefers-color-scheme` when no explicit choice is stored. Settings can
 * override it per device.
 */
@Composable
fun AceIdTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) AceDarkPalette else AceLightPalette
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val context = view.context
            val window = (context as? Activity)?.window ?: return@SideEffect
            // Edge-to-edge: the app draws behind the bars, so they stay transparent
            // and the glyph colour flips with the palette for contrast.
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = palette.isLight
                isAppearanceLightNavigationBars = palette.isLight
            }
        }
    }

    CompositionLocalProvider(
        LocalAcePalette provides palette,
        LocalAceSpacing provides AceSpacing(),
    ) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = AceTypography,
            shapes = AceShapes,
            content = content,
        )
    }
}

/** Access the active Ace ID palette (`AceTheme.palette.ink`). */
object AceTheme {
    val palette: AcePalette
        @Composable @ReadOnlyComposable get() = LocalAcePalette.current

    val spacing: AceSpacing
        @Composable @ReadOnlyComposable get() = LocalAceSpacing.current
}

/**
 * The Ace ID page backdrop.
 *
 * The live sign-in page paints one very soft white wash from the top centre over
 * the paper colour (`radial-gradient(circle at 50% -10%, rgba(255,255,255,.95),
 * transparent 42%)`). It is subtle by design — paper, not a gradient hero — so the
 * same wash is reproduced here, and it is skipped in dark mode where the equivalent
 * would be a haze over the ink surface.
 */
@Composable
fun AceBackdrop(
    modifier: Modifier = Modifier,
    withWash: Boolean = true,
    content: @Composable () -> Unit,
) {
    val palette = AceTheme.palette
    Box(modifier = modifier.background(palette.background)) {
        if (withWash && palette.isLight) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.95f), Color.Transparent),
                        center = Offset(size.width * 0.5f, -size.height * 0.10f),
                        radius = size.width * 0.42f,
                    ),
                    radius = size.width * 0.42f,
                    center = Offset(size.width * 0.5f, -size.height * 0.10f),
                )
            }
        }
        content()
    }
}
