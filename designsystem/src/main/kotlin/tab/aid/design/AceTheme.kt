package tab.aid.design

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Material 3 slots filled from the Ace ID palette, so stock components (dialogs,
 * snackbars, ripples, text selection) inherit the brand instead of Material's
 * purple. `primary` is ink, because in Ace ID the ink *is* the action colour — the
 * palette is monochrome, and the expressive colour that Material 3 Expressive would
 * otherwise introduce (tonal primaries, container tints) stays ink and paper.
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
        // Material 3 Expressive: the expressive motion scheme (springy spatial, gentle
        // effects) and the rounded shape scale, with the Ace ID monochrome palette in the
        // colour slots. Every stock component below inherits this, so a Button, a Switch,
        // a ShortNavigationBar and the loading indicator all move and round the same way.
        MaterialExpressiveTheme(
            colorScheme = palette.toColorScheme(),
            motionScheme = MotionScheme.expressive(),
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
 * The Ace ID page backdrop: the paper, the wash and the graph paper, in that order.
 *
 * The live sign-in page paints one very soft white wash from the top centre over
 * the paper colour (`radial-gradient(circle at 50% -10%, rgba(255,255,255,.95),
 * transparent 42%)`). It is subtle by design — paper, not a gradient hero — so the
 * same wash is reproduced here, and it is skipped in dark mode where the equivalent
 * would be a haze over the ink surface.
 *
 * Over it sits the product's graph paper ([aceGraphPaper]): the landing hero's 64dp
 * grid, lit in a 240dp circle around the pointer, drifting a few dp as it moves. Every
 * screen uses this backdrop, so every page carries it, and the grid is drawn once
 * behind the content rather than per screen.
 */
@Composable
fun AceBackdrop(
    modifier: Modifier = Modifier,
    withWash: Boolean = true,
    content: @Composable () -> Unit,
) {
    val palette = AceTheme.palette
    Box(
        modifier = modifier
            .background(palette.background)
            .aceWash(enabled = withWash && palette.isLight)
            .aceGraphPaper(),
    ) {
        content()
    }
}

/**
 * The very soft white wash at the top centre of the light theme: `radial-gradient(
 * circle at 50% -10%, rgba(255,255,255,.95), transparent 42%)`.
 */
private fun Modifier.aceWash(enabled: Boolean): Modifier = if (!enabled) this else drawBehind {
    val radius = size.width * 0.42f
    val centre = Offset(size.width * 0.5f, -size.height * 0.10f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.95f), Color.Transparent),
            center = centre,
            radius = radius,
        ),
        radius = radius,
        center = centre,
    )
}
