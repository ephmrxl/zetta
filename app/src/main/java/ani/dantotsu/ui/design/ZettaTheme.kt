package ani.dantotsu.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Glass rendering preferences shared through [LocalZettaGlassConfig].
 */
@Immutable
data class ZettaGlassConfig(
    val enabled: Boolean = true,
    val reduceTransparency: Boolean = false,
)

val LocalZettaColors = staticCompositionLocalOf { ZettaExtendedColors() }
val LocalZettaGlassConfig = staticCompositionLocalOf { ZettaGlassConfig() }
val LocalZettaDarkTheme = staticCompositionLocalOf { true }

val ZettaShapes = Shapes(
    extraSmall = ZettaTokens.Shapes.Badge,
    small = ZettaTokens.Shapes.Chip,
    medium = ZettaTokens.Shapes.Cover,
    large = ZettaTokens.Shapes.Card,
    extraLarge = ZettaTokens.Shapes.Sheet,
)

/**
 * Material 3 theme wrapper for Zetta screens.
 *
 * Provides [LocalZettaColors], [LocalZettaGlassConfig], and [LocalZettaDarkTheme] in addition
 * to the standard [MaterialTheme] color scheme, typography, and shapes.
 */
@Composable
fun ZettaTheme(
    palette: ZettaThemePalette = ZettaThemePalette.VIOLET,
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoled: Boolean = darkTheme,
    reduceTransparency: Boolean = false,
    glassEnabled: Boolean = true,
    customSeedColor: Color? = null,
    typography: Typography = ZettaTypography.build(),
    content: @Composable () -> Unit,
) {
    val accent = if (palette == ZettaThemePalette.CUSTOM && customSeedColor != null) {
        customSeedColor
    } else {
        palette.seedColor
    }

    val colorScheme = if (darkTheme) {
        zettaDarkColorScheme(accent = accent, amoled = amoled)
    } else {
        zettaLightColorScheme(accent = accent)
    }

    val extendedColors = ZettaExtendedColors(
        scoreBadgeContainer = ZettaTokens.Colors.ScoreBadgeBackground,
        scoreBadgeContent = ZettaTokens.Colors.ScoreBadgeContent,
        statusReleasing = ZettaTokens.Colors.StatusReleasing,
        statusCompleted = ZettaTokens.Colors.StatusCompleted,
        statusHiatus = ZettaTokens.Colors.StatusHiatus,
        statusCancelled = ZettaTokens.Colors.StatusCancelled,
        glassSurface = if (darkTheme) {
            if (amoled) Color(0xFF141317) else ZettaTokens.Colors.DarkSurface
        } else {
            ZettaTokens.Colors.LightSurface
        },
        glassBorder = if (darkTheme) {
            ZettaTokens.Colors.GlassBorderLight.copy(alpha = ZettaTokens.Glass.BorderAlphaDark)
        } else {
            ZettaTokens.Colors.GlassBorderDark.copy(alpha = ZettaTokens.Glass.BorderAlphaLight)
        },
        isAmoled = darkTheme && amoled,
    )

    val glassConfig = ZettaGlassConfig(
        enabled = glassEnabled,
        reduceTransparency = reduceTransparency,
    )

    CompositionLocalProvider(
        LocalZettaColors provides extendedColors,
        LocalZettaGlassConfig provides glassConfig,
        LocalZettaDarkTheme provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = ZettaShapes,
            content = content,
        )
    }
}

object ZettaThemeAccessor {
    val colors: ZettaExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalZettaColors.current

    val glassConfig: ZettaGlassConfig
        @Composable
        @ReadOnlyComposable
        get() = LocalZettaGlassConfig.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalZettaDarkTheme.current
}

private fun onColorFor(background: Color): Color =
    if (background.luminance() > 0.5f) Color(0xFF121212) else Color.White

private fun blendColor(a: Color, b: Color, ratio: Float): Color {
    val t = ratio.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = a.alpha + (b.alpha - a.alpha) * t,
    )
}

fun zettaDarkColorScheme(
    accent: Color = ZettaTokens.Colors.VioletAccent,
    amoled: Boolean = true,
): ColorScheme {
    val background = if (amoled) ZettaTokens.Colors.AmoledBlack else ZettaTokens.Colors.DarkSurface
    val surface = if (amoled) Color(0xFF0A0A0C) else ZettaTokens.Colors.DarkSurface
    val primaryContainer = blendColor(accent, Color.Black, 0.58f)
    val onPrimaryContainer = blendColor(accent, Color.White, 0.78f)
    return darkColorScheme(
        primary = accent,
        onPrimary = onColorFor(accent),
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = ZettaTokens.Colors.ScoreBadgeBackground,
        onSecondary = ZettaTokens.Colors.ScoreBadgeContent,
        secondaryContainer = ZettaTokens.Colors.ScoreBadgeContent,
        onSecondaryContainer = ZettaTokens.Colors.ScoreBadgeBackground,
        tertiary = ZettaTokens.Colors.StatusReleasing,
        onTertiary = Color(0xFF082D0B),
        background = background,
        onBackground = ZettaTokens.Colors.OnDarkPrimary,
        surface = surface,
        onSurface = ZettaTokens.Colors.OnDarkPrimary,
        surfaceVariant = ZettaTokens.Colors.DarkSurfaceHigh,
        onSurfaceVariant = ZettaTokens.Colors.OnDarkSecondary,
        surfaceContainerLowest = if (amoled) ZettaTokens.Colors.AmoledBlack else ZettaTokens.Colors.DarkSurfaceLow,
        surfaceContainerLow = ZettaTokens.Colors.DarkSurfaceLow,
        surfaceContainer = ZettaTokens.Colors.DarkSurfaceContainer,
        surfaceContainerHigh = ZettaTokens.Colors.DarkSurfaceHigh,
        surfaceContainerHighest = ZettaTokens.Colors.DarkSurfaceHighest,
        outline = Color(0xFF49454F),
        outlineVariant = Color(0xFF2B2930),
    )
}

fun zettaLightColorScheme(
    accent: Color = ZettaTokens.Colors.VioletAccent,
): ColorScheme {
    val primary = if (accent.luminance() > 0.85f) Color(0xFF49454F) else accent
    val primaryContainer = blendColor(primary, Color.White, 0.84f)
    val onPrimaryContainer = blendColor(primary, Color.Black, 0.62f)
    return lightColorScheme(
        primary = primary,
        onPrimary = onColorFor(primary),
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = ZettaTokens.Colors.ScoreBadgeContent,
        onSecondary = Color.White,
        secondaryContainer = ZettaTokens.Colors.ScoreBadgeBackground,
        onSecondaryContainer = ZettaTokens.Colors.ScoreBadgeContent,
        tertiary = Color(0xFF2E7D32),
        onTertiary = Color.White,
        background = ZettaTokens.Colors.LightBackground,
        onBackground = ZettaTokens.Colors.OnLightPrimary,
        surface = ZettaTokens.Colors.LightSurface,
        onSurface = ZettaTokens.Colors.OnLightPrimary,
        surfaceVariant = ZettaTokens.Colors.LightSurfaceHigh,
        onSurfaceVariant = ZettaTokens.Colors.OnLightSecondary,
        surfaceContainerLowest = ZettaTokens.Colors.LightSurface,
        surfaceContainerLow = ZettaTokens.Colors.LightSurfaceLow,
        surfaceContainer = ZettaTokens.Colors.LightSurfaceContainer,
        surfaceContainerHigh = ZettaTokens.Colors.LightSurfaceHigh,
        surfaceContainerHighest = ZettaTokens.Colors.LightSurfaceHighest,
        outline = Color(0xFF79747E),
        outlineVariant = Color(0xFFCAC4D0),
    )
}
