package ani.dantotsu.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import ani.dantotsu.R
import ani.dantotsu.Refresh
import ani.dantotsu.connections.MediaServiceType
import ani.dantotsu.connections.anilist.AniMangaSearchResults
import ani.dantotsu.connections.anilist.Anilist
import ani.dantotsu.connections.anilist.AnilistMangaViewModel
import ani.dantotsu.connections.anilist.getUserId
import ani.dantotsu.connections.mangabaka.MangaBaka
import ani.dantotsu.connections.mangabaka.MangaBakaStack
import ani.dantotsu.connections.mapping.IdMapper
import ani.dantotsu.media.CarouselLogoResolver
import ani.dantotsu.media.GenreActivity
import ani.dantotsu.media.Media
import ani.dantotsu.media.MediaListDialogSmallFragment
import ani.dantotsu.media.MediaListViewActivity
import ani.dantotsu.media.SearchActivity
import ani.dantotsu.media.stacks.StackRow
import ani.dantotsu.media.stacks.StacksActivity
import ani.dantotsu.media.stacks.openStack
import ani.dantotsu.navBarHeight
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.ui.components.ZettaFilterChipItem
import ani.dantotsu.ui.components.ZettaMediaGridScreen
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.theme.DantotsuTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MangaFragment : Fragment() {
    private val isNovel: Boolean
        get() = arguments?.getBoolean(ARG_IS_NOVEL, false) ?: false

    val model: AnilistMangaViewModel by lazy {
        ViewModelProvider(requireActivity())[
            if (isNovel) "manga_vm_novel" else "manga_vm_manga",
            AnilistMangaViewModel::class.java
        ]
    }

    private val popularItems = mutableStateListOf<Media>()
    private var trendingItems by mutableStateOf<List<Media>>(emptyList())
    private var trendingMangaItems by mutableStateOf<List<Media>>(emptyList())
    private var trendingManhwaItems by mutableStateOf<List<Media>>(emptyList())
    private var trendingNovelItems by mutableStateOf<List<Media>>(emptyList())
    private var topRatedItems by mutableStateOf<List<Media>>(emptyList())
    private var latestItems by mutableStateOf<List<Media>>(emptyList())
    private var stacks by mutableStateOf<List<MangaBakaStack>>(emptyList())

    private var isInitialLoading by mutableStateOf(true)
    private var isLoadingMore by mutableStateOf(false)
    private var isRefreshing by mutableStateOf(false)
    private var hasNextPage by mutableStateOf(true)
    private var errorMessage by mutableStateOf<String?>(null)
    private var includeOnList by mutableStateOf(true)
    private var idMapperTick by mutableIntStateOf(0)
    private var selectedFilterId by mutableStateOf("popular")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                DantotsuTheme {
                    MangaBrowseScreen()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        Refresh.activity.remove(this.hashCode())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        includeOnList = PrefManager.getVal(PrefName.PopularMangaList)

        if (model.notSet) {
            model.notSet = false
            model.aniMangaSearchResults = AniMangaSearchResults(
                "MANGA",
                isAdult = false,
                onList = false,
                format = if (isNovel) "NOVEL" else null,
                results = arrayListOf(),
                hasNextPage = true,
                sort = Anilist.sortBy[1]
            )
        } else if (model.aniMangaSearchResults.results.isNotEmpty()) {
            popularItems.clear()
            popularItems.addAll(model.aniMangaSearchResults.results)
            hasNextPage = model.aniMangaSearchResults.hasNextPage
            isInitialLoading = false
        }

        val scope = viewLifecycleOwner.lifecycleScope
        val service = MediaServiceType.current()

        model.getTrending().observe(viewLifecycleOwner) { list ->
            if (list != null) {
                trendingItems = list
                if (PrefManager.getVal(PrefName.CarouselClearLogo)) {
                    scope.launch(Dispatchers.IO) { CarouselLogoResolver.preload(list) }
                }
            }
        }
        if (!isNovel) {
            model.getPopularManga().observe(viewLifecycleOwner) { if (it != null) trendingMangaItems = it }
            model.getPopularManhwa().observe(viewLifecycleOwner) { if (it != null) trendingManhwaItems = it }
        }
        if (isNovel || service != MediaServiceType.MANGABAKA) {
            model.getPopularNovel().observe(viewLifecycleOwner) { if (it != null) trendingNovelItems = it }
        }
        model.getTopRated().observe(viewLifecycleOwner) { if (it != null) topRatedItems = it }
        model.getMostFav().observe(viewLifecycleOwner) { if (it != null) latestItems = it }

        model.getPopular().observe(viewLifecycleOwner) { res ->
            if (res != null) {
                isInitialLoading = false
                isLoadingMore = false
                errorMessage = null
                hasNextPage = res.hasNextPage
                if (res.page <= 1) {
                    model.aniMangaSearchResults = res
                    popularItems.clear()
                    popularItems.addAll(res.results)
                } else {
                    model.aniMangaSearchResults.page = res.page
                    model.aniMangaSearchResults.hasNextPage = res.hasNextPage
                    val existingIds = popularItems.map { it.id }.toSet()
                    val added = res.results.filter { it.id !in existingIds }
                    model.aniMangaSearchResults.results.addAll(added)
                    popularItems.addAll(added)
                }
            }
        }

        IdMapper.mangaLoadedLiveData.observe(viewLifecycleOwner) { loaded ->
            if (loaded == true) idMapperTick++
        }

        setupRefreshObserver()
    }

    override fun onResume() {
        if (!model.loaded) Refresh.activity[this.hashCode()]?.postValue(true)
        super.onResume()
    }

    private fun setupRefreshObserver() {
        val scope = viewLifecycleOwner.lifecycleScope
        var running = false
        val live = Refresh.activity.getOrPut(this.hashCode()) { MutableLiveData(true) }
        live.observe(viewLifecycleOwner) { shouldRefresh ->
            if (!running && shouldRefresh == true) {
                running = true
                scope.launch {
                    withContext(Dispatchers.IO) {
                        if (MediaServiceType.current() == MediaServiceType.ANILIST) {
                            if (Anilist.userid == null) {
                                Anilist.userid = PrefManager.getNullableVal<String>(PrefName.AnilistUserId, null)
                                    ?.toIntOrNull()
                            }
                            getUserId(context) {}
                        }
                    }
                    val pullRefresh = isRefreshing
                    val loadedOk = withContext(Dispatchers.IO) {
                        model.loadAll(
                            onList = includeOnList,
                            forceRefresh = pullRefresh,
                            isNovel = isNovel,
                        )
                    }
                    model.loaded = loadedOk
                    isInitialLoading = false
                    isRefreshing = false
                    errorMessage = if (!loadedOk && popularItems.isEmpty()) {
                        "Offline or unreachable — check your connection and retry."
                    } else {
                        null
                    }
                    live.postValue(false)
                    running = false
                }
            }
        }
    }

    private fun reloadWithSort(sortBy: String) {
        isInitialLoading = true
        errorMessage = null
        popularItems.clear()
        model.aniMangaSearchResults.results.clear()
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            model.loadPopular(
                type = if (isNovel) "NOVEL" else "MANGA",
                sort = sortBy,
                onList = includeOnList,
            )
        }
    }

    private fun loadMore() {
        if (isLoadingMore || !hasNextPage || popularItems.isEmpty()) return
        isLoadingMore = true
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            model.loadNextPage(model.aniMangaSearchResults)
        }
    }

    private fun openSeeAll(list: List<Media>, title: String) {
        MediaListViewActivity.passedMedia = ArrayList(list)
        val intent = Intent(requireContext(), MediaListViewActivity::class.java)
            .putExtra("title", title)
        ContextCompat.startActivity(requireContext(), intent, null)
    }

    @Composable
    private fun MangaBrowseScreen() {
        val context = LocalContext.current
        val service = MediaServiceType.current()
        val showStacks = service == MediaServiceType.MANGABAKA && !isNovel
        val gridState = rememberLazyGridState()
        // Reading idMapperTick triggers recomposition when chapter counts resolve
        idMapperTick

        LaunchedEffect(showStacks) {
            if (showStacks && stacks.isEmpty()) {
                stacks = withContext(Dispatchers.IO) {
                    runCatching { MangaBaka.stacks.browse().stacks }.getOrDefault(emptyList())
                }
            }
        }

        val filters = remember(selectedFilterId, includeOnList, isNovel) {
            buildList {
                add(ZettaFilterChipItem("popular", "Popular", selectedFilterId == "popular"))
                add(ZettaFilterChipItem("score", "Top Score", selectedFilterId == "score"))
                add(ZettaFilterChipItem("releasing", "Releasing", selectedFilterId == "releasing"))
                add(ZettaFilterChipItem("completed", "Completed", selectedFilterId == "completed"))
                if (!isNovel) {
                    add(ZettaFilterChipItem("on_list", if (includeOnList) "On List: On" else "On List: Off", includeOnList))
                }
            }
        }

        val displayedItems by remember(selectedFilterId, popularItems.size, idMapperTick) {
            derivedStateOf {
                when (selectedFilterId) {
                    "releasing" -> popularItems.filter { zettaIsReleasing(it) }
                    "completed" -> popularItems.filter {
                        it.status.equals("FINISHED", ignoreCase = true) ||
                            it.status.equals("COMPLETED", ignoreCase = true)
                    }
                    else -> popularItems.toList()
                }
            }
        }

        val screenTitle = stringResource(if (isNovel) R.string.novel else R.string.manga)
        val gridSectionLabel = stringResource(if (isNovel) R.string.popular_novels else R.string.popular_manga)

        ZettaMediaGridScreen(
            items = displayedItems,
            title = screenTitle,
            largeTitle = true,
            gridState = gridState,
            topBarActions = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Xs),
                ) {
                    if (service == MediaServiceType.MANGABAKA) {
                        ZettaIconCircleButton(R.drawable.ic_round_newspaper_24, stringResource(R.string.news)) {
                            ani.dantotsu.media.mangabaka.MangaBakaNewsActivity.open(context)
                        }
                    } else if (service == MediaServiceType.COMICK) {
                        ZettaIconCircleButton(R.drawable.ic_round_menu_book_24, stringResource(R.string.latest_chapters)) {
                            ani.dantotsu.media.comick.ComickChaptersActivity.open(context)
                        }
                    }
                    ZettaIconCircleButton(R.drawable.ic_round_search_24, stringResource(R.string.search)) {
                        ContextCompat.startActivity(
                            context,
                            Intent(context, SearchActivity::class.java)
                                .putExtra("type", "MANGA")
                                .apply { if (isNovel) putExtra("format", "NOVEL") },
                            null,
                        )
                    }
                }
            },
            filters = filters,
            onFilterClick = { chip ->
                when (chip.id) {
                    "on_list" -> {
                        includeOnList = !includeOnList
                        PrefManager.setVal(PrefName.PopularMangaList, includeOnList)
                        reloadWithSort(if (selectedFilterId == "score") Anilist.sortBy[0] else Anilist.sortBy[1])
                    }
                    "score" -> {
                        selectedFilterId = "score"
                        reloadWithSort(Anilist.sortBy[0])
                    }
                    "popular" -> {
                        selectedFilterId = "popular"
                        reloadWithSort(Anilist.sortBy[1])
                    }
                    else -> selectedFilterId = chip.id
                }
            },
            isLoading = isInitialLoading,
            isLoadingMore = isLoadingMore,
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                errorMessage = null
                Refresh.activity[this@MangaFragment.hashCode()]?.postValue(true)
            },
            hasNextPage = hasNextPage && selectedFilterId in listOf("popular", "score"),
            onLoadMore = { loadMore() },
            errorMessage = errorMessage,
            onRetry = {
                isInitialLoading = true
                errorMessage = null
                Refresh.activity[this@MangaFragment.hashCode()]?.postValue(true)
            },
            emptyMessage = if (isNovel) "No novels found." else "No manga found.",
            emptyActionLabel = "Browse Genres",
            onEmptyAction = {
                if (service == MediaServiceType.COMICK) {
                    ani.dantotsu.media.comick.ComickBrowseActivity.open(context, "MANGA")
                } else {
                    ContextCompat.startActivity(
                        context,
                        Intent(context, GenreActivity::class.java).putExtra("type", "MANGA"),
                        null,
                    )
                }
            },
            includeBottomNavPadding = true,
            extraBottomInsetPx = navBarHeight,
            headerContent = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Lg),
                ) {
                    if (trendingItems.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth()) {
                            ZettaSectionHeader(
                                title = "Trending",
                                actionLabel = "See all",
                                onAction = { openSeeAll(trendingItems, "Trending") },
                                modifier = Modifier.padding(horizontal = 0.dp),
                            )
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 0.dp),
                                horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
                            ) {
                                itemsIndexed(
                                    items = trendingItems,
                                    key = { idx, item -> "manga_trending_${item.id}_$idx" },
                                ) { idx, media ->
                                    ZettaRankedTrendingCard(
                                        rank = idx + 1,
                                        media = media,
                                        onClick = { openZettaMediaDetails(context, media) },
                                    )
                                }
                            }
                        }
                    }

                    if (showStacks && stacks.isNotEmpty()) {
                        StackRow(
                            title = stringResource(R.string.stacks),
                            stacks = stacks,
                            onMore = { StacksActivity.open(context) },
                        ) { openStack(context, it) }
                    }

                    if (!isNovel && trendingMangaItems.isNotEmpty()) {
                        BrowseHorizontalRow(stringResource(R.string.trending_manga), trendingMangaItems)
                    }
                    if (!isNovel && trendingManhwaItems.isNotEmpty()) {
                        BrowseHorizontalRow(stringResource(R.string.trending_manhwa), trendingManhwaItems)
                    }
                    if ((isNovel || service != MediaServiceType.MANGABAKA && service != MediaServiceType.COMICK) && trendingNovelItems.isNotEmpty()) {
                        BrowseHorizontalRow(stringResource(R.string.trending_novel), trendingNovelItems)
                    }
                    if (topRatedItems.isNotEmpty()) {
                        BrowseHorizontalRow(stringResource(R.string.top_rated), topRatedItems)
                    }
                    if (latestItems.isNotEmpty()) {
                        val latestTitle = stringResource(
                            when {
                                isNovel || service == MediaServiceType.MANGABAKA -> R.string.latest_releases
                                service == MediaServiceType.COMICK -> R.string.most_followed
                                else -> R.string.most_favourite
                            }
                        )
                        BrowseHorizontalRow(latestTitle, latestItems)
                    }
                }
            },
            gridSectionTitle = gridSectionLabel,
            onItemClick = { media -> openZettaMediaDetails(context, media) },
            onItemLongClick = { media ->
                val fm = activity?.supportFragmentManager
                if (fm != null && !media.isSkeleton && fm.findFragmentByTag("list") == null) {
                    MediaListDialogSmallFragment.newInstance(media).show(fm, "list")
                }
            },
        )
    }

    @Composable
    private fun BrowseHorizontalRow(title: String, items: List<Media>) {
        val context = LocalContext.current
        Column(Modifier.fillMaxWidth()) {
            ZettaSectionHeader(
                title = title,
                actionLabel = "See all",
                onAction = { openSeeAll(items, title) },
                modifier = Modifier.padding(horizontal = 0.dp),
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Md),
            ) {
                itemsIndexed(
                    items = items,
                    key = { idx, item -> "${title}_${item.id}_$idx" },
                ) { _, media ->
                    ZettaPosterCard(
                        media = media,
                        onClick = { openZettaMediaDetails(context, media) },
                        onLongClick = {
                            val fm = activity?.supportFragmentManager
                            if (fm != null && !media.isSkeleton && fm.findFragmentByTag("list") == null) {
                                MediaListDialogSmallFragment.newInstance(media).show(fm, "list")
                            }
                        },
                    )
                }
            }
        }
    }

    @Composable
    private fun ZettaIconCircleButton(iconRes: Int, contentDescription: String, onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }

    companion object {
        private const val ARG_IS_NOVEL = "is_novel"

        fun newInstance(isNovel: Boolean = false): MangaFragment {
            return MangaFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(ARG_IS_NOVEL, isNovel)
                }
            }
        }
    }
}
