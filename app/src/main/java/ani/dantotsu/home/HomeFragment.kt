package ani.dantotsu.home

import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Animatable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LayoutAnimationController
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import ani.dantotsu.MainActivity
import ani.dantotsu.R
import ani.dantotsu.Refresh
import ani.dantotsu.blurImage
import ani.dantotsu.bottomBarOrNull
import ani.dantotsu.connections.anilist.Anilist
import ani.dantotsu.connections.MediaServiceType
import ani.dantotsu.connections.comick.Comick
import ani.dantotsu.connections.mal.MAL
import ani.dantotsu.connections.mangabaka.MangaBaka
import ani.dantotsu.connections.anilist.AnilistHomeViewModel
import ani.dantotsu.connections.anilist.getUserId
import ani.dantotsu.connections.mapping.IdMapper
import ani.dantotsu.currContext
import ani.dantotsu.home.status.UserStatusAdapter
import ani.dantotsu.loadImage
import ani.dantotsu.media.Media
import ani.dantotsu.media.MediaAdaptor
import ani.dantotsu.media.MediaListViewActivity
import ani.dantotsu.media.user.ListActivity
import ani.dantotsu.navBarHeight
import ani.dantotsu.openLinkInBrowser
import ani.dantotsu.profile.ProfileActivity
import ani.dantotsu.profile.User
import ani.dantotsu.setSafeOnClickListener
import ani.dantotsu.setSlideIn
import ani.dantotsu.setSlideUp
import ani.dantotsu.settings.SettingsDialogFragment
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefManager.asLiveBool
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.snackString
import ani.dantotsu.startMainActivity
import ani.dantotsu.statusBarHeight
import ani.dantotsu.tryWithSuspend
import ani.dantotsu.util.Logger
import ani.dantotsu.util.customAlertDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

import androidx.compose.ui.platform.ComposeView
import ani.dantotsu.FeatureFlags
import ani.dantotsu.ui.adaptive.LocalScreenLayout
import androidx.compose.ui.platform.ViewCompositionStrategy
import ani.dantotsu.ui.theme.DantotsuTheme
class HomeFragment : Fragment() {
    private lateinit var ui: HomeScreenState
    private var viewCreated = false
    val model: AnilistHomeViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        ui = HomeScreenState(getString(R.string.hidden))
        val mangaTab = { if (MediaServiceType.current() == MediaServiceType.MANGABAKA) 0 else 2 }
        ui.rows = listOf(
            HomeMediaRow(getString(R.string.continue_watching), R.drawable.ic_round_movie_filter_24, R.string.empty, R.string.browse_anime) { bottomBarOrNull?.selectTabAt(0) },
            HomeMediaRow(getString(R.string.fav_anime), R.drawable.ic_round_heart_broken_24, R.string.empty_fav),
            HomeMediaRow(getString(R.string.planned_anime), R.drawable.ic_round_movie_filter_24, R.string.empty, R.string.browse_anime) { bottomBarOrNull?.selectTabAt(0) },
            HomeMediaRow(getString(R.string.continue_reading), R.drawable.ic_round_import_contacts_24, R.string.empty, R.string.browse_manga) { bottomBarOrNull?.selectTabAt(mangaTab()) },
            HomeMediaRow(getString(R.string.fav_manga), R.drawable.ic_round_heart_broken_24, R.string.empty_fav),
            HomeMediaRow(getString(R.string.planned_manga), R.drawable.ic_round_import_contacts_24, R.string.empty, R.string.browse_manga) { bottomBarOrNull?.selectTabAt(mangaTab()) },
            HomeMediaRow(getString(R.string.recommended), R.drawable.ic_round_auto_awesome_24, R.string.get_recommendations),
            null,
            HomeMediaRow(getString(R.string.missing_sequels), R.drawable.ic_round_movie_filter_24, R.string.no_missing_sequels),
        )
        viewCreated = true
        return ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                DantotsuTheme {
                    if (LocalScreenLayout.current.isBigScreen) BigHomeScreen(ui) else HomeScreen(ui, navBarHeight)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        Refresh.activity.remove(this.hashCode())
        viewCreated = false
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val scope = viewLifecycleOwner.lifecycleScope
        Logger.log("HomeFragment")

        setupHeaderListeners()
        setupScrollAndRefresh()

        // UserData
        loadUserData()

        // List Images
        model.getListImages().observe(viewLifecycleOwner) {
            if (it.isNotEmpty()) {
                ui.animeListImage = it[0] ?: "https://bit.ly/31bsIHq"
                ui.mangaListImage = it[1] ?: "https://bit.ly/2ZGfcuG"
            }
        }

        setupMediaSections(scope)
        setupUserStatusStories()
        setupHiddenItems()
        setupDynamicLayoutAndRefresh(scope)
        setupRateLimitBanner()
    }

    private fun bindUserHeader() {
        ui.userName = when (MediaServiceType.current()) {
            MediaServiceType.MAL -> MAL.username ?: getString(R.string.login)
            MediaServiceType.MANGABAKA -> MangaBaka.username ?: "MangaBaka"
            MediaServiceType.COMICK -> Comick.username ?: "ComicK"
            MediaServiceType.ANILIST -> Anilist.username ?: ""
        }
        ui.avatarTick++
    }

    private fun bindUserStats() {
        val service = MediaServiceType.current()
        ui.showEpisodes = service != MediaServiceType.MANGABAKA
        when (service) {
            MediaServiceType.ANILIST -> {
                ui.episodes = Anilist.episodesWatched.toString()
                ui.chapters = Anilist.chapterRead.toString()
            }
            MediaServiceType.MAL -> {
                ui.episodes = MAL.episodesWatched?.toString() ?: "—"
                ui.chapters = MAL.chaptersRead?.toString() ?: "—"
            }
            MediaServiceType.MANGABAKA -> ui.chapters = MangaBaka.chaptersRead?.toString() ?: "—"
            MediaServiceType.COMICK -> {
                ui.episodes = Comick.episodesWatched?.toString() ?: "—"
                ui.chapters = Comick.chaptersRead?.toString() ?: "—"
            }
        }
        updateNotificationDot()
    }

    private fun updateNotificationDot() {
        ui.notificationVisible = FeatureFlags.ANIME_ENABLED &&
            MediaServiceType.current() == MediaServiceType.ANILIST &&
            Anilist.unreadNotificationCount > 0 &&
            PrefManager.getVal<Boolean>(PrefName.ShowNotificationRedDot) == true
        ui.notificationCount = Anilist.unreadNotificationCount
    }

    private fun bindUserBanner() {
        ui.bannerUrl = when (MediaServiceType.current()) {
            MediaServiceType.MAL -> MAL.avatar
            MediaServiceType.MANGABAKA -> MangaBaka.avatar
            MediaServiceType.COMICK -> Comick.avatar
            MediaServiceType.ANILIST -> Anilist.bg
        }
        ui.bannerTick++
        ui.userDataLoading = false
    }

    private fun bindUserLists() {
        val service = MediaServiceType.current()
        val listUserId = Anilist.userid ?: 0
        val listUsername = when (service) {
            MediaServiceType.MAL -> MAL.username
            MediaServiceType.MANGABAKA -> MangaBaka.username ?: "MangaBaka"
            MediaServiceType.COMICK -> Comick.username ?: "ComicK"
            MediaServiceType.ANILIST -> Anilist.username
        }
        val isMangaBaka = service == MediaServiceType.MANGABAKA
        ui.animeListLabel = if (isMangaBaka) R.string.novel_list else R.string.anime_list
        ui.animeListVisible = FeatureFlags.ANIME_ENABLED || isMangaBaka
        ui.onAnimeList = {
            if (FeatureFlags.ANIME_ENABLED || isMangaBaka) {
                ContextCompat.startActivity(
                    requireActivity(), Intent(requireActivity(), ListActivity::class.java)
                        .putExtra("anime", !isMangaBaka)
                        .apply { if (isMangaBaka) putExtra("isNovel", true) }
                        .putExtra("userId", listUserId)
                        .putExtra("username", listUsername), null
                )
            }
        }
        ui.onMangaList = {
            ContextCompat.startActivity(
                requireActivity(), Intent(requireActivity(), ListActivity::class.java)
                    .putExtra("anime", false)
                    .apply { if (isMangaBaka) putExtra("isNovel", false) }
                    .putExtra("userId", listUserId)
                    .putExtra("username", listUsername), null
            )
        }
        ui.userLoaded = true
    }

    private fun loadUserData() {
        Logger.log("Loading HomeFragment")
        if (activity != null && viewCreated) {
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.Main) {
                if (!viewCreated) return@launch
                bindUserHeader()
                bindUserStats()
                bindUserBanner()
                bindUserLists()
            }
        } else {
            snackString(currContext()?.getString(R.string.please_reload))
        }
    }

    private fun setupHeaderListeners() {
        ui.onSettings = {
            SettingsDialogFragment.newInstance(SettingsDialogFragment.Companion.PageType.HOME)
                .show(requireActivity().supportFragmentManager, "dialog")
        }
        ui.onSearch = {
            SearchBottomSheet.newInstance().show(requireActivity().supportFragmentManager, "search")
        }
        ui.onProfile = {
            HomePageAdapterHelper.openCurrentServiceProfile(requireContext())
        }
        ui.onDantotsuClick = {}
    }

    private fun setupScrollAndRefresh() {
        var reached = false
        val duration = (PrefManager.getVal<Float>(PrefName.AnimationSpeed) * 200).toLong()
        ui.onBottomEdge = { atBottom ->
            val bar = bottomBarOrNull
            if (bar != null) {
                if (atBottom) {
                    reached = true
                    bar.animate().translationZ(0f).setDuration(duration).start()
                    ObjectAnimator.ofFloat(bar, "elevation", 4f, 0f).setDuration(duration).start()
                } else if (reached) {
                    bar.animate().translationZ(12f).setDuration(duration).start()
                    ObjectAnimator.ofFloat(bar, "elevation", 0f, 4f).setDuration(duration).start()
                }
            }
        }
        ui.onRefresh = {
            ui.refreshing = true
            Refresh.activity[1]!!.postValue(true)
        }
    }

    private fun initRow(
        mode: LiveData<ArrayList<Media>>,
        row: HomeMediaRow,
        string: String,
        hideWhenEmpty: Boolean = false
    ) {
        row.visible = true
        row.loading = true
        row.empty = false
        mode.observe(viewLifecycleOwner) { list ->
            if (list != null) {
                row.loading = false
                if (list.isNotEmpty()) {
                    row.visible = true
                    row.empty = false
                    row.submit(list, requireActivity())
                    row.onMore = {
                        MediaListViewActivity.passedMedia = list
                        val intent = Intent(requireContext(), MediaListViewActivity::class.java)
                            .putExtra("title", string)
                        if (string == getString(R.string.recommended)) {
                            intent.putExtra("type", "RECOMMENDED")
                            intent.putExtra("page", model.recommendationPage)
                        }
                        ContextCompat.startActivity(requireContext(), intent, null)
                    }
                } else if (hideWhenEmpty) {
                    row.visible = false
                } else {
                    row.empty = true
                }
            }
        }
    }

    private fun setupMediaSections(scope: kotlinx.coroutines.CoroutineScope) {
        val isMangaOnlyHome = !FeatureFlags.ANIME_ENABLED ||
            MediaServiceType.current() == MediaServiceType.MANGABAKA ||
            MediaServiceType.current() == MediaServiceType.COMICK
        val rows = ui.rows
        if (FeatureFlags.ANIME_ENABLED) {
            initRow(model.getAnimeContinue(), rows[0]!!, getString(R.string.continue_watching), isMangaOnlyHome)
            initRow(model.getAnimeFav(), rows[1]!!, getString(R.string.fav_anime), isMangaOnlyHome)
            initRow(model.getAnimePlanned(), rows[2]!!, getString(R.string.planned_anime), isMangaOnlyHome)
            initRow(model.getMissingSequels(), rows[8]!!, getString(R.string.missing_sequels), true)
        } else {
            listOf(0, 1, 2, 8).forEach { idx ->
                rows[idx]?.visible = false
                rows[idx]?.loading = false
            }
        }
        initRow(model.getMangaContinue(), rows[3]!!, getString(R.string.continue_reading))
        initRow(model.getMangaFav(), rows[4]!!, getString(R.string.fav_manga), isMangaOnlyHome)
        initRow(model.getMangaPlanned(), rows[5]!!, getString(R.string.planned_manga))

        model.getMangaContinue().observe(viewLifecycleOwner) {
            if (viewCreated && it != null) {
                bindUserStats()
                context?.let { ctx ->
                    ani.dantotsu.widgets.zetta.ZettaWidgetPrefs.cacheMediaList(
                        ctx,
                        ani.dantotsu.widgets.zetta.ZettaWidgetSource.CONTINUE_READING,
                        it,
                    )
                }
            }
        }
        model.getMangaFav().observe(viewLifecycleOwner) {
            if (viewCreated && it != null) {
                val combined = (it + model.getMangaPlanned().value.orEmpty()).distinctBy { m -> m.id }
                context?.let { ctx ->
                    ani.dantotsu.widgets.zetta.ZettaWidgetPrefs.cacheMediaList(
                        ctx,
                        ani.dantotsu.widgets.zetta.ZettaWidgetSource.SAVED_LIBRARY,
                        combined,
                    )
                }
            }
        }
        model.getMangaPlanned().observe(viewLifecycleOwner) {
            if (viewCreated && it != null) {
                val combined = (model.getMangaFav().value.orEmpty() + it).distinctBy { m -> m.id }
                context?.let { ctx ->
                    ani.dantotsu.widgets.zetta.ZettaWidgetPrefs.cacheMediaList(
                        ctx,
                        ani.dantotsu.widgets.zetta.ZettaWidgetSource.SAVED_LIBRARY,
                        combined,
                    )
                }
            }
        }

        // Refresh manga cards once IdMapper finishes warming in background so "??" resolves to chapter counts.
        IdMapper.mangaLoadedLiveData.observe(viewLifecycleOwner) { loaded ->
            if (loaded == true) {
                listOf(3, 4, 5, 6).forEach {
                    rows[it]?.adapter?.notifyDataSetChanged()
                    rows[it]?.mediaTick = (rows[it]?.mediaTick ?: 0) + 1
                }
                listOf(
                    ui.recentlyUpdatedMangaRow,
                    ui.recentlyUpdatedManhwaRow,
                    ui.recentlyUpdatedNovelRow,
                    ui.trendingRow,
                    ui.trendingMangaRow,
                    ui.trendingManhwaRow,
                    ui.trendingManhuaRow,
                    ui.trendingNovelRow,
                    ui.topRatedMangaRow,
                    ui.topRatedManhwaRow,
                    ui.topRatedNovelRow,
                ).forEach { it.mediaTick++ }
            }
        }

        initRow(model.getRecommendation(), rows[6]!!, getString(R.string.recommended))
        rows[6]!!.onEndReached = {
            if (model.recommendationHasNextPage && !model.recommendationLoading) {
                scope.launch(Dispatchers.IO) { model.loadMoreRecommendations() }
            }
        }
    }

    private fun bindDiscoveryRow(row: HomeMediaRow, list: ArrayList<Media>, title: String) {
        row.loading = false
        if (list.isNotEmpty()) {
            row.visible = true
            row.empty = false
            row.submitDirect(list)
            row.onMore = {
                MediaListViewActivity.passedMedia = list
                val intent = Intent(requireContext(), MediaListViewActivity::class.java)
                    .putExtra("title", title)
                ContextCompat.startActivity(requireContext(), intent, null)
            }
        } else {
            row.empty = true
            row.submitDirect(arrayListOf())
        }
    }

    private suspend fun fetchRecentlyUpdated(
        service: MediaServiceType,
        mbType: String,
        anilistCountry: String?,
        anilistFormat: String,
        comickCountry: String?,
        jikanType: String,
        forceRefresh: Boolean = false,
    ): ArrayList<Media> = tryWithSuspend {
        when (service) {
            MediaServiceType.MANGABAKA -> MangaBaka.query.getLatestReleases(type = mbType, forceRefresh = forceRefresh)
            MediaServiceType.COMICK -> if (anilistFormat == "NOVEL") {
                arrayListOf()
            } else {
                ArrayList(Comick.query.searchManga(limit = 15, sort = "uploaded", country = comickCountry).results)
            }
            MediaServiceType.MAL -> ArrayList(
                MAL.jikan.search(
                    query = "",
                    endpoint = "manga",
                    type = jikanType,
                    orderBy = "start_date",
                    sort = "desc",
                    sfw = !PrefManager.getVal<Boolean>(PrefName.AdultOnly),
                )?.data?.map { Media(it, false) }.orEmpty()
            )
            MediaServiceType.ANILIST -> ArrayList(
                Anilist.query.searchAniManga(
                    type = "MANGA",
                    perPage = 15,
                    sort = Anilist.sortBy[8], // UPDATED_AT_DESC
                    countryOfOrigin = anilistCountry,
                    format = anilistFormat,
                    adultOnly = PrefManager.getVal(PrefName.AdultOnly),
                )?.results.orEmpty()
            )
        }
    } ?: arrayListOf()

    private suspend fun fetchTopRated(
        service: MediaServiceType,
        mbType: String,
        anilistCountry: String?,
        anilistFormat: String,
        comickCountry: String?,
        malType: String,
        forceRefresh: Boolean = false,
    ): ArrayList<Media> = tryWithSuspend {
        when (service) {
            MediaServiceType.MANGABAKA -> MangaBaka.query.getTopRated(type = mbType, forceRefresh = forceRefresh)
            MediaServiceType.COMICK -> if (anilistFormat == "NOVEL") {
                arrayListOf()
            } else {
                ArrayList(Comick.query.searchManga(limit = 15, sort = "rating", country = comickCountry).results)
            }
            MediaServiceType.MAL -> ArrayList(MAL.query.getMangaRanking(malType, 15)?.data?.map { Media(it.node, false) }.orEmpty())
            MediaServiceType.ANILIST -> ArrayList(
                Anilist.query.searchAniManga(
                    type = "MANGA",
                    perPage = 15,
                    sort = Anilist.sortBy[0], // SCORE_DESC
                    countryOfOrigin = anilistCountry,
                    format = anilistFormat,
                    adultOnly = PrefManager.getVal(PrefName.AdultOnly),
                )?.results.orEmpty()
            )
        }
    } ?: arrayListOf()

    private suspend fun loadDiscoveryRows(forceRefresh: Boolean) = coroutineScope {
        val discoveryRows = listOf(
            ui.recentlyUpdatedMangaRow,
            ui.recentlyUpdatedManhwaRow,
            ui.recentlyUpdatedNovelRow,
            ui.trendingRow,
            ui.trendingMangaRow,
            ui.trendingManhwaRow,
            ui.trendingManhuaRow,
            ui.trendingNovelRow,
            ui.topRatedMangaRow,
            ui.topRatedManhwaRow,
            ui.topRatedNovelRow,
        )
        if (forceRefresh || ui.trendingRow.media.isNullOrEmpty()) {
            withContext(Dispatchers.Main) {
                if (!viewCreated) return@withContext
                discoveryRows.forEach { row ->
                    if (forceRefresh || row.media.isNullOrEmpty()) {
                        row.visible = true
                        row.loading = true
                        row.empty = false
                    }
                }
            }
        }

        val service = MediaServiceType.current()

        // Helper to launch each row independently and paint immediately upon arrival.
        fun launchRow(
            row: HomeMediaRow,
            title: String,
            fetcher: suspend () -> ArrayList<Media>,
        ) = async(Dispatchers.IO) {
            val items = fetcher()
            withContext(Dispatchers.Main) {
                if (viewCreated) bindDiscoveryRow(row, items, title)
            }
            items
        }

        val recentMangaJob = launchRow(ui.recentlyUpdatedMangaRow, "Recently Updated Manga") {
            fetchRecentlyUpdated(service, "manga", "JP", "MANGA", "jp", "manga", forceRefresh)
        }
        val trendingJob = launchRow(ui.trendingRow, "Trending") {
            tryWithSuspend {
                when (service) {
                    MediaServiceType.MANGABAKA -> MangaBaka.query.getTrending(forceRefresh = forceRefresh)
                    MediaServiceType.COMICK -> Comick.query.getTrending()
                    MediaServiceType.MAL -> ArrayList(MAL.jikan.getTopManga(filter = "publishing", limit = 12)?.data?.map { Media(it, false) }.orEmpty())
                    MediaServiceType.ANILIST -> ArrayList(
                        Anilist.query.searchAniManga(
                            type = "MANGA",
                            perPage = 12,
                            sort = Anilist.sortBy[2], // TRENDING_DESC
                            hd = true,
                            adultOnly = PrefManager.getVal(PrefName.AdultOnly),
                        )?.results.orEmpty()
                    )
                }
            } ?: arrayListOf()
        }
        val recentManhwaJob = launchRow(ui.recentlyUpdatedManhwaRow, "Recently Updated Manhwa") {
            fetchRecentlyUpdated(service, "manhwa,manhua", "KR", "MANGA", "kr", "manhwa", forceRefresh)
        }
        val recentNovelJob = launchRow(ui.recentlyUpdatedNovelRow, "Recently Updated Novels") {
            fetchRecentlyUpdated(service, "novel", null, "NOVEL", null, "lightnovel", forceRefresh)
        }
        val mangaJob = launchRow(ui.trendingMangaRow, "Popular Manga") {
            tryWithSuspend {
                when (service) {
                    MediaServiceType.MANGABAKA -> MangaBaka.query.getPopularManga(forceRefresh = forceRefresh)
                    MediaServiceType.COMICK -> Comick.query.getPopularManga()
                    MediaServiceType.MAL -> ArrayList(MAL.query.getMangaRanking("manga", 15)?.data?.map { Media(it.node, false) }.orEmpty())
                    MediaServiceType.ANILIST -> ArrayList(
                        Anilist.query.searchAniManga(
                            type = "MANGA",
                            perPage = 15,
                            sort = Anilist.sortBy[1],
                            countryOfOrigin = "JP",
                            format = "MANGA",
                            adultOnly = PrefManager.getVal(PrefName.AdultOnly),
                        )?.results.orEmpty()
                    )
                }
            } ?: arrayListOf()
        }
        val manhwaJob = launchRow(ui.trendingManhwaRow, "Popular Manhwa") {
            tryWithSuspend {
                when (service) {
                    MediaServiceType.MANGABAKA -> MangaBaka.query.getPopularManhwa(forceRefresh = forceRefresh)
                    MediaServiceType.COMICK -> Comick.query.getPopularManhwa()
                    MediaServiceType.MAL -> ArrayList(MAL.query.getMangaRanking("manhwa", 15)?.data?.map { Media(it.node, false) }.orEmpty())
                    MediaServiceType.ANILIST -> ArrayList(
                        Anilist.query.searchAniManga(
                            type = "MANGA",
                            perPage = 15,
                            sort = Anilist.sortBy[1],
                            countryOfOrigin = "KR",
                            format = "MANGA",
                            adultOnly = PrefManager.getVal(PrefName.AdultOnly),
                        )?.results.orEmpty()
                    )
                }
            } ?: arrayListOf()
        }
        val manhuaJob = launchRow(ui.trendingManhuaRow, "Trending Manhua") {
            tryWithSuspend {
                when (service) {
                    MediaServiceType.MANGABAKA -> ArrayList(
                        MangaBaka.query.searchSeries(limit = 15, sortBy = "popularity_asc", type = "manhua", forceRefresh = forceRefresh).results
                    )
                    MediaServiceType.COMICK -> ArrayList(
                        Comick.query.searchManga(limit = 15, sort = "follow", country = "cn").results
                    )
                    MediaServiceType.MAL -> ArrayList(MAL.query.getMangaRanking("manhua", 15)?.data?.map { Media(it.node, false) }.orEmpty())
                    MediaServiceType.ANILIST -> ArrayList(
                        Anilist.query.searchAniManga(
                            type = "MANGA",
                            perPage = 15,
                            sort = Anilist.sortBy[1],
                            countryOfOrigin = "CN",
                            format = "MANGA",
                            adultOnly = PrefManager.getVal(PrefName.AdultOnly),
                        )?.results.orEmpty()
                    )
                }
            } ?: arrayListOf()
        }
        val novelJob = launchRow(ui.trendingNovelRow, "Popular Novels") {
            tryWithSuspend {
                when (service) {
                    MediaServiceType.MANGABAKA -> MangaBaka.query.getTrendingNovels(forceRefresh = forceRefresh)
                    MediaServiceType.COMICK -> arrayListOf()
                    MediaServiceType.MAL -> ArrayList(MAL.query.getMangaRanking("novels", 15)?.data?.map { Media(it.node, false) }.orEmpty())
                    MediaServiceType.ANILIST -> ArrayList(
                        Anilist.query.searchAniManga(
                            type = "MANGA",
                            perPage = 15,
                            sort = Anilist.sortBy[1],
                            format = "NOVEL",
                            adultOnly = PrefManager.getVal(PrefName.AdultOnly),
                        )?.results.orEmpty()
                    )
                }
            } ?: arrayListOf()
        }
        val topMangaJob = launchRow(ui.topRatedMangaRow, "Top Rated Manga") {
            fetchTopRated(service, "manga", "JP", "MANGA", "jp", "manga", forceRefresh)
        }
        val topManhwaJob = launchRow(ui.topRatedManhwaRow, "Top Rated Manhwa") {
            fetchTopRated(service, "manhwa,manhua", "KR", "MANGA", "kr", "manhwa", forceRefresh)
        }
        val topNovelJob = launchRow(ui.topRatedNovelRow, "Top Rated Novels") {
            fetchTopRated(service, "novel", null, "NOVEL", null, "novels", forceRefresh)
        }

        val recentManga = recentMangaJob.await()
        val recentManhwa = recentManhwaJob.await()
        val recentNovel = recentNovelJob.await()
        val trending = trendingJob.await()
        val manga = mangaJob.await()
        val manhwa = manhwaJob.await()
        val manhua = manhuaJob.await()
        val novel = novelJob.await()
        val topManga = topMangaJob.await()
        val topManhwa = topManhwaJob.await()
        val topNovel = topNovelJob.await()

        withContext(Dispatchers.Main) {
            if (!viewCreated) return@withContext
            context?.let { ctx ->
                val updates = (recentManga + recentManhwa + recentNovel).distinctBy { it.id }
                if (updates.isNotEmpty()) {
                    ani.dantotsu.widgets.zetta.ZettaWidgetPrefs.cacheMediaList(
                        ctx,
                        ani.dantotsu.widgets.zetta.ZettaWidgetSource.NEW_UPDATES,
                        updates,
                        isNewUpdate = true,
                    )
                }
                val trendFeed = (trending + manga + manhwa + novel).distinctBy { it.id }
                if (trendFeed.isNotEmpty()) {
                    ani.dantotsu.widgets.zetta.ZettaWidgetPrefs.cacheMediaList(
                        ctx,
                        ani.dantotsu.widgets.zetta.ZettaWidgetSource.TRENDING,
                        trendFeed,
                    )
                }
            }

            val anyLoaded = recentManga.isNotEmpty() || recentManhwa.isNotEmpty() || recentNovel.isNotEmpty() ||
                trending.isNotEmpty() || manga.isNotEmpty() || manhwa.isNotEmpty() ||
                manhua.isNotEmpty() || novel.isNotEmpty() ||
                topManga.isNotEmpty() || topManhwa.isNotEmpty() || topNovel.isNotEmpty()
            ui.offlineError = if (!anyLoaded) {
                "Offline or unreachable — showing cached library items only."
            } else {
                null
            }
        }
    }

    private fun setupUserStatusStories() {
        fun storiesEnabled() = PrefManager.getVal<List<Boolean>>(PrefName.HomeLayout)
            .getOrElse(7) { true } && MediaServiceType.current() == MediaServiceType.ANILIST
        ui.statusVisible = storiesEnabled()
        ui.statusLoading = storiesEnabled()
        var latestStatusUsers: ArrayList<User> = arrayListOf()
        model.getUserStatus().observe(viewLifecycleOwner) { users ->
            if (MediaServiceType.current() != MediaServiceType.ANILIST) {
                latestStatusUsers = arrayListOf()
                ui.statusLoading = false
                ui.statusVisible = false
                return@observe
            }
            when {
                users == null -> {
                    if (storiesEnabled()) {
                        ui.statusVisible = true
                        ui.statusLoading = true
                    }
                }
                users.isNotEmpty() -> {
                    latestStatusUsers = users
                    ui.statusLoading = false
                    ui.statusVisible = true
                    ui.statusAdapter = UserStatusAdapter(users)
                }
                else -> {
                    latestStatusUsers = arrayListOf()
                    ui.statusLoading = false
                    ui.statusVisible = false
                }
            }
        }
        PrefManager.getLiveVal(PrefName.RefreshStatus, false).asLiveBool()
            .observe(viewLifecycleOwner) {
                if (latestStatusUsers.isNotEmpty()) {
                    ui.statusAdapter = UserStatusAdapter(latestStatusUsers)
                }
            }
    }

    private fun setupHiddenItems() {
        val hidden = ui.hidden
        hidden.visible = false
        hidden.loading = false
        hidden.onTitleLongClick = { hidden.visible = false }
        model.getHidden().observe(viewLifecycleOwner) { list ->
            val watching = ui.rows[0]!!
            if (!list.isNullOrEmpty()) {
                hidden.submit(list, requireActivity())
                watching.onTitleLongClick = { hidden.visible = true }
                hidden.onMore = {
                    MediaListViewActivity.passedMedia = list
                    ContextCompat.startActivity(
                        requireActivity(),
                        Intent(requireActivity(), MediaListViewActivity::class.java)
                            .putExtra("title", getString(R.string.hidden)),
                        null
                    )
                }
            } else {
                watching.onTitleLongClick = { snackString(getString(R.string.no_hidden_items)) }
            }
        }
    }

    private fun showRescueModeOfflineDialog(ctx: Context) {
        if (!isAdded || !viewCreated) return
        ctx.customAlertDialog().apply {
            setTitle(R.string.rescue_mode_prompt_title)
            setMessage(R.string.rescue_mode_offline_prompt_message)
            setPosButton(R.string.use_offline_cache) {
                Anilist.anilistDisabledSignal = false
                snackString(ctx.getString(R.string.offline_mode_active))
            }
            setNeutralButton(R.string.rescue_mode_enable) {
                PrefManager.setVal(PrefName.RescueMode, true)
                Anilist.anilistDisabledSignal = false
                (activity as? MainActivity)?.serviceChanged()
                    ?: activity?.let { startMainActivity(it) }
            }
            setNegButton(R.string.cancel) {
                Anilist.anilistDisabledSignal = false
            }
            show()
        }
    }

    private fun applyDynamicHomeLayout(): Boolean {
        val service = MediaServiceType.current()
        val show: List<Boolean> = ani.dantotsu.settings.HomeLayoutPrefs.show(service)
        val order: List<Int> = ani.dantotsu.settings.HomeLayoutPrefs.order(service)
        ui.shown = List(9) { show.getOrElse(it) { true } }
        // the social feed (7) is not in the saved order: the old layout kept it fixed above the rest
        ui.order = order.filter { it in 0 until 9 }.distinct()
            .let { o -> o + (0 until 9).filter { it != ani.dantotsu.settings.HomeLayoutPrefs.SOCIAL && it !in o } }
        return ui.shown.none { it }
    }

    private fun setupDynamicLayoutAndRefresh(scope: kotlinx.coroutines.CoroutineScope) {
        model.empty.observe(viewLifecycleOwner) { isEmpty ->
            if (viewCreated) {
                ui.empty = isEmpty == true
                ui.emptyTick++
            }
        }

        var running = false
        val live = Refresh.activity.getOrPut(1) { MutableLiveData(true) }
        live.observe(viewLifecycleOwner) { shouldRefresh ->
            if (shouldRefresh && !running) {
                running = true
                scope.launch {
                    performHomeRefresh(live)
                    running = false
                }
            }
        }
    }

    private fun setupRateLimitBanner() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // collectLatest: a new state stops the previous countdown
                // follows service switches too: the banner is AniList's, so other services never show it
                Anilist.rateLimitState.combine(MediaServiceType.selections) { state, _ -> state }.collectLatest { state ->
                    if (!viewCreated) return@collectLatest
                    val onAnilist = MediaServiceType.current() == MediaServiceType.ANILIST
                    val showBanner = onAnilist && (state.waiting || state.exhausted)
                    ui.rateLimitVisible = showBanner
                    if (!showBanner) return@collectLatest
                    ui.rateLimitProgress = state.waiting
                    // redrawn every second, so the seconds count down while AniList is waited on
                    while (true) {
                        val remainingSec = ((state.retryAtEpochMs - System.currentTimeMillis() + 999L) / 1000L).coerceAtLeast(0L)
                        // AniList's own words when it sent some, else the generic ones
                        val apiMessage = state.message
                        ui.rateLimitText = when {
                            apiMessage != null && state.waiting && remainingSec > 0L ->
                                getString(R.string.anilist_rate_limit_api_waiting, apiMessage, remainingSec)
                            apiMessage != null -> getString(R.string.anilist_rate_limit_api, apiMessage)
                            state.waiting && remainingSec > 0L ->
                                getString(R.string.anilist_rate_limit_waiting, remainingSec)
                            state.waiting ->
                                getString(R.string.anilist_rate_limit_waiting_short)
                            else ->
                                getString(R.string.anilist_rate_limit_exhausted)
                        }
                        if (!state.waiting || remainingSec <= 0L) break
                        delay(1000L - System.currentTimeMillis() % 1000L)
                    }
                }
            }
        }
    }

    private suspend fun ensureUserDataLoaded(rescueMode: Boolean) {
        withContext(Dispatchers.IO) {
            when (MediaServiceType.current()) {
                MediaServiceType.MAL -> {
                    if (MAL.token != null && (MAL.episodesWatched == null || MAL.avatar == null)) {
                        tryWithSuspend { MAL.query.getUserData() }
                    }
                }
                MediaServiceType.MANGABAKA -> {
                    if (MangaBaka.token != null && MangaBaka.avatar == null) {
                        tryWithSuspend { MangaBaka.query.getUserData() }
                    }
                }
                MediaServiceType.COMICK -> {
                    if (Comick.token != null && Comick.avatar == null) {
                        tryWithSuspend { Comick.query.getUserData() }
                    }
                }
                MediaServiceType.ANILIST -> {
                    if (Anilist.userid == null) {
                        Anilist.userid =
                            PrefManager.getNullableVal<String>(PrefName.AnilistUserId, null)
                                ?.toIntOrNull()
                    }
                    getUserId(context) {}
                }
            }
        }
        withContext(Dispatchers.Main) {
            if (activity != null && viewCreated) {
                loadUserData()
            }
        }
    }

    private suspend fun performHomeRefresh(
        live: MutableLiveData<Boolean>
    ) = coroutineScope {
        if (viewCreated) {
            val rescueMode: Boolean = PrefManager.getVal(PrefName.RescueMode)
            val isAnilist = MediaServiceType.current() == MediaServiceType.ANILIST
            val userDataJob = async(Dispatchers.IO) { ensureUserDataLoaded(rescueMode) }

            if (Anilist.anilistDisabledSignal && isAnilist) {
                withContext(Dispatchers.Main) {
                    context?.let { showRescueModeOfflineDialog(it) }
                }
            }

            val empty = withContext(Dispatchers.Main) {
                applyDynamicHomeLayout()
            }

            val isPullToRefresh = ui.refreshing
            val discoveryJob = async(Dispatchers.IO) { loadDiscoveryRows(forceRefresh = isPullToRefresh) }
            val homeJob = async(Dispatchers.IO) { model.initHomePage(forceRefresh = isPullToRefresh) }
            val bannerJob = if (isAnilist) {
                async(Dispatchers.IO) { model.setListImages() }
            } else null
            val statusJob = if (isAnilist && FeatureFlags.ANIME_ENABLED) {
                async(Dispatchers.IO) { model.initUserStatus(forceRefresh = isPullToRefresh) }
            } else null
            val homeLoaded = homeJob.await()
            model.loaded = homeLoaded
            userDataJob.await()
            discoveryJob.await()
            bannerJob?.await()
            statusJob?.await()

            withContext(Dispatchers.Main) {
                model.empty.postValue(empty)
                ui.hidden.visible = false
            }

            live.postValue(false)
            ui.refreshing = false
        }
    }

    override fun onResume() {
        if (!model.loaded) Refresh.activity[1]!!.postValue(true)
        if (viewCreated) updateNotificationDot()
        super.onResume()
    }
}
