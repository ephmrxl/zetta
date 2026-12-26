package ani.dantotsu.media

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Parcelable
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.updatePaddingRelative
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import ani.dantotsu.FeatureFlags
import ani.dantotsu.connections.MediaServiceType
import ani.dantotsu.connections.anilist.AniMangaSearchResults
import ani.dantotsu.connections.anilist.Anilist
import ani.dantotsu.connections.anilist.AnilistSearch
import ani.dantotsu.connections.anilist.AnilistSearch.SearchType
import ani.dantotsu.connections.anilist.CharacterSearchResults
import ani.dantotsu.connections.anilist.StaffSearchResults
import ani.dantotsu.connections.anilist.StudioSearchResults
import ani.dantotsu.connections.anilist.UserSearchResults
import ani.dantotsu.home.openZettaMediaDetails
import ani.dantotsu.initActivity
import ani.dantotsu.navBarHeight
import ani.dantotsu.profile.UsersAdapter
import ani.dantotsu.px
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.statusBarHeight
import ani.dantotsu.themes.ThemeManager
import ani.dantotsu.ui.components.ZettaFilterChipItem
import ani.dantotsu.ui.components.ZettaMediaCategory
import ani.dantotsu.ui.components.matchesZettaSearchFilter
import ani.dantotsu.ui.theme.DantotsuTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchActivity : AppCompatActivity() {
    private lateinit var searchRecycler: RecyclerView
    private val scope = lifecycleScope
    val model: AnilistSearch by viewModels()

    var style: Int = 0
    lateinit var searchType: SearchType
    private var screenWidth: Float = 0f

    private lateinit var mediaAdaptor: MediaAdaptor
    private lateinit var characterAdaptor: CharacterAdapter
    private lateinit var studioAdaptor: StudioAdapter
    private lateinit var staffAdaptor: AuthorAdapter
    private lateinit var usersAdapter: UsersAdapter

    private lateinit var progressAdapter: ProgressAdapter
    private lateinit var concatAdapter: ConcatAdapter
    private lateinit var headerAdaptor: HeaderInterface

    lateinit var aniMangaResult: AniMangaSearchResults
    lateinit var characterResult: CharacterSearchResults
    lateinit var studioResult: StudioSearchResults
    lateinit var staffResult: StaffSearchResults
    lateinit var userResult: UserSearchResults

    lateinit var updateChips: (() -> Unit)

    // Zetta Compose state for Manga/Novel search
    private var useZettaSearch = false
    private var zettaQuery by mutableStateOf("")
    private val zettaResults = mutableStateListOf<Media>()
    private val zettaHistory = mutableStateListOf<String>()
    private var zettaLoading by mutableStateOf(false)
    private var zettaLoadingMore by mutableStateOf(false)
    private var zettaHasNextPage by mutableStateOf(false)
    private var zettaError by mutableStateOf<String?>(null)
    private var zettaFilterTick by mutableIntStateOf(0)
    private var zettaSelectedChip by mutableStateOf("all")
    private var zettaCategory by mutableStateOf(ZettaMediaCategory.MANGA)
    private var zettaAdultEnabled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ThemeManager(this).applyTheme()
        val rawType = intent.getStringExtra("type") ?: if (FeatureFlags.ANIME_ENABLED) "ANIME" else "MANGA"
        val parsedType = SearchType.fromString(rawType)
        searchType = if (!FeatureFlags.ANIME_ENABLED && parsedType == SearchType.ANIME) {
            SearchType.MANGA
        } else {
            parsedType
        }

        useZettaSearch = searchType == SearchType.MANGA || searchType == SearchType.ANIME

        if (useZettaSearch) {
            initZettaSearch(intent)
        } else {
            initLegacySupportingSearch(intent)
        }
    }

    private fun initZettaSearch(intent: Intent) {
        val notSet = model.notSet
        initSearchAdapters(intent)
        zettaQuery = model.aniMangaSearchResults.search.orEmpty()
        zettaSelectedChip = when {
            model.aniMangaSearchResults.format.equals("NOVEL", ignoreCase = true) -> "novel"
            model.aniMangaSearchResults.countryOfOrigin.equals("KR,CN", ignoreCase = true) -> "manhwa_group"
            model.aniMangaSearchResults.countryOfOrigin.equals("KR", ignoreCase = true) -> "manhwa"
            model.aniMangaSearchResults.countryOfOrigin.equals("CN", ignoreCase = true) -> "manhua"
            model.aniMangaSearchResults.countryOfOrigin.equals("JP", ignoreCase = true) -> "manga"
            model.aniMangaSearchResults.status.equals("RELEASING", ignoreCase = true) -> "releasing"
            model.aniMangaSearchResults.status.equals("FINISHED", ignoreCase = true) -> "completed"
            model.aniMangaSearchResults.sort == Anilist.sortBy[0] -> "score"
            else -> "all"
        }
        zettaCategory = when (zettaSelectedChip) {
            "novel" -> ZettaMediaCategory.NOVEL
            "manhua" -> ZettaMediaCategory.MANHUA
            "manhwa", "manhwa_group" -> ZettaMediaCategory.MANHWA
            else -> ZettaMediaCategory.MANGA
        }
        zettaAdultEnabled = runCatching { PrefManager.getVal<Boolean>(PrefName.AdultOnly) }.getOrDefault(false)
        model.aniMangaSearchResults.isAdult = zettaAdultEnabled
        loadZettaHistory()
        updateChips = {
            zettaFilterTick++
        }

        if (model.aniMangaSearchResults.results.isNotEmpty()) {
            zettaResults.clear()
            zettaResults.addAll(
                model.aniMangaSearchResults.results.filter {
                    (zettaAdultEnabled || !it.isAdult) && it.matchesZettaSearchFilter(zettaSelectedChip)
                }
            )
            zettaHasNextPage = model.aniMangaSearchResults.hasNextPage
        }

        setContent {
            DantotsuTheme {
                val serviceName = remember {
                    when (MediaServiceType.current()) {
                        MediaServiceType.MANGABAKA -> "MangaBaka"
                        MediaServiceType.COMICK -> "ComicK"
                        MediaServiceType.MAL -> "MyAnimeList"
                        MediaServiceType.ANILIST -> "AniList"
                    }
                }
                val filters = remember(zettaSelectedChip, zettaFilterTick) {
                    listOf(
                        ZettaFilterChipItem("all", "All", zettaSelectedChip == "all"),
                        ZettaFilterChipItem("manga", "Manga", zettaSelectedChip == "manga"),
                        ZettaFilterChipItem("manhwa", "Manhwa", zettaSelectedChip == "manhwa"),
                        ZettaFilterChipItem("manhua", "Manhua", zettaSelectedChip == "manhua"),
                        ZettaFilterChipItem("novel", "Novel", zettaSelectedChip == "novel"),
                        ZettaFilterChipItem("releasing", "Releasing", zettaSelectedChip == "releasing"),
                        ZettaFilterChipItem("completed", "Completed", zettaSelectedChip == "completed"),
                        ZettaFilterChipItem("score", "Top Score", zettaSelectedChip == "score"),
                    )
                }
                val sectionTitle by remember {
                    derivedStateOf { if (zettaQuery.isBlank()) "Discover" else "Results" }
                }
                val sourceLabel = remember(zettaSelectedChip, serviceName, zettaAdultEnabled) {
                    val kind = when (zettaSelectedChip) {
                        "manga" -> "Manga (JP)"
                        "manhwa" -> "Manhwa (KR)"
                        "manhua" -> "Manhua (CN)"
                        "manhwa_group" -> "Manhwa & Manhua"
                        "novel" -> "Novel"
                        "releasing" -> "Releasing"
                        "completed" -> "Completed"
                        "score" -> "Top Score"
                        else -> "Manga & Novels"
                    }
                    val adultSuffix = if (zettaAdultEnabled) " • 18+" else ""
                    "$serviceName • $kind$adultSuffix"
                }

                ZettaSearchScreen(
                    query = zettaQuery,
                    onQueryChange = { newText ->
                        zettaQuery = newText
                        model.aniMangaSearchResults.search = newText.ifBlank { null }
                        triggerZettaSearch(debounced = true)
                    },
                    onSubmitSearch = {
                        saveZettaHistory(zettaQuery)
                        model.aniMangaSearchResults.search = zettaQuery.ifBlank { null }
                        triggerZettaSearch(debounced = false)
                    },
                    onClearQuery = {
                        zettaQuery = ""
                        model.aniMangaSearchResults.search = null
                        triggerZettaSearch(debounced = false)
                    },
                    onBack = { finish() },
                    onOpenFilters = {
                        SearchFilterBottomDialog.newInstance()
                            .show(supportFragmentManager, "search_filter")
                    },
                    history = zettaHistory.toList(),
                    onHistoryClick = { term ->
                        zettaQuery = term
                        model.aniMangaSearchResults.search = term
                        saveZettaHistory(term)
                        triggerZettaSearch(debounced = false)
                    },
                    onClearHistory = {
                        zettaHistory.clear()
                        PrefManager.setVal(PrefName.SortedMangaSH, emptyList<SearchHistory>())
                    },
                    items = zettaResults.toList(),
                    filters = filters,
                    onFilterClick = { chip ->
                        zettaSelectedChip = chip.id
                        when (chip.id) {
                            "novel" -> zettaCategory = ZettaMediaCategory.NOVEL
                            "manhua" -> zettaCategory = ZettaMediaCategory.MANHUA
                            "manhwa" -> zettaCategory = ZettaMediaCategory.MANHWA
                            "manga", "all" -> zettaCategory = ZettaMediaCategory.MANGA
                        }
                        applyZettaChipFilter(chip.id)
                        triggerZettaSearch(debounced = false)
                    },
                    selectedCategory = zettaCategory,
                    onCategorySelect = { category ->
                        zettaCategory = category
                        val mappedChip = when (category) {
                            ZettaMediaCategory.MANGA -> "manga"
                            ZettaMediaCategory.MANHWA -> "manhwa"
                            ZettaMediaCategory.MANHUA -> "manhua"
                            ZettaMediaCategory.NOVEL -> "novel"
                        }
                        zettaSelectedChip = mappedChip
                        applyZettaChipFilter(mappedChip)
                        triggerZettaSearch(debounced = false)
                    },
                    sectionTitle = sectionTitle,
                    sourceLabel = sourceLabel,
                    isLoading = zettaLoading,
                    isLoadingMore = zettaLoadingMore,
                    hasNextPage = zettaHasNextPage,
                    onLoadMore = { loadMoreZetta() },
                    errorMessage = zettaError,
                    onRetry = { triggerZettaSearch(debounced = false) },
                    onItemClick = { media -> openZettaMediaDetails(this@SearchActivity, media) },
                    onItemLongClick = { media ->
                        if (!media.isSkeleton && supportFragmentManager.findFragmentByTag("list") == null) {
                            MediaListDialogSmallFragment.newInstance(media)
                                .show(supportFragmentManager, "list")
                        }
                    },
                    showAdult = zettaAdultEnabled,
                    onToggleAdult = {
                        val next = !zettaAdultEnabled
                        zettaAdultEnabled = next
                        PrefManager.setVal(PrefName.AdultOnly, next)
                        model.aniMangaSearchResults.isAdult = next
                        triggerZettaSearch(debounced = false)
                    },
                    bottomInsetPx = navBarHeight,
                )
            }
        }
        initActivity(this)

        model.getSearch<AniMangaSearchResults>(searchType).observe(this) { it ->
            zettaLoading = false
            zettaLoadingMore = false
            loading = false
            if (it != null) {
                zettaError = null
                model.aniMangaSearchResults.apply {
                    onList = it.onList
                    isAdult = zettaAdultEnabled
                    perPage = it.perPage
                    search = it.search
                    sort = it.sort
                    genres = it.genres
                    excludedGenres = it.excludedGenres
                    excludedTags = it.excludedTags
                    tags = it.tags
                    season = it.season
                    startYear = it.startYear
                    seasonYear = it.seasonYear
                    status = it.status
                    source = it.source
                    format = it.format
                    countryOfOrigin = it.countryOfOrigin
                    page = it.page
                    hasNextPage = it.hasNextPage
                }
                val filteredIncoming = it.results.filter { item ->
                    (FeatureFlags.ANIME_ENABLED || item.manga != null) &&
                        (zettaAdultEnabled || !item.isAdult) &&
                        item.matchesZettaSearchFilter(zettaSelectedChip)
                }
                val newResults = filteredIncoming.distinctBy { m -> m.id }.filter { newItem ->
                    zettaResults.none { oldItem -> oldItem.id == newItem.id }
                }
                model.aniMangaSearchResults.results.addAll(newResults)
                zettaResults.addAll(newResults)
                zettaHasNextPage = it.hasNextPage
            } else if (zettaResults.isEmpty()) {
                zettaError = "Offline or unreachable — check your connection and retry."
            }
        }

        if (notSet || intent.getBooleanExtra("search", false) || zettaResults.isEmpty()) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED)
            triggerZettaSearch(debounced = false)
        }
    }

    private fun applyZettaChipFilter(chipId: String) {
        model.aniMangaSearchResults.apply {
            format = null
            countryOfOrigin = null
            status = null
            sort = Anilist.sortBy[1]
            when (chipId) {
                "manga" -> {
                    format = "MANGA"
                    countryOfOrigin = "JP"
                }
                "manhwa" -> {
                    format = "MANGA"
                    countryOfOrigin = "KR"
                }
                "manhua" -> {
                    format = "MANGA"
                    countryOfOrigin = "CN"
                }
                "manhwa_group" -> {
                    format = "MANGA"
                    countryOfOrigin = if (MediaServiceType.current() == MediaServiceType.MANGABAKA) {
                        "KR,CN"
                    } else {
                        null
                    }
                }
                "novel" -> format = "NOVEL"
                "releasing" -> status = "RELEASING"
                "completed" -> status = "FINISHED"
                "score" -> sort = Anilist.sortBy[0]
            }
        }
    }

    private fun triggerZettaSearch(debounced: Boolean) {
        searchJob?.cancel()
        loading = false
        zettaError = null
        zettaLoading = true
        zettaLoadingMore = false
        zettaHasNextPage = false
        zettaResults.clear()
        model.clearResults(searchType)
        model.aniMangaSearchResults.results.clear()

        searchJob = scope.launch(Dispatchers.IO) {
            if (debounced) delay(450)
            try {
                loading = true
                model.loadSearch(searchType)
            } catch (e: Exception) {
                zettaLoading = false
                zettaError = "Search failed — check your connection and retry."
            } finally {
                loading = false
            }
        }
    }

    private fun loadMoreZetta() {
        if (zettaLoadingMore || !zettaHasNextPage || loading || zettaResults.isEmpty()) return
        zettaLoadingMore = true
        scope.launch(Dispatchers.IO) {
            try {
                loading = true
                model.loadNextPage(searchType)
            } catch (_: Exception) {
                zettaLoadingMore = false
            } finally {
                loading = false
            }
        }
    }

    private fun loadZettaHistory() {
        val raw = runCatching {
            PrefManager.getVal<List<SearchHistory>>(PrefName.SortedMangaSH)
        }.getOrDefault(emptyList())
        zettaHistory.clear()
        zettaHistory.addAll(raw.sortedByDescending { it.time }.map { it.search }.distinct())
    }

    private fun saveZettaHistory(term: String) {
        val cleaned = term.trim()
        if (cleaned.isEmpty()) return
        val existing = runCatching {
            PrefManager.getVal<List<SearchHistory>>(PrefName.SortedMangaSH)
        }.getOrDefault(emptyList()).toMutableList()
        existing.removeAll { it.search.equals(cleaned, ignoreCase = true) }
        existing.add(0, SearchHistory(cleaned, System.currentTimeMillis()))
        val trimmed = existing.take(20)
        PrefManager.setVal(PrefName.SortedMangaSH, trimmed)
        zettaHistory.clear()
        zettaHistory.addAll(trimmed.map { it.search })
    }

    private fun initLegacySupportingSearch(intent: Intent) {
        searchRecycler = RecyclerView(this).apply {
            clipToPadding = false
            val side = 16f.px
            setPaddingRelative(side, 0, side, 128f.px)
        }
        setContent { DantotsuTheme { AndroidView({ searchRecycler }, Modifier.fillMaxSize()) } }
        initActivity(this)
        screenWidth = resources.displayMetrics.run { widthPixels / density }

        searchRecycler.updatePaddingRelative(
            top = statusBarHeight,
            bottom = navBarHeight + 80f.px
        )

        val notSet = model.notSet
        initSearchAdapters(intent)
        progressAdapter = ProgressAdapter(searched = model.searched)
        headerAdaptor = SupportingSearchAdapter(this, searchType)

        val gridSize = (screenWidth / 120f).toInt().coerceAtLeast(1)
        val gridLayoutManager = GridLayoutManager(this, gridSize)
        gridLayoutManager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
            override fun getSpanSize(position: Int): Int {
                return when (position) {
                    0 -> gridSize
                    concatAdapter.itemCount - 1 -> gridSize
                    else -> when (style) {
                        0 -> 1
                        else -> gridSize
                    }
                }
            }
        }

        concatAdapter = when (searchType) {
            SearchType.CHARACTER -> ConcatAdapter(headerAdaptor, characterAdaptor, progressAdapter)
            SearchType.STUDIO -> ConcatAdapter(headerAdaptor, studioAdaptor, progressAdapter)
            SearchType.STAFF -> ConcatAdapter(headerAdaptor, staffAdaptor, progressAdapter)
            SearchType.USER -> ConcatAdapter(headerAdaptor, usersAdapter, progressAdapter)
            else -> ConcatAdapter(headerAdaptor, mediaAdaptor, progressAdapter)
        }

        searchRecycler.layoutManager = gridLayoutManager
        searchRecycler.adapter = concatAdapter

        searchRecycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(v: RecyclerView, dx: Int, dy: Int) {
                if (!v.canScrollVertically(1)) {
                    if (model.hasNextPage(searchType) && model.resultsIsNotEmpty(searchType) && !loading) {
                        scope.launch(Dispatchers.IO) {
                            model.loadNextPage(searchType)
                        }
                    }
                }
                super.onScrolled(v, dx, dy)
            }
        })

        when (searchType) {
            SearchType.CHARACTER -> {
                model.getSearch<CharacterSearchResults>(searchType).observe(this) {
                    if (it != null) {
                        model.characterSearchResults.apply {
                            search = it.search
                            page = it.page
                            hasNextPage = it.hasNextPage
                        }
                        val prev = model.characterSearchResults.results.size
                        val newResults = it.results.distinctBy { c -> c.id }.filter { newItem -> model.characterSearchResults.results.none { oldItem -> oldItem.id == newItem.id } }
                        model.characterSearchResults.results.addAll(newResults)
                        characterAdaptor.notifyItemRangeInserted(prev, newResults.size)
                        progressAdapter.loading = it.hasNextPage
                    }
                }
            }
            SearchType.STUDIO -> {
                model.getSearch<StudioSearchResults>(searchType).observe(this) {
                    if (it != null) {
                        model.studioSearchResults.apply {
                            search = it.search
                            page = it.page
                            hasNextPage = it.hasNextPage
                        }
                        val prev = model.studioSearchResults.results.size
                        val newResults = it.results.distinctBy { s -> s.id }.filter { newItem -> model.studioSearchResults.results.none { oldItem -> oldItem.id == newItem.id } }
                        model.studioSearchResults.results.addAll(newResults)
                        studioAdaptor.notifyItemRangeInserted(prev, newResults.size)
                        progressAdapter.loading = it.hasNextPage
                    }
                }
            }
            SearchType.STAFF -> {
                model.getSearch<StaffSearchResults>(searchType).observe(this) {
                    if (it != null) {
                        model.staffSearchResults.apply {
                            search = it.search
                            page = it.page
                            hasNextPage = it.hasNextPage
                        }
                        val prev = model.staffSearchResults.results.size
                        val newResults = it.results.distinctBy { s -> s.id }.filter { newItem -> model.staffSearchResults.results.none { oldItem -> oldItem.id == newItem.id } }
                        model.staffSearchResults.results.addAll(newResults)
                        staffAdaptor.notifyItemRangeInserted(prev, newResults.size)
                        progressAdapter.loading = it.hasNextPage
                    }
                }
            }
            SearchType.USER -> {
                model.getSearch<UserSearchResults>(searchType).observe(this) {
                    if (it != null) {
                        model.userSearchResults.apply {
                            search = it.search
                            page = it.page
                            hasNextPage = it.hasNextPage
                        }
                        val prev = model.userSearchResults.results.size
                        val newResults = it.results.distinctBy { u -> u.id }.filter { newItem -> model.userSearchResults.results.none { oldItem -> oldItem.id == newItem.id } }
                        model.userSearchResults.results.addAll(newResults)
                        usersAdapter.notifyItemRangeInserted(prev, newResults.size)
                        progressAdapter.loading = it.hasNextPage
                    }
                }
            }
            else -> Unit
        }

        searchRecycler.post { runInitialSearchActions(notSet) }
    }

    fun emptyMediaAdapter() {
        searchJob?.cancel()
        loading = false
        if (useZettaSearch) {
            zettaLoading = false
            zettaLoadingMore = false
            zettaResults.clear()
            model.aniMangaSearchResults.results.clear()
            return
        }
        when (searchType) {
            SearchType.CHARACTER -> {
                characterAdaptor.notifyItemRangeRemoved(0, model.characterSearchResults.results.size)
                model.characterSearchResults.results.clear()
            }
            SearchType.STUDIO -> {
                studioAdaptor.notifyItemRangeRemoved(0, model.studioSearchResults.results.size)
                model.studioSearchResults.results.clear()
            }
            SearchType.STAFF -> {
                staffAdaptor.notifyItemRangeRemoved(0, model.staffSearchResults.results.size)
                model.staffSearchResults.results.clear()
            }
            SearchType.USER -> {
                usersAdapter.notifyItemRangeRemoved(0, model.userSearchResults.results.size)
                model.userSearchResults.results.clear()
            }
            else -> Unit
        }
        progressAdapter.loading = false
    }

    private var searchJob: Job? = null
    @Volatile
    private var loading = false
    fun search() {
        if (useZettaSearch) {
            triggerZettaSearch(debounced = false)
            return
        }
        headerAdaptor.setHistoryVisibility(false)
        val size = model.size(searchType)
        model.clearResults(searchType)
        searchRecycler.post {
            when (searchType) {
                SearchType.CHARACTER -> characterAdaptor.notifyItemRangeRemoved(0, size)
                SearchType.STUDIO -> studioAdaptor.notifyItemRangeRemoved(0, size)
                SearchType.STAFF -> staffAdaptor.notifyItemRangeRemoved(0, size)
                SearchType.USER -> usersAdapter.notifyItemRangeRemoved(0, size)
                else -> Unit
            }
        }
        progressAdapter.loading = true
        searchJob?.cancel()
        searchJob = scope.launch(Dispatchers.IO) {
            delay(500)
            try {
                loading = true
                model.loadSearch(searchType)
            } finally {
                loading = false
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    fun recycler() {
        if (!useZettaSearch) return
    }

    private fun runInitialSearchActions(notSet: Boolean) {
        if (isFinishing || isDestroyed) return
        if (!notSet) {
            if (!model.searched) {
                model.searched = true
                headerAdaptor.search?.run()
            }
        } else {
            headerAdaptor.requestFocus?.run()
        }
        if (intent.getBooleanExtra("search", false)) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED)
            search()
        }
    }

    var state: Parcelable? = null
    override fun onPause() {
        if (useZettaSearch) {
            saveZettaHistory(zettaQuery)
        } else if (this::headerAdaptor.isInitialized) {
            headerAdaptor.addHistory()
        }
        super.onPause()
        if (!useZettaSearch && this::searchRecycler.isInitialized) {
            state = searchRecycler.layoutManager?.onSaveInstanceState()
        }
    }

    override fun onResume() {
        super.onResume()
        if (useZettaSearch && !model.notSet) {
            val prefAdult = runCatching { PrefManager.getVal<Boolean>(PrefName.AdultOnly) }.getOrDefault(false)
            if (prefAdult != zettaAdultEnabled) {
                zettaAdultEnabled = prefAdult
                model.aniMangaSearchResults.isAdult = prefAdult
                triggerZettaSearch(debounced = false)
            }
        }
        if (!useZettaSearch && this::searchRecycler.isInitialized) {
            searchRecycler.layoutManager?.onRestoreInstanceState(state)
        }
    }

    private fun initSearchAdapters(intent: Intent) {
        when (searchType) {
            SearchType.ANIME, SearchType.MANGA -> {
                style = PrefManager.getVal(PrefName.SearchStyle)
                var listOnly: Boolean? = intent.getBooleanExtra("listOnly", false)
                if (!listOnly!!) listOnly = null
                val resolvedType = if (!FeatureFlags.ANIME_ENABLED) "MANGA" else (intent.getStringExtra("type") ?: "MANGA")

                if (model.notSet) {
                    model.notSet = false
                    model.aniMangaSearchResults = AniMangaSearchResults(
                        type = resolvedType,
                        isAdult = if (Anilist.adult) intent.getBooleanExtra("hentai", false) else false,
                        onList = listOnly,
                        search = intent.getStringExtra("query"),
                        genres = intent.getStringExtra("genre")?.let { mutableListOf(it) },
                        tags = intent.getStringExtra("tag")?.let { mutableListOf(it) },
                        sort = intent.getStringExtra("sortBy"),
                        status = intent.getStringExtra("status"),
                        source = intent.getStringExtra("source"),
                        format = intent.getStringExtra("format"),
                        countryOfOrigin = intent.getStringExtra("country"),
                        season = if (FeatureFlags.ANIME_ENABLED) intent.getStringExtra("season") else null,
                        seasonYear = if (resolvedType == "ANIME") intent.getStringExtra("seasonYear")?.toIntOrNull() else null,
                        startYear = if (resolvedType == "MANGA") intent.getStringExtra("seasonYear")?.toIntOrNull() else null,
                        results = mutableListOf(),
                        hasNextPage = false
                    )
                }

                aniMangaResult = model.aniMangaSearchResults
                mediaAdaptor = MediaAdaptor(style, model.aniMangaSearchResults.results, this, matchParent = true)
            }
            SearchType.CHARACTER -> {
                if (model.notSet) {
                    model.notSet = false
                    model.characterSearchResults = CharacterSearchResults(search = intent.getStringExtra("query"), results = mutableListOf(), hasNextPage = false)
                }
                characterResult = model.characterSearchResults
                characterAdaptor = CharacterAdapter(model.characterSearchResults.results)
            }
            SearchType.STUDIO -> {
                if (model.notSet) {
                    model.notSet = false
                    model.studioSearchResults = StudioSearchResults(search = intent.getStringExtra("query"), results = mutableListOf(), hasNextPage = false)
                }
                studioResult = model.studioSearchResults
                studioAdaptor = StudioAdapter(model.studioSearchResults.results)
            }
            SearchType.STAFF -> {
                if (model.notSet) {
                    model.notSet = false
                    model.staffSearchResults = StaffSearchResults(search = intent.getStringExtra("query"), results = mutableListOf(), hasNextPage = false)
                }
                staffResult = model.staffSearchResults
                staffAdaptor = AuthorAdapter(model.staffSearchResults.results)
            }
            SearchType.USER -> {
                if (model.notSet) {
                    model.notSet = false
                    model.userSearchResults = UserSearchResults(search = intent.getStringExtra("query"), results = mutableListOf(), hasNextPage = false)
                }
                userResult = model.userSearchResults
                usersAdapter = UsersAdapter(model.userSearchResults.results, grid = true)
            }
        }
    }
}
