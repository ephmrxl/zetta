package ani.dantotsu.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ani.dantotsu.R
import ani.dantotsu.ui.adaptive.ScreenLayout
import ani.dantotsu.ui.design.ZettaGlassStyle
import ani.dantotsu.ui.design.ZettaGlassSurface
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.navigation.MainTab

/** One of the main screen's tabs (kept for compatibility with legacy callers). */
data class RailTab(@DrawableRes val icon: Int, @StringRes val label: Int)

/** Whether the side menu has focus, and a way to give it focus from outside, such as from the remote. */
@Stable
class RailState {
    internal val selectedItem = FocusRequester()

    var hasFocus by mutableStateOf(false)
        internal set

    fun requestFocus(): Boolean = runCatching { selectedItem.requestFocus() }.isSuccess
}

/** How far the page sits from the start edge, so the closed pill never covers it. */
fun railContentStart(@Suppress("UNUSED_PARAMETER") layout: ScreenLayout) = PillMargin + PillWidth + PillMargin

/**
 * Big-screen side rail aligned to the same 4 [MainTab] destinations as [ZettaBottomNavBar]:
 * Home, Search, Library, Settings.
 *
 * Uses Zetta's floating glass surface and tokens while preserving D-pad / TV focus navigation.
 */
@Composable
fun NavRail(
    state: RailState,
    tabs: List<MainTab> = MainTab.ordered,
    selected: MainTab,
    @Suppress("UNUSED_PARAMETER") layout: ScreenLayout,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeTabs = tabs.ifEmpty { MainTab.ordered }
    Box(
        modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = PillMargin),
        contentAlignment = Alignment.CenterStart,
    ) {
        ZettaGlassSurface(
            modifier = Modifier
                .width(PillWidth)
                .onFocusChanged { state.hasFocus = it.hasFocus }
                .focusGroup(),
            style = ZettaGlassStyle(
                shape = ZettaTokens.Shapes.Pill,
                fillAlpha = ZettaTokens.Glass.DefaultFillAlpha,
                borderWidth = ZettaTokens.Glass.BorderWidth,
                elevation = PillElevation,
            ),
        ) {
            Column(
                modifier = Modifier.padding(PillPadding),
                verticalArrangement = Arrangement.spacedBy(ItemGap),
            ) {
                safeTabs.forEach { tab ->
                    val isSelected = tab == selected
                    RailItem(
                        icon = tab.iconRes,
                        label = stringResource(tab.contentDescRes()),
                        selected = isSelected,
                        onClick = { onSelect(tab) },
                        modifier = if (isSelected) Modifier.focusRequester(state.selectedItem) else Modifier,
                    )
                }
            }
        }
    }
}

@StringRes
private fun MainTab.contentDescRes(): Int = when (this) {
    MainTab.HOME -> R.string.nav_home
    MainTab.SEARCH -> R.string.nav_search
    MainTab.LIBRARY -> R.string.nav_library
    MainTab.SETTINGS -> R.string.nav_settings
}

@Composable
private fun RailItem(
    @DrawableRes icon: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val content = if (selected) colors.primary else colors.onSurfaceVariant
    Row(
        modifier
            .fillMaxWidth()
            .height(ItemHeight)
            .clip(ZettaTokens.Shapes.Pill)
            .background(
                if (selected) colors.primary.copy(alpha = 0.22f) else Color.Transparent,
                ZettaTokens.Shapes.Pill,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = ItemPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = label,
            tint = content,
            modifier = Modifier.size(IconSize),
        )
    }
}

private val PillWidth = 64.dp
private val PillMargin = ZettaTokens.Spacing.Md
private val PillPadding = ZettaTokens.Spacing.Sm
private val PillElevation = 8.dp
private val ItemHeight = 48.dp
private val ItemPadding = 14.dp
private val ItemGap = 6.dp
private val IconSize = 22.dp
