package ani.dantotsu.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import ani.dantotsu.FadingEdgeRecyclerView
import ani.dantotsu.FeatureFlags
import ani.dantotsu.R
import ani.dantotsu.media.Media
import ani.dantotsu.media.MediaAdaptor
import ani.dantotsu.media.MediaListDialogSmallFragment
import ani.dantotsu.notifications.subscription.SubscriptionStore
import ani.dantotsu.others.SkeletonView
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.ui.components.AppPullToRefreshBox
import ani.dantotsu.ui.components.ProgressSpinner
import ani.dantotsu.ui.components.ZettaFloatingCategoryBar
import ani.dantotsu.ui.components.ZettaMediaCategory
import ani.dantotsu.ui.components.ZettaTopBar
import ani.dantotsu.ui.components.fadeEdges
import ani.dantotsu.ui.components.matchesZettaCategory
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.theme.PoppinsFamily

/** One media row on the home page: loading skeleton, empty state, or a horizontal list. */
class HomeMediaRow(
    val title: String,
    @DrawableRes val emptyIcon: Int,
    @StringRes val emptyText: Int,
    @StringRes val browseText: Int? = null,
    val onBrowse: (() -> Unit)? = null,
) {
    var visible by mutableStateOf(true)
    var loading by mutableStateOf(true)
    var empty by mutableStateOf(false)
    var adapter by mutableStateOf<MediaAdaptor?>(null)
    var media: ArrayList<Media>? = null

    /** Goes up whenever [media] changes, so Compose lists recompose cleanly. */
    var mediaTick by mutableIntStateOf(0)
    var onMore: () -> Unit = {}
    var onTitleLongClick: (() -> Unit)? = null
    var onEndReached: (() -> Unit)? = null

    fun submit(list: ArrayList<Media>, activity: FragmentActivity) {
        val current = adapter
        if (current != null && current.type == 0 && current.mediaList === list) {
            current.notifyDataSetChanged()
        } else {
            adapter = MediaAdaptor(0, list, activity)
        }
        media = list
        mediaTick++
    }

    fun submitDirect(list: ArrayList<Media>) {
        media = list
        mediaTick++
    }
}

class HomeScreenState(hiddenTitle: String) {
    var userName by mutableStateOf("")
    var showEpisodes by mutableStateOf(true)
    var episodes by mutableStateOf("")
    var chapters by mutableStateOf("")
    var notificationCount by mutableIntStateOf(0)
    var notificationVisible by mutableStateOf(false)
    var bannerUrl by mutableStateOf<String?>(null)
    var bannerTick by mutableIntStateOf(0)
    var avatarTick by mutableIntStateOf(0)
    var userLoaded by mutableStateOf(false)
    var userDataLoading by mutableStateOf(true)

    var animeListLabel by mutableIntStateOf(R.string.anime_list)
    var animeListVisible by mutableStateOf(false)
    var animeListImage by mutableStateOf("https://bit.ly/31bsIHq")
    var mangaListImage by mutableStateOf("https://bit.ly/2ZGfcuG")

    var rateLimitVisible by mutableStateOf(false)
    var rateLimitProgress by mutableStateOf(false)
    var rateLimitText by mutableStateOf("")
    var offlineError by mutableStateOf<String?>(null)

    var refreshing by mutableStateOf(false)
    var empty by mutableStateOf(false)
    var emptyTick by mutableIntStateOf(0)

    /** Legacy/user-list rows indexed 0..8 (anime indices 0,1,2,8 are gated by [FeatureFlags.ANIME_ENABLED]). */
    var rows: List<HomeMediaRow?> = emptyList()
    var order by mutableStateOf((0 until 9).toList())
    var shown by mutableStateOf(List(9) { true })

    /** Zetta discovery rows. */
    val recentlyUpdatedMangaRow = HomeMediaRow("Recently Updated Manga", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val recentlyUpdatedManhwaRow = HomeMediaRow("Recently Updated Manhwa", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val recentlyUpdatedNovelRow = HomeMediaRow("Recently Updated Novels", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val trendingRow = HomeMediaRow("Trending", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val trendingMangaRow = HomeMediaRow("Popular Manga", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val trendingManhwaRow = HomeMediaRow("Popular Manhwa", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val trendingManhuaRow = HomeMediaRow("Trending Manhua", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val trendingNovelRow = HomeMediaRow("Popular Novels", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val topRatedMangaRow = HomeMediaRow("Top Rated Manga", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val topRatedManhwaRow = HomeMediaRow("Top Rated Manhwa", R.drawable.ic_round_import_contacts_24, R.string.empty)
    val topRatedNovelRow = HomeMediaRow("Top Rated Novels", R.drawable.ic_round_import_contacts_24, R.string.empty)

    val hidden = HomeMediaRow(hiddenTitle, R.drawable.ic_round_import_contacts_24, R.string.empty).also {
        it.visible = false
        it.loading = false
    }

    var statusVisible by mutableStateOf(false)
    var statusLoading by mutableStateOf(true)
    var statusAdapter by mutableStateOf<RecyclerView.Adapter<*>?>(null)

    var onAnimeList: () -> Unit = {}
    var onMangaList: () -> Unit = {}
    var onSearch: () -> Unit = {}
    var onSettings: () -> Unit = {}
    var onProfile: () -> Unit = {}
    var onRefresh: () -> Unit = {}
    var onDantotsuClick: () -> Unit = {}
    var onBottomEdge: (Boolean) -> Unit = {}
    var onHiddenMore: () -> Unit = {}
}

@Composable
internal fun StatusSection(state: HomeScreenState, visible: Boolean) {
    if (!visible || !state.statusVisible) return
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = ZettaTokens.Spacing.Sm),
    ) {
        val adapter = state.statusAdapter
        if (state.statusLoading || adapter == null) {
            AndroidView({ SkeletonView(it).apply { tag = "circles" } }, Modifier.fillMaxWidth())
        } else {
            AndroidView(
                factory = { ctx ->
                    FadingEdgeRecyclerView(ctx).apply {
                        fadeEdges(horizontal = true)
                        layoutManager = LinearLayoutManager(ctx, LinearLayoutManager.HORIZONTAL, false)
                        clipToPadding = false
                        val pad = (16 * ctx.resources.displayMetrics.density).toInt()
                        setPadding(pad, 0, pad, 0)
                    }
                },
                update = { if (it.adapter !== adapter) it.adapter = adapter },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Banner(text: String, progress: Boolean) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = ZettaTokens.Shapes.Cover,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZettaTokens.Spacing.ScreenHorizontal, vertical = ZettaTokens.Spacing.Xs),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (progress) ProgressSpinner(Modifier.padding(end = 10.dp).size(16.dp), strokeWidth = 2.dp)
            Text(
                text,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ZettaMediaRowSection(
    row: HomeMediaRow,
    visible: Boolean = true,
    useSeeAllLabel: Boolean = true,
    isContinueRow: Boolean = false,
    isRankedRow: Boolean = false,
    hideIfEmpty: Boolean = false,
    itemsOverride: List<Media>? = null,
    titleOverride: String? = null,
) {
    if (!visible || !row.visible) return
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val tick = row.mediaTick
    val items = remember(row.media, tick, itemsOverride) {
        itemsOverride ?: row.media.orEmpty().toList()
    }

    if (!row.loading && items.isEmpty() && (hideIfEmpty || row.empty && row.browseText == null)) {
        if (hideIfEmpty) return
    }

    val openLongClick: (Media) -> Unit = { media ->
        if (activity != null && !media.isSkeleton && activity.supportFragmentManager.findFragmentByTag("list") == null) {
            MediaListDialogSmallFragment.newInstance(media)
                .show(activity.supportFragmentManager, "list")
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        ZettaSectionHeader(
            title = titleOverride ?: row.title,
            actionLabel = if (useSeeAllLabel && items.isNotEmpty()) "See all" else null,
            showArrow = !useSeeAllLabel && items.isNotEmpty(),
            onAction = if (items.isNotEmpty()) row.onMore else null,
            onLongClick = row.onTitleLongClick,
        )
        when {
            row.loading -> ZettaSkeletonRow(ranked = isRankedRow)
            items.isEmpty() -> ZettaEmptyStateCard(
                iconRes = row.emptyIcon,
                message = stringResource(row.emptyText),
                actionLabel = row.browseText?.let { stringResource(it) },
                onAction = row.onBrowse,
            )
            else -> {
                val listState = rememberLazyListState()
                val onEndReached = row.onEndReached
                if (onEndReached != null) {
                    LaunchedEffect(listState, items.size) {
                        snapshotFlow {
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            lastVisible >= (items.size - 3).coerceAtLeast(0)
                        }.collect { nearEnd ->
                            if (nearEnd) onEndReached()
                        }
                    }
                }
                LazyRow(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = ZettaTokens.Spacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(if (isRankedRow) ZettaTokens.Spacing.Xl else ZettaTokens.Spacing.Md),
                ) {
                    itemsIndexed(
                        items = items,
                        key = { index, item -> "${row.title}_${item.id}_$index" },
                    ) { index, media ->
                        when {
                            isRankedRow -> ZettaRankedTrendingCard(
                                rank = index + 1,
                                media = media,
                                onClick = { openZettaMediaDetails(context, media) },
                                onLongClick = { openLongClick(media) },
                            )
                            isContinueRow -> ZettaContinueCard(
                                media = media,
                                onClick = { openZettaMediaDetails(context, media) },
                                onLongClick = { openLongClick(media) },
                            )
                            else -> ZettaPosterCard(
                                media = media,
                                onClick = { openZettaMediaDetails(context, media) },
                                onLongClick = { openLongClick(media) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZettaHomeTopActions(state: HomeScreenState) {
    val haptics = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { state.onSearch() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_round_search_24),
                contentDescription = stringResource(R.string.search),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Box {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .combinedClickable(
                        onClick = { state.onSettings() },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            state.onProfile()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_round_settings_24),
                    contentDescription = stringResource(R.string.settings),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (state.notificationVisible) {
                NotificationBadge(
                    count = state.notificationCount,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(state: HomeScreenState, bottomInset: Int) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val systemNavBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val extraNavInset = with(density) { bottomInset.toDp() }
    val pillBottomOffset = ZettaTokens.Spacing.NavBarHeight +
        ZettaTokens.Spacing.NavBarBottomPadding * 2 +
        systemNavBottom +
        extraNavInset +
        ZettaTokens.Spacing.Xs
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    val topBarHeight = with(density) { topBarHeightPx.toDp() }.coerceAtLeast(
        statusBarTop + ZettaTokens.Spacing.TopBarLargeMinHeight,
    )
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 12 }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollForward }.collect { state.onBottomEdge(!it) }
    }

    val continueReadingRow = state.rows.getOrNull(3)
    val favMangaRow = state.rows.getOrNull(4)
    val plannedMangaRow = state.rows.getOrNull(5)
    val recommendedRow = state.rows.getOrNull(6)

    var selectedCategory by rememberSaveable { mutableStateOf(ZettaMediaCategory.MANGA) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var allowAdult by remember { mutableStateOf(PrefManager.getVal<Boolean>(PrefName.AdultOnly)) }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                allowAdult = PrefManager.getVal(PrefName.AdultOnly)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 1. Trending (feeds the numbered 1 2 3 row & empty-library fallback for the Hero Carousel)
    val trendingTick = state.trendingRow.mediaTick +
        state.trendingMangaRow.mediaTick +
        state.trendingManhwaRow.mediaTick +
        state.trendingManhuaRow.mediaTick +
        state.trendingNovelRow.mediaTick
    val filteredTrending = remember(
        state.trendingRow.media,
        state.trendingMangaRow.media,
        state.trendingManhwaRow.media,
        state.trendingManhuaRow.media,
        state.trendingNovelRow.media,
        trendingTick,
        selectedCategory,
        allowAdult,
    ) {
        when (selectedCategory) {
            ZettaMediaCategory.MANGA -> (
                state.trendingRow.media.orEmpty().filter { it.matchesZettaCategory(ZettaMediaCategory.MANGA) } +
                    state.trendingMangaRow.media.orEmpty().filter { it.matchesZettaCategory(ZettaMediaCategory.MANGA) }
                ).distinctBy { it.id }
            ZettaMediaCategory.MANHWA -> (
                state.trendingRow.media.orEmpty().filter { it.matchesZettaCategory(ZettaMediaCategory.MANHWA) } +
                    state.trendingManhwaRow.media.orEmpty().filter { it.matchesZettaCategory(ZettaMediaCategory.MANHWA) }
                ).distinctBy { it.id }
            ZettaMediaCategory.MANHUA -> (
                state.trendingRow.media.orEmpty().filter { it.matchesZettaCategory(ZettaMediaCategory.MANHUA) } +
                    state.trendingManhuaRow.media.orEmpty().filter { it.matchesZettaCategory(ZettaMediaCategory.MANHUA) }
                ).distinctBy { it.id }
            ZettaMediaCategory.NOVEL -> (
                state.trendingNovelRow.media.orEmpty().filter { it.matchesZettaCategory(ZettaMediaCategory.NOVEL) } +
                    state.trendingRow.media.orEmpty().filter { it.matchesZettaCategory(ZettaMediaCategory.NOVEL) }
                ).distinctBy { it.id }
        }
            .filter { !it.isSkeleton && (FeatureFlags.ANIME_ENABLED || it.manga != null) && (allowAdult || !it.isAdult) }
    }

    // 2. Continue Reading (filtered to the selected category; hidden if empty)
    val continueTick = continueReadingRow?.mediaTick ?: 0
    val filteredContinue = remember(continueReadingRow?.media, continueTick, selectedCategory) {
        continueReadingRow?.media.orEmpty().filter { it.matchesZettaCategory(selectedCategory) }
    }

    // 3. Following rows: deduplicated against Trending so consecutive rows don't repeat the same cards
    val trendingIds = remember(filteredTrending) { filteredTrending.mapTo(mutableSetOf()) { it.id } }

    val topRatedRow = when (selectedCategory) {
        ZettaMediaCategory.MANGA -> state.topRatedMangaRow
        ZettaMediaCategory.MANHWA -> state.topRatedManhwaRow
        ZettaMediaCategory.MANHUA -> state.topRatedManhwaRow
        ZettaMediaCategory.NOVEL -> state.topRatedNovelRow
    }
    val filteredTopRated = remember(topRatedRow.media, topRatedRow.mediaTick, trendingIds, selectedCategory, allowAdult) {
        val raw = topRatedRow.media.orEmpty().filter {
            !it.isSkeleton &&
                (FeatureFlags.ANIME_ENABLED || it.manga != null) &&
                (allowAdult || !it.isAdult) &&
                it.matchesZettaCategory(selectedCategory)
        }
        val deduped = raw.filter { it.id !in trendingIds }.distinctBy { it.id }
        deduped.ifEmpty { raw.distinctBy { it.id } }
    }
    val topRatedIds = remember(filteredTopRated) { filteredTopRated.mapTo(mutableSetOf()) { it.id } }

    val popularRow = when (selectedCategory) {
        ZettaMediaCategory.MANGA -> state.trendingMangaRow
        ZettaMediaCategory.MANHWA -> state.trendingManhwaRow
        ZettaMediaCategory.MANHUA -> state.trendingManhuaRow
        ZettaMediaCategory.NOVEL -> state.trendingNovelRow
    }
    val filteredPopular = remember(popularRow.media, popularRow.mediaTick, trendingIds, topRatedIds, selectedCategory, allowAdult) {
        val raw = popularRow.media.orEmpty().filter {
            !it.isSkeleton &&
                (FeatureFlags.ANIME_ENABLED || it.manga != null) &&
                (allowAdult || !it.isAdult) &&
                it.matchesZettaCategory(selectedCategory)
        }
        raw.filter { it.id !in trendingIds && it.id !in topRatedIds }.distinctBy { it.id }
    }

    val filteredPlanned = remember(plannedMangaRow?.media, plannedMangaRow?.mediaTick, selectedCategory) {
        plannedMangaRow?.media.orEmpty().filter { it.matchesZettaCategory(selectedCategory) }
    }
    val plannedTitle = when (selectedCategory) {
        ZettaMediaCategory.MANGA -> "Planned Manga"
        ZettaMediaCategory.MANHWA -> "Planned Manhwa"
        ZettaMediaCategory.MANHUA -> "Planned Manhua"
        ZettaMediaCategory.NOVEL -> "Planned Novel"
    }
    val filteredFav = remember(favMangaRow?.media, favMangaRow?.mediaTick, selectedCategory) {
        favMangaRow?.media.orEmpty().filter { it.matchesZettaCategory(selectedCategory) }
    }
    val filteredRecommended = remember(recommendedRow?.media, recommendedRow?.mediaTick, selectedCategory) {
        recommendedRow?.media.orEmpty().filter { it.matchesZettaCategory(selectedCategory) }
    }

    // Hero Carousel: strictly Library items (Continue Reading, Favorites, Planned) for the selected category.
    // Prioritizes items with actual new chapter releases:
    //   1. Cached chapter-update notifications (sorted by latest detected release timestamp)
    //   2. Items appearing in MangaBaka's latest-releases feed for this category
    //   3. Items where available chapters exceed userProgress (totalChapters > userProgress)
    // Falls back smoothly to Library items sorted by latest metadata/user timestamp,
    // and to filteredTrending only when the Library is empty for the selected category.
    val recentCategoryRow = when (selectedCategory) {
        ZettaMediaCategory.MANGA -> state.recentlyUpdatedMangaRow
        ZettaMediaCategory.MANHWA -> state.recentlyUpdatedManhwaRow
        ZettaMediaCategory.MANHUA -> state.recentlyUpdatedManhwaRow
        ZettaMediaCategory.NOVEL -> state.recentlyUpdatedNovelRow
    }
    val (libraryHeroItems, heroNewChapterBadges) = remember(
        continueReadingRow?.media,
        continueTick,
        plannedMangaRow?.media,
        plannedMangaRow?.mediaTick,
        favMangaRow?.media,
        favMangaRow?.mediaTick,
        recentCategoryRow.media,
        recentCategoryRow.mediaTick,
        selectedCategory,
        allowAdult,
    ) {
        val notificationTimes = runCatching {
            PrefManager.getNullableVal<List<SubscriptionStore>>(
                PrefName.SubscriptionNotificationStore,
                null,
            )
        }.getOrNull()
            .orEmpty()
            .groupBy { it.mediaId }
            .mapValues { (_, list) -> list.maxOfOrNull { it.time } ?: 0L }

        val recentRankById = recentCategoryRow.media.orEmpty()
            .filter { !it.isSkeleton && (FeatureFlags.ANIME_ENABLED || it.manga != null) }
            .mapIndexed { idx, media -> media.id to idx }
            .toMap()

        val combined = buildList {
            addAll(continueReadingRow?.media.orEmpty())
            addAll(favMangaRow?.media.orEmpty())
            addAll(plannedMangaRow?.media.orEmpty())
        }

        val entries = combined
            .filter {
                !it.isSkeleton &&
                    (FeatureFlags.ANIME_ENABLED || it.manga != null) &&
                    (allowAdult || !it.isAdult) &&
                    it.matchesZettaCategory(selectedCategory)
            }
            .distinctBy { it.id }
            .map { media ->
                val notificationTime = notificationTimes[media.id] ?: 0L
                val hasNotification = notificationTime > 0L
                val recentRank = recentRankById[media.id] ?: Int.MAX_VALUE
                val isRecentlyReleased = recentRank != Int.MAX_VALUE
                val totalChapters = zettaTotalChapters(media)
                val userProgress = (media.userProgress ?: 0).coerceAtLeast(0)
                val newChaptersCount = if (totalChapters != null && totalChapters > userProgress) {
                    totalChapters - userProgress
                } else {
                    0
                }
                val hasUnreadNew = newChaptersCount > 0 && (userProgress > 0 || hasNotification || isRecentlyReleased)
                val hasNewChapter = hasNotification || hasUnreadNew || isRecentlyReleased
                val badgeLabel = when {
                    newChaptersCount == 1 && totalChapters != null && (userProgress > 0 || hasNotification) ->
                        "Ch. $totalChapters available"
                    newChaptersCount > 1 && (userProgress > 0 || hasNotification) ->
                        "$newChaptersCount new"
                    hasNotification || isRecentlyReleased ->
                        "NEW CH"
                    else -> null
                }
                Triple(
                    media,
                    longArrayOf(
                        if (hasNewChapter) 1L else 0L,
                        notificationTime,
                        -recentRank.toLong(),
                        if (hasNewChapter && userProgress > 0 && newChaptersCount > 0) 1L else 0L,
                        media.userUpdatedAt ?: 0L,
                    ),
                    badgeLabel,
                )
            }

        val sorted = entries.sortedWith(
            compareByDescending<Triple<Media, LongArray, String?>> { it.second[0] }
                .thenByDescending { it.second[1] }
                .thenByDescending { it.second[2] }
                .thenByDescending { it.second[3] }
                .thenByDescending { it.second[4] },
        ).take(8)

        val badges = buildMap {
            for ((media, _, badge) in sorted) {
                if (badge != null) put(media.id, badge)
            }
        }
        sorted.map { it.first } to badges
    }

    val heroItems = remember(libraryHeroItems, filteredTrending, allowAdult) {
        libraryHeroItems.ifEmpty {
            filteredTrending
                .filter { !it.isSkeleton && (FeatureFlags.ANIME_ENABLED || it.manga != null) && (allowAdult || !it.isAdult) }
                .distinctBy { it.id }
                .take(6)
        }
    }
    val hasHero = heroItems.isNotEmpty()
    val context = LocalContext.current
    val bgColor = MaterialTheme.colorScheme.background

    val allDiscoveryEmpty = !state.trendingRow.loading &&
        !state.trendingMangaRow.loading &&
        !state.trendingManhwaRow.loading &&
        !state.trendingManhuaRow.loading &&
        !state.trendingNovelRow.loading &&
        !state.topRatedMangaRow.loading &&
        !state.topRatedManhwaRow.loading &&
        !state.topRatedNovelRow.loading &&
        heroItems.isEmpty() &&
        filteredTrending.isEmpty() &&
        filteredContinue.isEmpty() &&
        filteredTopRated.isEmpty() &&
        filteredRecommended.isEmpty()

    AppPullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = { state.onRefresh() },
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = if (hasHero) 0.dp else topBarHeight + ZettaTokens.Spacing.Sm,
                    bottom = pillBottomOffset + 56.dp + ZettaTokens.Spacing.Xl,
                ),
                verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Xl),
            ) {
                // 1. Hero Carousel (Recently Updated)
                if (hasHero) {
                    item(key = "hero_carousel_${selectedCategory.name}") {
                        ZettaHeroCarousel(
                            items = heroItems,
                            topInset = topBarHeight,
                            newChapterBadges = if (libraryHeroItems.isNotEmpty()) heroNewChapterBadges else emptyMap(),
                            onItemClick = { media -> openZettaMediaDetails(context, media) },
                        )
                    }
                }

                if (state.rateLimitVisible) {
                    item(key = "rate_limit") {
                        Banner(state.rateLimitText, state.rateLimitProgress)
                    }
                }

                state.offlineError?.let { errorMsg ->
                    item(key = "offline_error") {
                        ZettaErrorBanner(
                            message = errorMsg,
                            onRetry = { state.onRefresh() },
                        )
                    }
                }

                if (FeatureFlags.ANIME_ENABLED && state.statusVisible) {
                    item(key = "status_stories") {
                        StatusSection(state, state.shown.getOrElse(7) { true })
                    }
                }

                if (state.hidden.visible) {
                    item(key = "hidden") {
                        ZettaMediaRowSection(
                            row = state.hidden,
                            useSeeAllLabel = true,
                        )
                    }
                }

                // 2. Numbered Trending row (1 2 3 ...) for the selected category
                item(key = "ranked_trending_${selectedCategory.name}") {
                    ZettaMediaRowSection(
                        row = state.trendingRow,
                        isRankedRow = true,
                        useSeeAllLabel = true,
                        hideIfEmpty = false,
                        itemsOverride = filteredTrending,
                    )
                }

                // 3. Continue Reading carousel (filtered by selected category; hidden if empty)
                if (continueReadingRow != null && state.shown.getOrElse(3) { true }) {
                    if (continueReadingRow.loading || filteredContinue.isNotEmpty()) {
                        item(key = "continue_reading_${selectedCategory.name}") {
                            ZettaMediaRowSection(
                                row = continueReadingRow,
                                isContinueRow = true,
                                useSeeAllLabel = true,
                                hideIfEmpty = true,
                                itemsOverride = filteredContinue,
                            )
                        }
                    }
                }

                // 4. Following distinct rows (deduplicated against Trending)
                if (topRatedRow.loading || filteredTopRated.isNotEmpty()) {
                    item(key = "top_rated_${selectedCategory.name}") {
                        ZettaMediaRowSection(
                            row = topRatedRow,
                            useSeeAllLabel = true,
                            hideIfEmpty = true,
                            itemsOverride = filteredTopRated,
                        )
                    }
                }

                if (filteredPopular.isNotEmpty()) {
                    item(key = "popular_${selectedCategory.name}") {
                        ZettaMediaRowSection(
                            row = popularRow,
                            useSeeAllLabel = true,
                            hideIfEmpty = true,
                            itemsOverride = filteredPopular,
                        )
                    }
                }

                // Strictly gated anime rows (hidden when FeatureFlags.ANIME_ENABLED == false)
                if (FeatureFlags.ANIME_ENABLED) {
                    listOf(0, 1, 2, 8).forEach { idx ->
                        val row = state.rows.getOrNull(idx)
                        if (row != null && state.shown.getOrElse(idx) { true }) {
                            item(key = "anime_row_$idx") {
                                ZettaMediaRowSection(row = row, useSeeAllLabel = true)
                            }
                        }
                    }
                }

                // User's manga library & recommendations (filtered by selected category)
                if (plannedMangaRow != null && state.shown.getOrElse(5) { true } && filteredPlanned.isNotEmpty()) {
                    item(key = "planned_${selectedCategory.name}") {
                        ZettaMediaRowSection(
                            row = plannedMangaRow,
                            useSeeAllLabel = true,
                            hideIfEmpty = true,
                            itemsOverride = filteredPlanned,
                            titleOverride = plannedTitle,
                        )
                    }
                }
                if (favMangaRow != null && state.shown.getOrElse(4) { true } && filteredFav.isNotEmpty()) {
                    item(key = "fav_manga") {
                        ZettaMediaRowSection(
                            row = favMangaRow,
                            useSeeAllLabel = true,
                            itemsOverride = filteredFav,
                        )
                    }
                }
                if (recommendedRow != null && state.shown.getOrElse(6) { true }) {
                    if (recommendedRow.loading || filteredRecommended.isNotEmpty()) {
                        item(key = "recommended") {
                            ZettaMediaRowSection(
                                row = recommendedRow,
                                useSeeAllLabel = true,
                                hideIfEmpty = true,
                                itemsOverride = filteredRecommended,
                            )
                        }
                    }
                }

                if (state.empty || allDiscoveryEmpty) {
                    item(key = "home_empty") {
                        ZettaEmptyStateCard(
                            iconRes = R.drawable.ic_round_import_contacts_24,
                            message = if (state.offlineError != null) {
                                "Couldn't load your reading feed. Check your connection and try again."
                            } else {
                                "Nothing to show for ${selectedCategory.label} yet. Try another category or refresh."
                            },
                            actionLabel = if (state.offlineError != null) "Retry" else stringResource(R.string.browse_manga),
                            onAction = {
                                if (state.offlineError != null) state.onRefresh() else state.onSearch()
                            },
                        )
                    }
                }
            }

            // Subtle top gradient scrim behind ZettaTopBar when positioned over the Hero Carousel
            if (hasHero && !isScrolled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(topBarHeight + 40.dp)
                        .align(Alignment.TopCenter)
                        .zIndex(1.5f)
                        .background(
                            Brush.verticalGradient(
                                0.0f to bgColor.copy(alpha = 0.90f),
                                0.62f to bgColor.copy(alpha = 0.56f),
                                1.0f to Color.Transparent,
                            ),
                        ),
                )
            }

            // Floating ZettaTopBar with scrolled glass surface (glass ONLY on floating chrome)
            ZettaTopBar(
                title = "Home",
                largeTitle = true,
                scrolled = isScrolled,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(2f)
                    .onSizeChanged { topBarHeightPx = it.height },
                actions = { ZettaHomeTopActions(state) },
            )

            // Floating category pill bar (Manga | Manhwa | Manhua | Novel) cleanly above ZettaBottomNavBar
            ZettaFloatingCategoryBar(
                selected = selectedCategory,
                onSelect = { selectedCategory = it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(3f)
                    .padding(bottom = pillBottomOffset),
            )
        }
    }
}
