package ani.dantotsu.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import ani.dantotsu.R
import ani.dantotsu.home.ZettaEmptyStateCard
import ani.dantotsu.home.ZettaErrorBanner
import ani.dantotsu.home.ZettaPosterCard
import ani.dantotsu.home.openZettaMediaDetails
import ani.dantotsu.media.Media
import ani.dantotsu.ui.design.ZettaTokens

/**
 * Filter/sort pill displayed in [ZettaMediaGridScreen]'s horizontal chip bar.
 * Strictly for Manga & Novel browsing — never include anime options.
 */
@Immutable
data class ZettaFilterChipItem(
    val id: String,
    val label: String,
    val selected: Boolean = false,
)

/**
 * Shared 3-column Compose media grid matching `03-nuvio-library.jpg` and `04-nuvio-search.jpg`.
 *
 * Features:
 * - Floating [ZettaTopBar] with glass applied ONLY when scrolled (never on covers/cards)
 * - Scrollable filter chip row
 * - Optional [headerContent] above the grid (for discovery rows, stacks, or section titles)
 * - Infinite paging trigger + scroll-state retention via [gridState]
 * - Skeleton loading grid, empty state, offline/error banner with Retry, and pull-to-refresh
 * - Safe top/bottom insets above `ZettaBottomNavBar`
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ZettaMediaGridScreen(
    items: List<Media>,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    largeTitle: Boolean = false,
    onBack: (() -> Unit)? = null,
    topBarActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    columns: Int = 3,
    gridState: LazyGridState = rememberLazyGridState(),
    filters: List<ZettaFilterChipItem> = emptyList(),
    onFilterClick: ((ZettaFilterChipItem) -> Unit)? = null,
    onFilterLongClick: ((ZettaFilterChipItem) -> Unit)? = null,
    trailingFilterContent: (@Composable () -> Unit)? = null,
    floatingBottomOverlay: (@Composable () -> Unit)? = null,
    isLoading: Boolean = false,
    isLoadingMore: Boolean = false,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    hasNextPage: Boolean = false,
    onLoadMore: (() -> Unit)? = null,
    errorMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    @DrawableRes emptyIconRes: Int = R.drawable.ic_round_import_contacts_24,
    emptyMessage: String = "No titles found.",
    emptyActionLabel: String? = null,
    onEmptyAction: (() -> Unit)? = null,
    includeBottomNavPadding: Boolean = true,
    extraBottomInsetPx: Int = 0,
    headerContent: (@Composable () -> Unit)? = null,
    gridSectionTitle: String? = null,
    onItemClick: ((Media) -> Unit)? = null,
    onItemLongClick: ((Media) -> Unit)? = null,
    listItemContent: (@Composable (Media) -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = maxOf(
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        with(density) { extraBottomInsetPx.toDp() },
    )
    val safeColumns = columns.coerceAtLeast(1)

    var topBarHeightPx by remember { mutableIntStateOf(0) }
    val showTopBar = title != null
    val resolvedTopPadding = if (showTopBar) {
        with(density) { topBarHeightPx.toDp() }.coerceAtLeast(
            statusBarTop + if (largeTitle) ZettaTokens.Spacing.TopBarLargeMinHeight else ZettaTokens.Spacing.TopBarHeight,
        )
    } else {
        statusBarTop
    }
    val overlayExtra = if (floatingBottomOverlay != null) 56.dp else 0.dp
    val bottomPadding = if (includeBottomNavPadding) {
        ZettaTokens.Spacing.NavBarHeight +
            ZettaTokens.Spacing.NavBarBottomPadding * 2 +
            navBarBottom +
            ZettaTokens.Spacing.Xl +
            overlayExtra
    } else {
        navBarBottom + ZettaTokens.Spacing.Xl + overlayExtra
    }

    val isScrolled by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 12
        }
    }

    if (onLoadMore != null && hasNextPage) {
        LaunchedEffect(gridState, items.size, isLoadingMore, hasNextPage) {
            snapshotFlow {
                val layoutInfo = gridState.layoutInfo
                val total = layoutInfo.totalItemsCount
                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                total > 0 && lastVisible >= (total - safeColumns * 2).coerceAtLeast(0)
            }.collect { nearEnd ->
                if (nearEnd && hasNextPage && !isLoadingMore && !isLoading && items.isNotEmpty()) {
                    onLoadMore()
                }
            }
        }
    }

    val content: @Composable () -> Unit = {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(safeColumns),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = ZettaTokens.Spacing.ScreenHorizontal,
                    end = ZettaTokens.Spacing.ScreenHorizontal,
                    top = resolvedTopPadding + ZettaTokens.Spacing.Sm,
                    bottom = bottomPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm + 2.dp),
                verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Md),
            ) {
                if (headerContent != null) {
                    item(
                        key = "zetta_grid_header",
                        span = { GridItemSpan(safeColumns) },
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            headerContent()
                        }
                    }
                }

                if ((filters.isNotEmpty() || trailingFilterContent != null) && onFilterClick != null) {
                    item(
                        key = "zetta_grid_filters",
                        span = { GridItemSpan(safeColumns) },
                    ) {
                        ZettaFilterChipRow(
                            filters = filters,
                            onFilterClick = onFilterClick,
                            onFilterLongClick = onFilterLongClick,
                            trailingContent = trailingFilterContent,
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    item(
                        key = "zetta_grid_error",
                        span = { GridItemSpan(safeColumns) },
                    ) {
                        ZettaErrorBanner(
                            message = errorMessage,
                            onRetry = { onRetry?.invoke() },
                            modifier = Modifier.padding(horizontal = 0.dp),
                        )
                    }
                }

                if (!gridSectionTitle.isNullOrBlank()) {
                    item(
                        key = "zetta_grid_section_title",
                        span = { GridItemSpan(safeColumns) },
                    ) {
                        Text(
                            text = gridSectionTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = ZettaTokens.Spacing.Xs),
                        )
                    }
                }

                when {
                    isLoading && items.isEmpty() -> {
                        items(
                            count = safeColumns * 4,
                            key = { "zetta_grid_skeleton_$it" },
                        ) {
                            ZettaGridSkeletonCard()
                        }
                    }
                    items.isEmpty() -> {
                        item(
                            key = "zetta_grid_empty",
                            span = { GridItemSpan(safeColumns) },
                        ) {
                            ZettaEmptyStateCard(
                                iconRes = emptyIconRes,
                                message = emptyMessage,
                                actionLabel = emptyActionLabel,
                                onAction = onEmptyAction,
                                modifier = Modifier.padding(
                                    horizontal = 0.dp,
                                    vertical = ZettaTokens.Spacing.Lg,
                                ),
                            )
                        }
                    }
                    else -> {
                        val keys = items.uniqueKeys { it.id }
                        itemsIndexed(
                            items = items,
                            key = { index, _ -> keys[index] },
                        ) { _, media ->
                            if (safeColumns == 1 && listItemContent != null) {
                                listItemContent(media)
                            } else {
                                ZettaPosterCard(
                                    media = media,
                                    cardWidth = Dp.Unspecified,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        if (onItemClick != null) onItemClick(media)
                                        else openZettaMediaDetails(context, media)
                                    },
                                    onLongClick = onItemLongClick?.let { handler -> { handler(media) } },
                                )
                            }
                        }
                    }
                }

                if (isLoadingMore) {
                    item(
                        key = "zetta_grid_loading_more",
                        span = { GridItemSpan(safeColumns) },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = ZettaTokens.Spacing.Lg),
                            contentAlignment = Alignment.Center,
                        ) {
                            ProgressSpinner(Modifier.size(28.dp), strokeWidth = 3.dp)
                        }
                    }
                }
            }

            if (showTopBar) {
                ZettaTopBar(
                    title = title,
                    subtitle = subtitle,
                    largeTitle = largeTitle,
                    onBack = onBack,
                    scrolled = isScrolled,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(2f)
                        .onSizeChanged { topBarHeightPx = it.height },
                    actions = topBarActions,
                )
            }

            if (floatingBottomOverlay != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(3f)
                        .padding(
                            bottom = navBarBottom + ZettaTokens.Spacing.NavBarBottomPadding,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    floatingBottomOverlay()
                }
            }
        }
    }

    if (onRefresh != null) {
        AppPullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = modifier.fillMaxSize(),
        ) {
            content()
        }
    } else {
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ZettaFilterChipRow(
    filters: List<ZettaFilterChipItem>,
    onFilterClick: (ZettaFilterChipItem) -> Unit,
    modifier: Modifier = Modifier,
    onFilterLongClick: ((ZettaFilterChipItem) -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
        contentPadding = PaddingValues(vertical = ZettaTokens.Spacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(items = filters, key = { it.id }) { chip ->
            val containerColor = if (chip.selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val contentColor = if (chip.selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            val borderColor = if (chip.selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            }
            Surface(
                color = containerColor,
                shape = ZettaTokens.Shapes.Pill,
                modifier = Modifier
                    .clip(ZettaTokens.Shapes.Pill)
                    .border(1.dp, borderColor, ZettaTokens.Shapes.Pill)
                    .combinedClickable(
                        onClick = { onFilterClick(chip) },
                        onLongClick = if (onFilterLongClick != null) {
                            { onFilterLongClick(chip) }
                        } else null,
                    ),
            ) {
                Text(
                    text = chip.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (chip.selected) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = contentColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        if (trailingContent != null) {
            item(key = "zetta_grid_filter_trailing") {
                trailingContent()
            }
        }
    }
}

@Composable
private fun ZettaGridSkeletonCard(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(ZettaTokens.Shapes.Cover)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .height(12.dp)
                .clip(ZettaTokens.Shapes.Badge)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .height(10.dp)
                .clip(ZettaTokens.Shapes.Badge)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
    }
}
