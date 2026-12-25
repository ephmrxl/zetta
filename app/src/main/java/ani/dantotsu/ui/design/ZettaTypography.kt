package ani.dantotsu.ui.design

import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ani.dantotsu.R
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.themes.CustomFontManager

/**
 * Typography builder for Zetta supporting built-in Poppins, user-imported custom fonts,
 * or the system sans-serif font depending on app preferences.
 */
object ZettaTypography {

    val BuiltInPoppins: FontFamily = FontFamily(
        Font(R.font.poppins_thin, FontWeight.Thin),
        Font(R.font.poppins, FontWeight.Normal),
        Font(R.font.poppins_semi_bold, FontWeight.SemiBold),
        Font(R.font.poppins_bold, FontWeight.Bold),
    )

    @Volatile
    private var cachedTypeface: Typeface? = null

    @Volatile
    private var cachedCustomFamily: FontFamily? = null

    /**
     * Resolves the active [FontFamily] using the same preference order as `DantotsuTheme`.
     */
    fun resolveFontFamily(
        customTypeface: Typeface? = CustomFontManager.getActiveTypeface(),
        useSystemFont: Boolean = runCatching {
            PrefManager.getVal<Boolean>(PrefName.UseSystemFont)
        }.getOrDefault(false),
    ): FontFamily {
        if (customTypeface != null) {
            if (customTypeface !== cachedTypeface) {
                cachedTypeface = customTypeface
                cachedCustomFamily = FontFamily(customTypeface)
            }
            return cachedCustomFamily ?: FontFamily(customTypeface)
        }
        return if (useSystemFont) FontFamily.SansSerif else BuiltInPoppins
    }

    /**
     * Builds the Material 3 [Typography] scale using the resolved [fontFamily] and optional [fontScale].
     */
    fun build(
        fontFamily: FontFamily = resolveFontFamily(),
        fontScale: Float = 1f,
    ): Typography {
        val scale = fontScale.coerceIn(0.8f, 1.4f)
        fun style(
            sizeSp: Float,
            lineHeightSp: Float,
            weight: FontWeight,
            letterSpacingSp: Float = 0f,
        ) = TextStyle(
            fontFamily = fontFamily,
            fontWeight = weight,
            fontSize = (sizeSp * scale).sp,
            lineHeight = (lineHeightSp * scale).sp,
            letterSpacing = letterSpacingSp.sp,
        )

        return Typography(
            displayLarge = style(40f, 48f, FontWeight.Bold, -0.5f),
            displayMedium = style(34f, 40f, FontWeight.Bold, -0.25f),
            displaySmall = style(28f, 34f, FontWeight.Bold, 0f),
            headlineLarge = style(30f, 36f, FontWeight.Bold, -0.25f),
            headlineMedium = style(24f, 30f, FontWeight.Bold, 0f),
            headlineSmall = style(20f, 26f, FontWeight.SemiBold, 0f),
            titleLarge = style(18f, 24f, FontWeight.Bold, 0f),
            titleMedium = style(16f, 22f, FontWeight.SemiBold, 0.1f),
            titleSmall = style(14f, 20f, FontWeight.SemiBold, 0.1f),
            bodyLarge = style(15f, 22f, FontWeight.Normal, 0.1f),
            bodyMedium = style(13f, 19f, FontWeight.Normal, 0.15f),
            bodySmall = style(12f, 16f, FontWeight.Normal, 0.2f),
            labelLarge = style(14f, 18f, FontWeight.SemiBold, 0.1f),
            labelMedium = style(12f, 16f, FontWeight.SemiBold, 0.2f),
            labelSmall = style(10f, 14f, FontWeight.SemiBold, 0.25f),
        )
    }
}
