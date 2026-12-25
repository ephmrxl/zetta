package ani.dantotsu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ani.dantotsu.R
import ani.dantotsu.ui.design.ZettaGlassBackdrop
import ani.dantotsu.ui.design.ZettaGlassStyle
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.design.zettaGlass

/**
 * Shared top bar for Zetta Compose screens supporting both large-title root headers
 * (Home, Search, Library, Settings) and compact back-button detail/list headers.
 *
 * When [scrolled] is true, applies a floating translucent/semi-solid glass treatment.
 */
@Composable
fun ZettaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    largeTitle: Boolean = false,
    onBack: (() -> Unit)? = null,
    scrolled: Boolean = false,
    backdrop: ZettaGlassBackdrop? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val surfaceModifier = if (scrolled) {
        modifier.zettaGlass(
            style = ZettaGlassStyle(
                shape = RectangleShape,
                fillAlpha = ZettaTokens.Glass.ScrolledTopBarFillAlpha,
                borderWidth = 0.dp,
                elevation = 2.dp,
                enableSubtleHighlight = false,
            ),
            backdrop = backdrop,
        )
    } else {
        modifier.background(Color.Transparent)
    }

    Column(
        modifier = surfaceModifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = ZettaTokens.Spacing.ScreenHorizontal),
    ) {
        if (largeTitle) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        top = ZettaTokens.Spacing.Lg,
                        bottom = if (subtitle != null) ZettaTokens.Spacing.Xxs else ZettaTokens.Spacing.Sm,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    ZettaBackButton(onClick = onBack)
                    Spacer(modifier = Modifier.width(ZettaTokens.Spacing.Md))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Xs),
                    content = actions,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ZettaTokens.Spacing.TopBarHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    ZettaBackButton(onClick = onBack)
                    Spacer(modifier = Modifier.width(ZettaTokens.Spacing.Md))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Xs),
                    content = actions,
                )
            }
        }
    }
}

@Composable
private fun ZettaBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(ZettaTokens.Shapes.Pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_round_arrow_back_ios_new_24),
            contentDescription = "Back",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
        )
    }
}
