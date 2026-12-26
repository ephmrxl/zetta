package ani.dantotsu.home

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import ani.dantotsu.media.MediaLargeCard
import ani.dantotsu.media.MediaListDialogSmallFragment
import ani.dantotsu.media.MediaListViewActivity
import ani.dantotsu.media.SearchActivity
import ani.dantotsu.media.stacks.StackRow
import ani.dantotsu.media.stacks.StacksActivity
import ani.dantotsu.media.stacks.openStack
import ani.dantotsu.media.user.ListViewModel
import ani.dantotsu.navBarHeight
import ani.dantotsu.settings.DownloadQueueActivity
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.ui.components.ZettaFilterChipItem
import ani.dantotsu.ui.components.ZettaMediaGridScreen
import ani.dantotsu.ui.components.matchesZettaSearchFilter
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.theme.DantotsuTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Main Library & Browse fragment (hosts both Manga and Novel modes when using MangaBaka).
 *
 * Implements `docs/referensi/03-nuvio-library.jpg`:
 * - **Saved** pill: user's synced Manga/Novel library with status chips (All, Reading, Completed, On Hold, Plan to Read, Manga/Novel).
 * - **Cloud** pill: discovery catalog (Ranked Trending, Stacks, Manga/Manhwa/Novel rows, Top Rated, Latest, infinite-paging grid).
 * - Grid / List view toggle, Downloads queue shortcut, and strict `ANIME_ENABLED = false` compliance.
 */
class MangaFragment : Fragment() {
    private val isNovel: Boolean
        get() = arguments?.getBoolean(ARG_IS_NOVEL, false) ?: false

    val model: AnilistMangaViewModel by lazy {
        ViewModelProvider(requireActivity())[
            if (isNovel) "manga_vm_novel" else "manga_vm_manga",
            AnilistMangaViewModel::class.java
        ]
    }

    private val libraryModel: ListViewModel by lazy {
        ViewModelProvider(requireActivity())[
            if (isNovel) "library_vm_novel" else "library_vm_manga",
            ListViewModel::class.java
        ]
    }

    // Mode: true = Saved (user library), false = Cloud (catalog browse)
    private var isSavedMode by mutableStateOf(true)
    private var isGridView by mutableStateOf(true)

    // Cloud (browse) state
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
    private var selectedCloudFilterId by mutableStateOf("popular")
    private var selectedCloudFormatId by mutableStateOf("all")

    // Saved (library) state
    private var savedMap by mutableStateOf<Map<String, ArrayList<Media>>>(emptyMap())
    private var savedLoading by mutableStateOf(true)
    private var savedError by mutableStateOf<String?>(null)
    private var selectedSavedFilterId by mutableStateOf("all")
    private var adultOnlyFilter by mutableStateOf(false)
    private var librarySearchQuery by mutableStateOf("")
    private var librarySearchExpanded by mutableStateOf(false)
    private var selectedSortId by mutableStateOf(
        runCatching { PrefManager.getVal<String>(PrefName.LibrarySortOrder) }.getOrDefault(LibrarySortOption.LAST_READ.id)
    )
    private var showSortDialog by mutableStateOf(false)
    private var customCategories by mutableStateOf<Map<String, List<Int>>>(emptyMap())
    private var showNewCategoryDialog by mutableStateOf(false)
    private var manageCategoryName by mutableStateOf<String?>(null)
    private var assignMediaTarget by mutableStateOf<Media?>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                DantotsuTheme {
                    LibraryScreen()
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
        isGridView = PrefManager.getVal(PrefName.ListGrid)
        customCategories = LibraryCategoriesStore.load()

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

        // Cloud observers
        model.getTrending().observe(viewLifecycleOwner) { list ->
            if (list != null) {
                trendingItems = list
                if (PrefManager.getVal(PrefName.CarouselClearLogo)) {
                    scope.launch(Dispatchers.IO) {
                        delay(500L)
                        CarouselLogoResolver.preload(list)
                    }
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

        // Saved (Library) observer
        libraryModel.getLists().observe(viewLifecycleOwner) { map ->
            savedLoading = false
            if (map != null) {
                savedMap = map
                savedError = null
            }
        }

        IdMapper.mangaLoadedLiveData.observe(viewLifecycleOwner) { loaded ->
            if (loaded == true) idMapperTick++
        }

        setupRefreshObserver()
        loadSavedLibrary()
    }

    override fun onResume() {
        if (!model.loaded) Refresh.activity[this.hashCode()]?.postValue(true)
        super.onResume()
    }

    private fun loadSavedLibrary() {
        val service = MediaServiceType.current()
        val hasAccount = when (service) {
            MediaServiceType.MANGABAKA -> MangaBaka.token != null
            MediaServiceType.COMICK -> ani.dantotsu.connections.comick.Comick.token != null
            MediaServiceType.MAL -> ani.dantotsu.connections.mal.MAL.token != null
            MediaServiceType.ANILIST -> Anilist.token != null
        }
        if (!hasAccount) {
            savedLoading = false
            savedMap = emptyMap()
            savedError = null
            return
        }
        savedLoading = savedMap.isEmpty()
        savedError = null
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                libraryModel.loadLists(
                    anime = false,
                    userId = Anilist.userid ?: 0,
                    isNovel = if (service == MediaServiceType.MANGABAKA && isNovel) true else null,
                )
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    savedLoading = false
                    if (savedMap.isEmpty()) {
                        savedError = "Could not load your saved library. Check your connection and retry."
                    }
                }
            }
        }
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
                    loadSavedLibrary()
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

    private fun reloadWithSort(
        sortBy: String,
        formatId: String = selectedCloudFormatId,
        includeAdult: Boolean = adultOnlyFilter,
    ) {
        isInitialLoading = true
        errorMessage = null
        popularItems.clear()
        model.aniMangaSearchResults.results.clear()
        val effectiveFormatId = if (isNovel) "novel" else formatId
        val reqType = if (effectiveFormatId == "novel") "NOVEL" else "MANGA"
        val reqCountry = when (effectiveFormatId) {
            "manga" -> "JP"
            "manhwa" -> "KR"
            "manhua" -> "CN"
            else -> null
        }
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            model.loadPopular(
                type = reqType,
                sort = sortBy,
                onList = includeOnList,
                countryOfOrigin = reqCountry,
                includeAdult = includeAdult,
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

    private fun categorizedMediaIds(): Set<Int> =
        customCategories.values.flatten().toSet()

    private fun matchesAdultFilter(media: Media, adultOnly: Boolean = adultOnlyFilter): Boolean =
        if (adultOnly) media.isAdult else !media.isAdult

    private fun matchesLibrarySearch(media: Media, query: String = librarySearchQuery): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return media.userPreferredName.lowercase().contains(q) ||
            (media.name?.lowercase()?.contains(q) == true) ||
            media.nameRomaji.lowercase().contains(q)
    }

    private fun filterSavedItems(
        formatId: String = sharedLibraryFormat.value,
        categorizedIds: Set<Int> = categorizedMediaIds(),
        adultOnly: Boolean = adultOnlyFilter,
        query: String = librarySearchQuery,
    ): List<Media> {
        val activeFormat = if (isNovel) "novel" else formatId
        val all = savedMap.values.flatten().distinctBy { it.id }
        if (selectedSavedFilterId.startsWith(CUSTOM_CAT_PREFIX)) {
            val catName = selectedSavedFilterId.removePrefix(CUSTOM_CAT_PREFIX)
            val ids = customCategories[catName]?.toSet() ?: return emptyList()
            return all.filter {
                it.id in ids &&
                    matchesAdultFilter(it, adultOnly) &&
                    matchesLibrarySearch(it, query)
            }
        }
        val byChip = when (selectedSavedFilterId) {
            "reading" -> (savedMap["Reading"].orEmpty() + savedMap["Repeating"].orEmpty() + savedMap["Rereading"].orEmpty()).distinctBy { it.id }
            "completed" -> savedMap["Completed"].orEmpty().distinctBy { it.id }
            "on_hold" -> (savedMap["Paused"].orEmpty() + savedMap["On Hold"].orEmpty()).distinctBy { it.id }
            "planned" -> (savedMap["Planned"].orEmpty() + savedMap["Planning"].orEmpty() + savedMap["Considering"].orEmpty()).distinctBy { it.id }
            else -> all
        }
        return byChip.filter {
            it.id !in categorizedIds &&
                matchesAdultFilter(it, adultOnly) &&
                it.matchesZettaSearchFilter(activeFormat) &&
                matchesLibrarySearch(it, query)
        }
    }

    @Composable
    private fun LibraryScreen() {
        val context = LocalContext.current
        val service = MediaServiceType.current()
        val showStacks = service == MediaServiceType.MANGABAKA && !isNovel
        val savedGridState = rememberLazyGridState()
        val cloudGridState = rememberLazyGridState()
        val activeLibraryFormat = if (isNovel) "novel" else sharedLibraryFormat.value
        idMapperTick

        LaunchedEffect(activeLibraryFormat) {
            if (!isNovel && selectedCloudFormatId != activeLibraryFormat) {
                selectedCloudFormatId = activeLibraryFormat
                val sortBy = when (selectedCloudFilterId) {
                    "score" -> "score"
                    else -> "popularity_desc"
                }
                if (popularItems.isNotEmpty()) {
                    reloadWithSort(sortBy, formatId = activeLibraryFormat)
                }
            }
        }

        LaunchedEffect(showStacks, isSavedMode) {
            if (!isSavedMode && showStacks && stacks.isEmpty()) {
                stacks = withContext(Dispatchers.IO) {
                    runCatching { MangaBaka.stacks.browse().stacks }.getOrDefault(emptyList())
                }
            }
        }

        val savedFilters = remember(selectedSavedFilterId, isNovel, customCategories) {
            buildList {
                add(ZettaFilterChipItem("all", "All", selectedSavedFilterId == "all"))
                add(ZettaFilterChipItem("reading", "Reading", selectedSavedFilterId == "reading"))
                add(ZettaFilterChipItem("completed", "Completed", selectedSavedFilterId == "completed"))
                add(ZettaFilterChipItem("on_hold", "On Hold", selectedSavedFilterId == "on_hold"))
                add(ZettaFilterChipItem("planned", "Plan to Read", selectedSavedFilterId == "planned"))
                customCategories.keys.forEach { name ->
                    val id = "$CUSTOM_CAT_PREFIX$name"
                    add(ZettaFilterChipItem(id, name, selectedSavedFilterId == id))
                }
            }
        }

        val cloudFilters = remember(selectedCloudFilterId, includeOnList, isNovel) {
            buildList {
                add(ZettaFilterChipItem("popular", "Popular", selectedCloudFilterId == "popular"))
                add(ZettaFilterChipItem("score", "Top Score", selectedCloudFilterId == "score"))
                add(ZettaFilterChipItem("releasing", "Releasing", selectedCloudFilterId == "releasing"))
                add(ZettaFilterChipItem("completed", "Completed", selectedCloudFilterId == "completed"))
                if (!isNovel) {
                    add(ZettaFilterChipItem("on_list", if (includeOnList) "On List: On" else "On List: Off", includeOnList))
                }
            }
        }

        val activeSortOption = remember(selectedSortId) { LibrarySortOption.fromId(selectedSortId) }
        val categorizedIds = remember(customCategories) { customCategories.values.flatten().toSet() }
        val toggleAdultOnly = {
            val next = !adultOnlyFilter
            adultOnlyFilter = next
            val sortBy = if (selectedCloudFilterId == "score") Anilist.sortBy[0] else Anilist.sortBy[1]
            reloadWithSort(sortBy = sortBy, formatId = activeLibraryFormat, includeAdult = next)
        }

        val savedItems by remember(
            savedMap,
            selectedSavedFilterId,
            activeLibraryFormat,
            customCategories,
            categorizedIds,
            adultOnlyFilter,
            librarySearchQuery,
            idMapperTick,
            activeSortOption,
        ) {
            derivedStateOf {
                sortLibraryItems(
                    filterSavedItems(
                        formatId = activeLibraryFormat,
                        categorizedIds = categorizedIds,
                        adultOnly = adultOnlyFilter,
                        query = librarySearchQuery,
                    ),
                    activeSortOption,
                )
            }
        }

        val cloudItems by remember(
            selectedCloudFilterId,
            activeLibraryFormat,
            popularItems.size,
            categorizedIds,
            adultOnlyFilter,
            librarySearchQuery,
            idMapperTick,
            activeSortOption,
        ) {
            derivedStateOf {
                val base = when (selectedCloudFilterId) {
                    "releasing" -> popularItems.filter { zettaIsReleasing(it) }
                    "completed" -> popularItems.filter {
                        it.status.equals("FINISHED", ignoreCase = true) ||
                            it.status.equals("COMPLETED", ignoreCase = true)
                    }
                    else -> popularItems.toList()
                }
                val filtered = base.filter {
                    it.id !in categorizedIds &&
                        matchesAdultFilter(it, adultOnlyFilter) &&
                        it.matchesZettaSearchFilter(activeLibraryFormat) &&
                        matchesLibrarySearch(it, librarySearchQuery)
                }
                if (activeSortOption == LibrarySortOption.LAST_READ && selectedCloudFilterId == "popular") {
                    filtered
                } else {
                    sortLibraryItems(filtered, activeSortOption)
                }
            }
        }

        val visibleTrending = remember(trendingItems, categorizedIds, adultOnlyFilter, librarySearchQuery) {
            trendingItems.filter {
                it.id !in categorizedIds && matchesAdultFilter(it, adultOnlyFilter) && matchesLibrarySearch(it, librarySearchQuery)
            }
        }
        val visibleTrendingManga = remember(trendingMangaItems, categorizedIds, adultOnlyFilter, librarySearchQuery) {
            trendingMangaItems.filter {
                it.id !in categorizedIds && matchesAdultFilter(it, adultOnlyFilter) && matchesLibrarySearch(it, librarySearchQuery)
            }
        }
        val visibleTrendingManhwa = remember(trendingManhwaItems, categorizedIds, adultOnlyFilter, librarySearchQuery) {
            trendingManhwaItems.filter {
                it.id !in categorizedIds && matchesAdultFilter(it, adultOnlyFilter) && matchesLibrarySearch(it, librarySearchQuery)
            }
        }
        val visibleTrendingNovel = remember(trendingNovelItems, categorizedIds, adultOnlyFilter, librarySearchQuery) {
            trendingNovelItems.filter {
                it.id !in categorizedIds && matchesAdultFilter(it, adultOnlyFilter) && matchesLibrarySearch(it, librarySearchQuery)
            }
        }
        val visibleTopRated = remember(topRatedItems, categorizedIds, adultOnlyFilter, librarySearchQuery) {
            topRatedItems.filter {
                it.id !in categorizedIds && matchesAdultFilter(it, adultOnlyFilter) && matchesLibrarySearch(it, librarySearchQuery)
            }
        }
        val visibleLatest = remember(latestItems, categorizedIds, adultOnlyFilter, librarySearchQuery) {
            latestItems.filter {
                it.id !in categorizedIds && matchesAdultFilter(it, adultOnlyFilter) && matchesLibrarySearch(it, librarySearchQuery)
            }
        }

        val screenTitle = if (isNovel) stringResource(R.string.novel) else "Library"
        val activeColumns = if (isGridView) 3 else 1

        val topBarActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Xs),
            ) {
                ZettaIconCircleButton(
                    iconRes = R.drawable.ic_round_search_24,
                    contentDescription = "Search library",
                ) {
                    if (librarySearchExpanded && librarySearchQuery.isBlank()) {
                        librarySearchExpanded = false
                    } else {
                        librarySearchExpanded = true
                    }
                }
                ZettaIconCircleButton(
                    iconRes = if (isGridView) R.drawable.ic_round_view_list_24 else R.drawable.ic_round_grid_view_24,
                    contentDescription = "Toggle view",
                ) {
                    isGridView = !isGridView
                    PrefManager.setVal(PrefName.ListGrid, isGridView)
                }
                ZettaIconCircleButton(
                    iconRes = R.drawable.ic_download_24,
                    contentDescription = "Downloads",
                ) {
                    ContextCompat.startActivity(context, Intent(context, DownloadQueueActivity::class.java), null)
                }
                if (service == MediaServiceType.MANGABAKA) {
                    ZettaIconCircleButton(R.drawable.ic_round_newspaper_24, stringResource(R.string.news)) {
                        ani.dantotsu.media.mangabaka.MangaBakaNewsActivity.open(context)
                    }
                } else if (service == MediaServiceType.COMICK) {
                    ZettaIconCircleButton(R.drawable.ic_round_menu_book_24, stringResource(R.string.latest_chapters)) {
                        ani.dantotsu.media.comick.ComickChaptersActivity.open(context)
                    }
                }
            }
        }

        val modeToggle: @Composable () -> Unit = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
            ) {
                if (librarySearchExpanded || librarySearchQuery.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = ZettaTokens.Shapes.Pill,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .border(
                                1.dp,
                                if (librarySearchQuery.isNotBlank()) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                },
                                ZettaTokens.Shapes.Pill,
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_round_search_24),
                                contentDescription = "Search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (librarySearchQuery.isEmpty()) {
                                    Text(
                                        text = if (isSavedMode) "Search saved library..." else "Search cloud catalog...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = librarySearchQuery,
                                    onValueChange = { librarySearchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_round_close_24),
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (librarySearchQuery.isNotEmpty()) {
                                            librarySearchQuery = ""
                                        } else {
                                            librarySearchExpanded = false
                                        }
                                    },
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SavedCloudPill(label = "Saved", selected = isSavedMode) { isSavedMode = true }
                    SavedCloudPill(label = "Cloud", selected = !isSavedMode) { isSavedMode = false }
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = ZettaTokens.Shapes.Pill,
                        modifier = Modifier
                            .clip(ZettaTokens.Shapes.Pill)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                ZettaTokens.Shapes.Pill,
                            )
                            .clickable { showSortDialog = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_round_sort_24),
                                contentDescription = "Sort",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = activeSortOption.shortLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        if (isSavedMode) {
            ZettaMediaGridScreen(
                items = savedItems,
                title = screenTitle,
                largeTitle = true,
                columns = activeColumns,
                gridState = savedGridState,
                topBarActions = topBarActions,
                filters = savedFilters,
                onFilterClick = { chip -> selectedSavedFilterId = chip.id },
                onFilterLongClick = { chip ->
                    if (chip.id.startsWith(CUSTOM_CAT_PREFIX)) {
                        manageCategoryName = chip.id.removePrefix(CUSTOM_CAT_PREFIX)
                    }
                },
                trailingFilterContent = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AdultOnlyTogglePill(
                            selected = adultOnlyFilter,
                            onClick = toggleAdultOnly,
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = ZettaTokens.Shapes.Pill,
                            modifier = Modifier
                                .clip(ZettaTokens.Shapes.Pill)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    ZettaTokens.Shapes.Pill,
                                )
                                .clickable { showNewCategoryDialog = true },
                        ) {
                            Text(
                                text = "+",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                },
                isLoading = savedLoading,
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    loadSavedLibrary()
                    Refresh.activity[this@MangaFragment.hashCode()]?.postValue(true)
                },
                errorMessage = savedError,
                onRetry = { loadSavedLibrary() },
                emptyMessage = when {
                    librarySearchQuery.isNotBlank() ->
                        "No saved titles match \"${librarySearchQuery.trim()}\"."
                    adultOnlyFilter -> "No 18+ saved titles match this filter."
                    selectedSavedFilterId == "all" ->
                        "No saved titles yet. Switch to Cloud to discover manga and novels."
                    selectedSavedFilterId.startsWith(CUSTOM_CAT_PREFIX) ->
                        "No titles in \"${selectedSavedFilterId.removePrefix(CUSTOM_CAT_PREFIX)}\". Long-press a saved title to add it here."
                    else -> "No saved titles match this filter."
                },
                emptyActionLabel = when {
                    librarySearchQuery.isNotBlank() -> "Clear search"
                    adultOnlyFilter -> "Turn off 18+"
                    selectedSavedFilterId == "all" -> "Browse Cloud"
                    else -> "Show all"
                },
                onEmptyAction = {
                    when {
                        librarySearchQuery.isNotBlank() -> librarySearchQuery = ""
                        adultOnlyFilter -> toggleAdultOnly()
                        selectedSavedFilterId == "all" -> isSavedMode = false
                        else -> selectedSavedFilterId = "all"
                    }
                },
                includeBottomNavPadding = true,
                extraBottomInsetPx = navBarHeight,
                headerContent = { modeToggle() },
                onItemClick = { media -> openZettaMediaDetails(context, media) },
                onItemLongClick = { media ->
                    if (!media.isSkeleton) {
                        assignMediaTarget = media
                    }
                },
                listItemContent = { media ->
                    activity?.let { MediaLargeCard(media, it) }
                },
            )
        } else {
            ZettaMediaGridScreen(
                items = cloudItems,
                title = screenTitle,
                largeTitle = true,
                columns = activeColumns,
                gridState = cloudGridState,
                topBarActions = topBarActions,
                filters = cloudFilters,
                onFilterClick = { chip ->
                    when (chip.id) {
                        "on_list" -> {
                            includeOnList = !includeOnList
                            PrefManager.setVal(PrefName.PopularMangaList, includeOnList)
                            reloadWithSort(if (selectedCloudFilterId == "score") Anilist.sortBy[0] else Anilist.sortBy[1])
                        }
                        "score" -> {
                            selectedCloudFilterId = "score"
                            reloadWithSort(Anilist.sortBy[0])
                        }
                        "popular" -> {
                            selectedCloudFilterId = "popular"
                            reloadWithSort(Anilist.sortBy[1])
                        }
                        "manga", "manhwa", "manhua", "novel" -> {
                            selectedCloudFormatId = if (selectedCloudFormatId == chip.id) "all" else chip.id
                            reloadWithSort(
                                sortBy = if (selectedCloudFilterId == "score") Anilist.sortBy[0] else Anilist.sortBy[1],
                                formatId = selectedCloudFormatId,
                            )
                        }
                        else -> selectedCloudFilterId = chip.id
                    }
                },
                trailingFilterContent = {
                    AdultOnlyTogglePill(
                        selected = adultOnlyFilter,
                        onClick = toggleAdultOnly,
                    )
                },
                isLoading = isInitialLoading,
                isLoadingMore = isLoadingMore,
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    errorMessage = null
                    Refresh.activity[this@MangaFragment.hashCode()]?.postValue(true)
                },
                hasNextPage = hasNextPage && selectedCloudFilterId in listOf("popular", "score"),
                onLoadMore = { loadMore() },
                errorMessage = errorMessage,
                onRetry = {
                    isInitialLoading = true
                    errorMessage = null
                    Refresh.activity[this@MangaFragment.hashCode()]?.postValue(true)
                },
                emptyMessage = when {
                    librarySearchQuery.isNotBlank() ->
                        "No titles match \"${librarySearchQuery.trim()}\"."
                    adultOnlyFilter -> "No 18+ titles found."
                    isNovel -> "No novels found."
                    else -> "No manga found."
                },
                emptyActionLabel = when {
                    librarySearchQuery.isNotBlank() -> "Clear search"
                    adultOnlyFilter -> "Turn off 18+"
                    else -> "Browse Genres"
                },
                onEmptyAction = {
                    if (librarySearchQuery.isNotBlank()) {
                        librarySearchQuery = ""
                    } else if (adultOnlyFilter) {
                        toggleAdultOnly()
                    } else if (service == MediaServiceType.COMICK) {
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
                        modeToggle()

                        if (visibleTrending.isNotEmpty()) {
                            Column(Modifier.fillMaxWidth()) {
                                ZettaSectionHeader(
                                    title = "Trending",
                                    actionLabel = "See all",
                                    onAction = { openSeeAll(visibleTrending, "Trending") },
                                    modifier = Modifier.padding(horizontal = 0.dp),
                                )
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentPadding = PaddingValues(horizontal = 0.dp),
                                    horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Xl),
                                ) {
                                    itemsIndexed(
                                        items = visibleTrending,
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

                        if (!adultOnlyFilter && showStacks && stacks.isNotEmpty()) {
                            StackRow(
                                title = stringResource(R.string.stacks),
                                stacks = stacks,
                                onMore = { StacksActivity.open(context) },
                            ) { openStack(context, it) }
                        }

                        if (!isNovel && visibleTrendingManga.isNotEmpty()) {
                            BrowseHorizontalRow(stringResource(R.string.trending_manga), visibleTrendingManga)
                        }
                        if (!isNovel && visibleTrendingManhwa.isNotEmpty()) {
                            BrowseHorizontalRow(stringResource(R.string.trending_manhwa), visibleTrendingManhwa)
                        }
                        if ((isNovel || service != MediaServiceType.MANGABAKA && service != MediaServiceType.COMICK) && visibleTrendingNovel.isNotEmpty()) {
                            BrowseHorizontalRow(stringResource(R.string.trending_novel), visibleTrendingNovel)
                        }
                        if (visibleTopRated.isNotEmpty()) {
                            BrowseHorizontalRow(stringResource(R.string.top_rated), visibleTopRated)
                        }
                        if (visibleLatest.isNotEmpty()) {
                            val latestTitle = stringResource(
                                when {
                                    isNovel || service == MediaServiceType.MANGABAKA -> R.string.latest_releases
                                    service == MediaServiceType.COMICK -> R.string.most_followed
                                    else -> R.string.most_favourite
                                }
                            )
                            BrowseHorizontalRow(latestTitle, visibleLatest)
                        }
                    }
                },
                gridSectionTitle = stringResource(if (isNovel) R.string.popular_novels else R.string.popular_manga),
                onItemClick = { media -> openZettaMediaDetails(context, media) },
                onItemLongClick = { media ->
                    val fm = activity?.supportFragmentManager
                    if (fm != null && !media.isSkeleton && fm.findFragmentByTag("list") == null) {
                        MediaListDialogSmallFragment.newInstance(media).show(fm, "list")
                    }
                },
                listItemContent = { media ->
                    activity?.let { MediaLargeCard(media, it) }
                },
            )
        }

        if (showSortDialog) {
            AlertDialog(
                onDismissRequest = { showSortDialog = false },
                title = { Text("Sort by") },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        LibrarySortOption.entries.forEach { option ->
                            val selected = option.id == activeSortOption.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(ZettaTokens.Shapes.Chip)
                                    .clickable {
                                        selectedSortId = option.id
                                        PrefManager.setVal(PrefName.LibrarySortOrder, option.id)
                                        showSortDialog = false
                                    }
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                if (selected) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSortDialog = false }) {
                        Text("Close")
                    }
                },
            )
        }

        if (showNewCategoryDialog) {
            var draft by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showNewCategoryDialog = false },
                title = { Text("New Category") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            singleLine = true,
                            label = { Text("Category name") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (customCategories.isNotEmpty()) {
                            Text(
                                text = "Tip: Long-press a custom category chip to rename or delete it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val trimmed = draft.trim()
                            if (trimmed.isNotEmpty()) {
                                customCategories = LibraryCategoriesStore.create(trimmed)
                                selectedSavedFilterId = "$CUSTOM_CAT_PREFIX$trimmed"
                            }
                            showNewCategoryDialog = false
                        },
                    ) { Text("Create") }
                },
                dismissButton = {
                    TextButton(onClick = { showNewCategoryDialog = false }) { Text("Cancel") }
                },
            )
        }

        manageCategoryName?.let { currentName ->
            var renameDraft by remember(currentName) { mutableStateOf(currentName) }
            AlertDialog(
                onDismissRequest = { manageCategoryName = null },
                title = { Text("Manage Category") },
                text = {
                    OutlinedTextField(
                        value = renameDraft,
                        onValueChange = { renameDraft = it },
                        singleLine = true,
                        label = { Text("Rename category") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                customCategories = LibraryCategoriesStore.delete(currentName)
                                if (selectedSavedFilterId == "$CUSTOM_CAT_PREFIX$currentName") {
                                    selectedSavedFilterId = "all"
                                }
                                manageCategoryName = null
                            },
                        ) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(
                            onClick = {
                                val trimmed = renameDraft.trim()
                                if (trimmed.isNotEmpty() && trimmed != currentName) {
                                    customCategories = LibraryCategoriesStore.rename(currentName, trimmed)
                                    if (selectedSavedFilterId == "$CUSTOM_CAT_PREFIX$currentName") {
                                        selectedSavedFilterId = "$CUSTOM_CAT_PREFIX$trimmed"
                                    }
                                }
                                manageCategoryName = null
                            },
                        ) { Text("Save") }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { manageCategoryName = null }) { Text("Cancel") }
                },
            )
        }

        assignMediaTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { assignMediaTarget = null },
                title = { Text(target.displayTitle(), maxLines = 1) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (customCategories.isEmpty()) {
                            Text(
                                text = "No custom categories yet. Create one to organize your saved titles.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            customCategories.forEach { (catName, ids) ->
                                val checked = target.id in ids
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(ZettaTokens.Shapes.Chip)
                                        .clickable {
                                            customCategories = LibraryCategoriesStore.toggleMedia(catName, target.id)
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            customCategories = LibraryCategoriesStore.toggleMedia(catName, target.id)
                                        },
                                    )
                                    Text(
                                        text = catName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                        TextButton(
                            onClick = {
                                assignMediaTarget = null
                                showNewCategoryDialog = true
                            },
                        ) { Text("+ New Category") }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { assignMediaTarget = null }) { Text("Done") }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            val fm = activity?.supportFragmentManager
                            assignMediaTarget = null
                            if (fm != null && fm.findFragmentByTag("list") == null) {
                                MediaListDialogSmallFragment.newInstance(target).show(fm, "list")
                            }
                        },
                    ) { Text("Edit List Status") }
                },
            )
        }
    }

    @Composable
    private fun SavedCloudPill(label: String, selected: Boolean, onClick: () -> Unit) {
        val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
        val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
        val border = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        Surface(
            color = container,
            shape = ZettaTokens.Shapes.Pill,
            modifier = Modifier
                .clip(ZettaTokens.Shapes.Pill)
                .border(1.dp, border, ZettaTokens.Shapes.Pill)
                .clickable(onClick = onClick),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = content,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp),
            )
        }
    }

    @Composable
    private fun AdultOnlyTogglePill(selected: Boolean, onClick: () -> Unit) {
        val container = if (selected) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
        val border = if (selected) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        }
        val content = if (selected) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
        Surface(
            color = container,
            shape = ZettaTokens.Shapes.Pill,
            modifier = Modifier
                .clip(ZettaTokens.Shapes.Pill)
                .border(1.dp, border, ZettaTokens.Shapes.Pill)
                .clickable(onClick = onClick),
        ) {
            Text(
                text = "18+",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = content,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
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
        private const val CUSTOM_CAT_PREFIX = "cat:"
        val sharedLibraryFormat = mutableStateOf("manga")

        fun newInstance(isNovel: Boolean = false): MangaFragment {
            return MangaFragment().apply {
                arguments = Bundle().apply {
                    putBoolean(ARG_IS_NOVEL, isNovel)
                }
            }
        }
    }
}

internal enum class LibrarySortOption(val id: String, val label: String, val shortLabel: String) {
    LAST_READ("last_read", "Last Read / Recently Updated", "Recent"),
    TITLE_ASC("title_asc", "Alphabetical (A–Z)", "A–Z"),
    TITLE_DESC("title_desc", "Alphabetical (Z–A)", "Z–A"),
    SCORE_DESC("score_desc", "Score / Rating (High–Low)", "Score"),
    PROGRESS_DESC("progress_desc", "Progress / Chapters Read", "Progress"),
    DATE_ADDED("date_added", "Date Added", "Added");

    companion object {
        fun fromId(id: String?): LibrarySortOption =
            entries.firstOrNull { it.id == id } ?: LAST_READ
    }
}

private fun Media.dateAddedKey(): Long {
    val started = userStartedAt
    val y = started.year ?: 0
    val m = started.month ?: 0
    val d = started.day ?: 0
    if (y > 0) return y * 10000L + m * 100L + d
    return userUpdatedAt ?: 0L
}

private fun sortLibraryItems(items: List<Media>, option: LibrarySortOption): List<Media> {
    if (items.size <= 1) return items
    return when (option) {
        LibrarySortOption.LAST_READ -> {
            if (items.any { (it.userUpdatedAt ?: 0L) > 0L }) {
                items.sortedWith(
                    compareByDescending<Media> { it.userUpdatedAt ?: 0L }
                        .thenByDescending { it.dateAddedKey() }
                )
            } else {
                items
            }
        }
        LibrarySortOption.TITLE_ASC -> items.sortedBy { it.displayTitle().lowercase() }
        LibrarySortOption.TITLE_DESC -> items.sortedByDescending { it.displayTitle().lowercase() }
        LibrarySortOption.SCORE_DESC -> items.sortedByDescending {
            if (it.userScore > 0) it.userScore else it.meanScore ?: 0
        }
        LibrarySortOption.PROGRESS_DESC -> items.sortedByDescending { it.userProgress ?: 0 }
        LibrarySortOption.DATE_ADDED -> items.sortedWith(
            compareByDescending<Media> { it.dateAddedKey() }
                .thenByDescending { it.id }
        )
    }
}
