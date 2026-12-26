package ani.dantotsu.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ani.dantotsu.R
import ani.dantotsu.ui.components.ZettaFilterChipItem
import ani.dantotsu.ui.components.ZettaFloatingCategoryBar
import ani.dantotsu.ui.components.ZettaMediaCategory
import ani.dantotsu.ui.components.ZettaMediaGridScreen
import ani.dantotsu.ui.design.ZettaTokens

/**
 * Zetta Search screen matching `docs/referensi/04-nuvio-search.jpg`:
 * - Large "Search" title via [ZettaTopBar] (scrolled glass only)
 * - Rounded search input bar with clear button & keyboard search action
 * - Clean search history chips when query is empty
 * - "Discover" section heading with scrollable Manga/Novel-only filter chips
 * - Shared 3-column [ZettaMediaGridScreen] with infinite paging & states
 */
@Composable
fun ZettaSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onClearQuery: () -> Unit,
    onBack: () -> Unit,
    onOpenFilters: () -> Unit,
    history: List<String>,
    onHistoryClick: (String) -> Unit,
    onClearHistory: () -> Unit,
    items: List<Media>,
    filters: List<ZettaFilterChipItem>,
    onFilterClick: (ZettaFilterChipItem) -> Unit,
    selectedCategory: ZettaMediaCategory,
    onCategorySelect: (ZettaMediaCategory) -> Unit,
    sectionTitle: String,
    sourceLabel: String? = null,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasNextPage: Boolean,
    onLoadMore: () -> Unit,
    errorMessage: String?,
    onRetry: () -> Unit,
    onItemClick: (Media) -> Unit,
    onItemLongClick: (Media) -> Unit,
    showAdult: Boolean = false,
    onToggleAdult: (() -> Unit)? = null,
    bottomInsetPx: Int = 0,
) {
    val gridState = rememberLazyGridState()
    val keyboard = LocalSoftwareKeyboardController.current

    ZettaMediaGridScreen(
        items = items,
        title = stringResource(R.string.search),
        largeTitle = true,
        onBack = onBack,
        topBarActions = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onToggleAdult != null) {
                    val bgColor = if (showAdult) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val borderColor = if (showAdult) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    }
                    val contentColor = if (showAdult) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(ZettaTokens.Shapes.Pill)
                            .background(bgColor)
                            .border(width = 1.dp, color = borderColor, shape = ZettaTokens.Shapes.Pill)
                            .clickable(onClick = onToggleAdult)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "18+",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = contentColor,
                            maxLines = 1,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(onClick = onOpenFilters),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_round_filter_alt_24),
                        contentDescription = stringResource(R.string.filter),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
        columns = 3,
        gridState = gridState,
        filters = filters,
        onFilterClick = onFilterClick,
        floatingBottomOverlay = {
            ZettaFloatingCategoryBar(
                selected = selectedCategory,
                onSelect = onCategorySelect,
            )
        },
        isLoading = isLoading,
        isLoadingMore = isLoadingMore,
        hasNextPage = hasNextPage,
        onLoadMore = onLoadMore,
        errorMessage = errorMessage,
        onRetry = onRetry,
        emptyIconRes = R.drawable.ic_round_search_24,
        emptyMessage = if (query.isBlank()) {
            "Discover manga, manhwa, manhua, and novels."
        } else {
            "No results found for \"$query\"."
        },
        emptyActionLabel = if (query.isNotBlank()) "Clear search" else "Retry",
        onEmptyAction = {
            if (query.isNotBlank()) onClearQuery() else onRetry()
        },
        includeBottomNavPadding = false,
        extraBottomInsetPx = bottomInsetPx,
        headerContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Md),
            ) {
                // Rounded search input field matching 04-nuvio-search.jpg
                ZettaSearchInputBar(
                    query = query,
                    placeholder = "Search manga, manhwa, novels...",
                    onQueryChange = onQueryChange,
                    onSearch = {
                        keyboard?.hide()
                        onSubmitSearch()
                    },
                    onClear = onClearQuery,
                )

                // Search history chips (shown when query is blank and history exists)
                if (query.isBlank() && history.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Xs),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Recent",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(ZettaTokens.Shapes.Chip)
                                    .clickable(onClick = onClearHistory)
                                    .padding(horizontal = ZettaTokens.Spacing.Sm, vertical = 2.dp),
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
                            contentPadding = PaddingValues(vertical = 2.dp),
                        ) {
                            items(items = history.take(10), key = { "sh_$it" }) { term ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = ZettaTokens.Shapes.Pill,
                                    modifier = Modifier
                                        .clip(ZettaTokens.Shapes.Pill)
                                        .clickable {
                                            keyboard?.hide()
                                            onHistoryClick(term)
                                        },
                                ) {
                                    Text(
                                        text = term,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // "Discover" / "Results" heading
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = sectionTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    if (!sourceLabel.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        onItemClick = onItemClick,
        onItemLongClick = onItemLongClick,
    )
}

@Composable
private fun ZettaSearchInputBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(ZettaTokens.Shapes.Card)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                shape = ZettaTokens.Shapes.Card,
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_round_search_24),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "×",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
