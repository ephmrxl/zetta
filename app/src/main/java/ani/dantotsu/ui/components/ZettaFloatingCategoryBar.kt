package ani.dantotsu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ani.dantotsu.media.Media
import ani.dantotsu.ui.design.ZettaGlassBackdrop
import ani.dantotsu.ui.design.ZettaGlassStyle
import ani.dantotsu.ui.design.ZettaGlassSurface
import ani.dantotsu.ui.design.ZettaTokens

/**
 * Primary reading categories exposed by Zetta's floating pill bar.
 * Strictly zero anime (`FeatureFlags.ANIME_ENABLED = false`).
 * [MANHWA] covers both Manhwa (`KR`) and Manhua (`CN`).
 */
enum class ZettaMediaCategory(val label: String) {
    MANGA("Manga"),
    MANHWA("Manhwa"),
    NOVEL("Novel"),
}

/**
 * Returns true if this [Media] item belongs to [category].
 * Never matches anime-only items when `media.manga == null`.
 */
fun Media.matchesZettaCategory(category: ZettaMediaCategory): Boolean {
    val isNovel = format.equals("NOVEL", ignoreCase = true) ||
        format.equals("LIGHT_NOVEL", ignoreCase = true)
    val country = countryOfOrigin?.uppercase()
    return when (category) {
        ZettaMediaCategory.NOVEL -> isNovel
        ZettaMediaCategory.MANHWA -> !isNovel && (country == "KR" || country == "CN" || country == "TW")
        ZettaMediaCategory.MANGA -> !isNovel && country != "KR" && country != "CN" && country != "TW"
    }
}

/**
 * Reusable floating glass pill bar (`Manga | Manhwa | Novel`) matching the existing
 * Library floating toggle style. Positioned above [ZettaBottomNavBar].
 */
@Composable
fun ZettaFloatingCategoryBar(
    selected: ZettaMediaCategory,
    onSelect: (ZettaMediaCategory) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: ZettaGlassBackdrop? = null,
) {
    val colors = MaterialTheme.colorScheme
    ZettaGlassSurface(
        modifier = modifier,
        style = ZettaGlassStyle(
            shape = ZettaTokens.Shapes.Pill,
            fillAlpha = ZettaTokens.Glass.ElevatedFillAlpha,
            elevation = 6.dp,
        ),
        backdrop = backdrop,
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ZettaMediaCategory.entries.forEach { category ->
                val isSelected = category == selected
                Box(
                    modifier = Modifier
                        .clip(ZettaTokens.Shapes.Pill)
                        .background(
                            if (isSelected) colors.primary.copy(alpha = 0.24f) else Color.Transparent,
                        )
                        .clickable { onSelect(category) }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = category.label,
                        color = if (isSelected) colors.primary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
