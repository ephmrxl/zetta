package ani.dantotsu.ui.design

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Styling options for floating liquid-glass chrome surfaces.
 *
 * Dependency-free implementation ready to plug in a real backdrop blur backend
 * (e.g., Haze / Android 12+ RenderEffect) later without changing call sites.
 */
@Immutable
data class ZettaGlassStyle(
    val shape: Shape = ZettaTokens.Shapes.Pill,
    val tintColor: Color = Color.Unspecified,
    val fillAlpha: Float = ZettaTokens.Glass.DefaultFillAlpha,
    val blurRadius: Dp = ZettaTokens.Glass.DefaultBlurRadius,
    val borderWidth: Dp = ZettaTokens.Glass.BorderWidth,
    val borderColor: Color = Color.Unspecified,
    val elevation: Dp = 8.dp,
    val enableSubtleHighlight: Boolean = true,
)

/**
 * Returns true when this device supports platform real-time blur APIs (Android 12+).
 *
 * Note: actual backdrop blur requires a capture/blur backend (such as Haze), which is
 * intentionally deferred; callers currently render translucent/semi-solid surfaces cleanly.
 */
fun supportsPlatformBackdropBlur(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    sdkInt >= Build.VERSION_CODES.S

/**
 * Placeholder hook for a future backdrop blur provider (e.g. HazeState).
 */
@Immutable
data class ZettaGlassBackdrop(
    val blurSupported: Boolean = supportsPlatformBackdropBlur(),
    val activeSurfaceTag: String? = null,
)

/**
 * Applies Zetta's floating glass visual treatment to a [Modifier].
 *
 * - On Android 12+ with glass enabled and reduced transparency off: translucent fill + subtle
 *   edge highlight + hairline border.
 * - On Android 8-11 or when reduced transparency is requested: higher-opacity semi-solid fallback
 *   preserving contrast and shape.
 */
@Composable
fun Modifier.zettaGlass(
    style: ZettaGlassStyle = ZettaGlassStyle(),
    backdrop: ZettaGlassBackdrop? = null,
): Modifier {
    val extendedColors = LocalZettaColors.current
    val glassConfig = LocalZettaGlassConfig.current
    val isDark = LocalZettaDarkTheme.current

    val useTranslucent = glassConfig.enabled && !glassConfig.reduceTransparency
    val hasFutureBlur = backdrop?.blurSupported == true && useTranslucent
    val baseColor = if (style.tintColor == Color.Unspecified) extendedColors.glassSurface else style.tintColor

    val resolvedAlpha = when {
        glassConfig.reduceTransparency -> ZettaTokens.Glass.ReducedTransparencyFillAlpha
        !glassConfig.enabled -> ZettaTokens.Glass.SemiSolidFillAlpha
        hasFutureBlur -> style.fillAlpha.coerceIn(0.60f, 0.85f)
        else -> maxOf(style.fillAlpha, ZettaTokens.Glass.SemiSolidFillAlpha)
    }

    val resolvedBorderColor = if (style.borderColor == Color.Unspecified) {
        extendedColors.glassBorder
    } else {
        style.borderColor
    }

    val topHighlight = if (style.enableSubtleHighlight && useTranslucent) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isDark) 0.08f else 0.35f),
                Color.Transparent,
            )
        )
    } else {
        null
    }

    val shadowModifier = if (style.elevation > 0.dp) {
        Modifier.shadow(
            elevation = style.elevation,
            shape = style.shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.14f),
            spotColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.18f),
        )
    } else {
        Modifier
    }

    val borderModifier = if (style.borderWidth > 0.dp) {
        Modifier.border(
            border = BorderStroke(style.borderWidth, resolvedBorderColor),
            shape = style.shape,
        )
    } else {
        Modifier
    }

    return this
        .then(shadowModifier)
        .clip(style.shape)
        .background(baseColor.copy(alpha = resolvedAlpha), style.shape)
        .let { mod -> if (topHighlight != null) mod.background(topHighlight, style.shape) else mod }
        .then(borderModifier)
}

/**
 * Convenience container that wraps floating chrome content in a [zettaGlass] surface.
 *
 * Do NOT use on media covers, grid cards, screen backgrounds, long-form text, or reader pages.
 */
@Composable
fun ZettaGlassSurface(
    modifier: Modifier = Modifier,
    style: ZettaGlassStyle = ZettaGlassStyle(),
    backdrop: ZettaGlassBackdrop? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.zettaGlass(style = style, backdrop = backdrop),
        content = content,
    )
}
