package ani.dantotsu.ui.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Core visual tokens for Zetta's Material 3 + selective liquid-glass design system.
 *
 * Values match `HANDOFF.md` section 9 & 10. Glass is restricted to floating chrome
 * (bottom navbar, scrolled top bar, sheets, dropdowns, reader control bars).
 */
object ZettaTokens {

    object Colors {
        // Core neutrals
        val AmoledBlack = Color(0xFF000000)
        val DarkSurface = Color(0xFF1C1B1F)
        val DarkSurfaceLow = Color(0xFF141317)
        val DarkSurfaceContainer = Color(0xFF211F26)
        val DarkSurfaceHigh = Color(0xFF2B2930)
        val DarkSurfaceHighest = Color(0xFF36343B)

        val LightBackground = Color(0xFFFAFAFC)
        val LightSurface = Color(0xFFFFFFFF)
        val LightSurfaceLow = Color(0xFFF3F2F7)
        val LightSurfaceContainer = Color(0xFFECEAF2)
        val LightSurfaceHigh = Color(0xFFE5E2EC)
        val LightSurfaceHighest = Color(0xFFDCD9E4)

        val OnDarkPrimary = Color(0xFFF5F3F7)
        val OnDarkSecondary = Color(0xFFC9C5D0)
        val OnLightPrimary = Color(0xFF1C1B1F)
        val OnLightSecondary = Color(0xFF49454F)

        // Default accent (Violet)
        val VioletAccent = Color(0xFF8E24AA)
        val VioletOnAccent = Color(0xFFFFFFFF)
        val VioletContainerDark = Color(0xFF4A145E)
        val VioletOnContainerDark = Color(0xFFF3D7FF)
        val VioletContainerLight = Color(0xFFF5DCFF)
        val VioletOnContainerLight = Color(0xFF38004B)

        // Semantic badges & status indicators
        val ScoreBadgeBackground = Color(0xFFD0BCFF)
        val ScoreBadgeContent = Color(0xFF381E72)
        val StatusReleasing = Color(0xFF6BF170)
        val StatusCompleted = Color(0xFF64B5F6)
        val StatusHiatus = Color(0xFFFFB74D)
        val StatusCancelled = Color(0xFFE57373)

        // 8 Zetta theme accent seeds (Custom uses dynamic/user color, Violet is default)
        val ThemeCustom = Color(0xFF8E24AA)
        val ThemeWhite = Color(0xFFFAFAFA)
        val ThemeCrimson = Color(0xFFD32F2F)
        val ThemeOcean = Color(0xFF1565C0)
        val ThemeViolet = VioletAccent
        val ThemeEmerald = Color(0xFF2E7D32)
        val ThemeAmber = Color(0xFFEF6C00)
        val ThemeRose = Color(0xFFC2185B)

        // Outlines & scrims
        val GlassBorderLight = Color.White
        val GlassBorderDark = Color(0xFF000000)
        val ScrimDark = Color(0x99000000)
    }

    object Radius {
        val None: Dp = 0.dp
        val Xs: Dp = 6.dp
        val Sm: Dp = 10.dp
        val Cover: Dp = 16.dp
        val Card: Dp = 24.dp
        val Sheet: Dp = 28.dp
        val Pill: Dp = 999.dp
    }

    object Shapes {
        val Cover = RoundedCornerShape(Radius.Cover)
        val Card = RoundedCornerShape(Radius.Card)
        val Sheet = RoundedCornerShape(topStart = Radius.Sheet, topEnd = Radius.Sheet)
        val Chip = RoundedCornerShape(Radius.Sm)
        val Badge = RoundedCornerShape(Radius.Xs)
        val Pill = CircleShape
    }

    object Spacing {
        val Xxs: Dp = 2.dp
        val Xs: Dp = 4.dp
        val Sm: Dp = 8.dp
        val Md: Dp = 12.dp
        val Lg: Dp = 16.dp
        val Xl: Dp = 20.dp
        val Xxl: Dp = 24.dp
        val Section: Dp = 32.dp
        val ScreenHorizontal: Dp = 16.dp
        val NavBarBottomPadding: Dp = 12.dp
        val NavBarHeight: Dp = 64.dp
        val TopBarHeight: Dp = 56.dp
        val TopBarLargeMinHeight: Dp = 88.dp
    }

    object Motion {
        const val PressFeedbackMs: Int = 90
        const val FastMs: Int = 150
        const val ScreenTransitionMs: Int = 300
        const val BannerAutoScrollMs: Long = 6_000L

        const val NavCapsuleStiffness: Float = 520f
        const val NavCapsuleDampingRatio: Float = 0.78f

        const val StandardStiffness: Float = 400f
        const val StandardDampingRatio: Float = 0.85f
    }

    object Glass {
        /** Default translucent fill opacity range from spec (0.60 - 0.75). */
        const val DefaultFillAlpha: Float = 0.68f
        const val ElevatedFillAlpha: Float = 0.74f
        const val ScrolledTopBarFillAlpha: Float = 0.72f

        /** Fallback semi-solid opacity when blur is unavailable or reduced transparency is enabled. */
        const val SemiSolidFillAlpha: Float = 0.92f
        const val ReducedTransparencyFillAlpha: Float = 0.98f

        /** Blur radius target for Android 12+ RenderEffect / future Haze integration. */
        val DefaultBlurRadius: Dp = 20.dp

        /** Spec border: 1dp white at 10-15% opacity on dark surfaces. */
        val BorderWidth: Dp = 1.dp
        const val BorderAlphaDark: Float = 0.12f
        const val BorderAlphaLight: Float = 0.22f

        /** Hard cap from spec: at most 2 simultaneously blurred surfaces. */
        const val MaxConcurrentBlurSurfaces: Int = 2
    }
}

/**
 * Named palette identifiers matching `themes_zetta.xml` and Appearance settings.
 */
enum class ZettaThemePalette(val key: String, val displayName: String, val seedColor: Color) {
    CUSTOM("CUSTOM", "Custom", ZettaTokens.Colors.ThemeCustom),
    WHITE("WHITE", "White", ZettaTokens.Colors.ThemeWhite),
    CRIMSON("CRIMSON", "Crimson", ZettaTokens.Colors.ThemeCrimson),
    OCEAN("OCEAN", "Ocean", ZettaTokens.Colors.ThemeOcean),
    VIOLET("VIOLET", "Violet", ZettaTokens.Colors.ThemeViolet),
    EMERALD("EMERALD", "Emerald", ZettaTokens.Colors.ThemeEmerald),
    AMBER("AMBER", "Amber", ZettaTokens.Colors.ThemeAmber),
    ROSE("ROSE", "Rose", ZettaTokens.Colors.ThemeRose);

    companion object {
        fun fromKey(key: String?): ZettaThemePalette =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: VIOLET
    }
}

/**
 * Semantic colors exposed via [LocalZettaColors] alongside Material 3 [androidx.compose.material3.ColorScheme].
 */
@Immutable
data class ZettaExtendedColors(
    val scoreBadgeContainer: Color = ZettaTokens.Colors.ScoreBadgeBackground,
    val scoreBadgeContent: Color = ZettaTokens.Colors.ScoreBadgeContent,
    val statusReleasing: Color = ZettaTokens.Colors.StatusReleasing,
    val statusCompleted: Color = ZettaTokens.Colors.StatusCompleted,
    val statusHiatus: Color = ZettaTokens.Colors.StatusHiatus,
    val statusCancelled: Color = ZettaTokens.Colors.StatusCancelled,
    val glassSurface: Color = ZettaTokens.Colors.DarkSurface,
    val glassBorder: Color = ZettaTokens.Colors.GlassBorderLight.copy(alpha = ZettaTokens.Glass.BorderAlphaDark),
    val isAmoled: Boolean = false,
)
