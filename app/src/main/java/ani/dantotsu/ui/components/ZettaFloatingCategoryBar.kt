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
 */
enum class ZettaMediaCategory(val label: String) {
    MANGA("Manga"),
    MANHWA("Manhwa"),
    MANHUA("Manhua"),
    NOVEL("Novel"),
}

/**
 * Returns true if this [Media] item belongs to [category].
 * Strictly separates JP Manga, KR Manhwa, CN/TW Manhua, and Novel.
 */
fun Media.matchesZettaCategory(category: ZettaMediaCategory): Boolean {
    val fmt = format?.uppercase()
    val isNovel = fmt == "NOVEL" || fmt == "LIGHT_NOVEL"
    val isManhwaFormat = fmt == "MANHWA"
    val isManhuaFormat = fmt == "MANHUA"
    val country = countryOfOrigin?.uppercase()
    val isKr = isManhwaFormat || country == "KR"
    val isCn = isManhuaFormat || country == "CN" || country == "TW"
    return when (category) {
        ZettaMediaCategory.NOVEL -> isNovel
        ZettaMediaCategory.MANHUA -> !isNovel && isCn
        ZettaMediaCategory.MANHWA -> !isNovel && isKr && !isCn
        ZettaMediaCategory.MANGA -> !isNovel && !isKr && !isCn
    }
}

/**
 * Strict client-side safety filter for Search format separation.
 * - `"manga"`: `format = MANGA`, `countryOfOrigin = JP` (rejects KR/CN/TW/NOVEL/MANHWA/MANHUA)
 * - `"manhwa"`: `format = MANGA`, `countryOfOrigin = KR` (or `format = MANHWA`)
 * - `"manhua"`: `format = MANGA`, `countryOfOrigin = CN` (or `TW`, or `format = MANHUA`)
 * - `"manhwa_group"`: legacy alias allowing `KR` or `CN`/`TW` (non-novel)
 * - `"novel"`: `format = NOVEL` or `LIGHT_NOVEL`
 * - any other chip (`"all"`, `"releasing"`, `"completed"`, `"score"`): returns true (keeps manga & novels only when non-anime)
 */
fun Media.matchesZettaSearchFilter(filterId: String): Boolean {
    val fmt = format?.uppercase()
    val country = countryOfOrigin?.uppercase()
    val isNovel = fmt == "NOVEL" || fmt == "LIGHT_NOVEL"
    val isManhwa = !isNovel && (fmt == "MANHWA" || country == "KR")
    val isManhua = !isNovel && (fmt == "MANHUA" || country == "CN" || country == "TW")
    val isMangaJp = !isNovel && !isManhwa && !isManhua && (country == null || country == "JP")
    return when (filterId) {
        "manga" -> isMangaJp
        "manhwa" -> isManhwa
        "manhua" -> isManhua
        "manhwa_group" -> isManhwa || isManhua
        "novel" -> isNovel
        else -> true
    }
}

/**
 * Reusable floating glass pill bar (`Manga | Manhwa | Manhua | Novel`) matching the existing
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
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = category.label,
                        color = if (isSelected) colors.primary else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall.copy(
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
