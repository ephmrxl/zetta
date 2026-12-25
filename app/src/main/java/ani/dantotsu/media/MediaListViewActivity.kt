package ani.dantotsu.media

import android.os.Bundle
import android.view.Window
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import ani.dantotsu.R
import ani.dantotsu.connections.anilist.Anilist
import ani.dantotsu.getThemeColor
import ani.dantotsu.hideSystemBarsExtendView
import ani.dantotsu.home.openZettaMediaDetails
import ani.dantotsu.home.zettaIsReleasing
import ani.dantotsu.initActivity
import ani.dantotsu.others.getSerialized
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.themes.ThemeManager
import ani.dantotsu.ui.components.ZettaFilterChipItem
import ani.dantotsu.ui.components.ZettaMediaGridScreen
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.theme.DantotsuTheme
import ani.dantotsu.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaListViewActivity : AppCompatActivity() {
    private var baseTitle by mutableStateOf("")
    private var loadingMore by mutableStateOf(false)
    private var hasNextPageState by mutableStateOf(true)
    private var pageState by mutableIntStateOf(1)
    private var errorMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeManager(this).applyTheme()
        initActivity(this)
        configureSystemBars()

        val passed = passedMedia ?: intent.getSerialized("media") as? ArrayList<Media> ?: ArrayList()
        if (passedMedia != null) passedMedia = null
        val mediaList = mutableStateListOf<Media>().apply { addAll(passed) }
        baseTitle = intent.getStringExtra("title") ?: getString(R.string.recommended)
        pageState = intent.getIntExtra("page", 1)

        setContent {
            DantotsuTheme {
                var mode by remember { mutableIntStateOf(PrefManager.getCustomVal("mediaView", 0)) }
                var selectedFilter by remember { mutableStateOf("all") }
                val gridState = rememberLazyGridState()
                val paging = isRecommended() && !PrefManager.getVal<Boolean>(PrefName.RescueMode)

                val filters = remember(selectedFilter) {
                    listOf(
                        ZettaFilterChipItem("all", "All", selectedFilter == "all"),
                        ZettaFilterChipItem("releasing", "Releasing", selectedFilter == "releasing"),
                        ZettaFilterChipItem("completed", "Completed", selectedFilter == "completed"),
                        ZettaFilterChipItem("score", "Top Score", selectedFilter == "score"),
                        ZettaFilterChipItem("chapters", "Most Chapters", selectedFilter == "chapters"),
                    )
                }

                val displayedItems by remember(selectedFilter) {
                    derivedStateOf {
                        when (selectedFilter) {
                            "releasing" -> mediaList.filter { zettaIsReleasing(it) }
                            "completed" -> mediaList.filter {
                                it.status.equals("FINISHED", ignoreCase = true) ||
                                    it.status.equals("COMPLETED", ignoreCase = true)
                            }
                            "score" -> mediaList.sortedByDescending {
                                if (it.userScore != 0) it.userScore else it.meanScore ?: 0
                            }
                            "chapters" -> mediaList.sortedByDescending { it.manga?.totalChapters ?: 0 }
                            else -> mediaList.toList()
                        }
                    }
                }

                if (paging) {
                    PagingEffect(gridState, mediaList)
                }

                val onLoadMoreAction: (() -> Unit)? = if (paging) {
                    {
                        errorMessage = null
                        hasNextPageState = true
                    }
                } else {
                    null
                }

                val columns = if (mode == 1) 1 else 3
                ZettaMediaGridScreen(
                    items = displayedItems,
                    title = baseTitle,
                    subtitle = "${displayedItems.size} titles",
                    largeTitle = false,
                    onBack = { finish() },
                    topBarActions = {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(ZettaTokens.Shapes.Pill)
                                .clickable {
                                    mode = 1
                                    PrefManager.setCustomVal("mediaView", 1)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_round_view_list_24),
                                contentDescription = "List view",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .size(20.dp)
                                    .alpha(if (mode == 1) 1f else 0.38f),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(ZettaTokens.Shapes.Pill)
                                .clickable {
                                    mode = 0
                                    PrefManager.setCustomVal("mediaView", 0)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_round_grid_view_24),
                                contentDescription = "Grid view",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .size(20.dp)
                                    .alpha(if (mode != 1) 1f else 0.38f),
                            )
                        }
                    },
                    columns = columns,
                    gridState = gridState,
                    filters = filters,
                    onFilterClick = { chip -> selectedFilter = chip.id },
                    isLoading = false,
                    isLoadingMore = loadingMore,
                    hasNextPage = paging && hasNextPageState && selectedFilter == "all",
                    onLoadMore = if (paging && hasNextPageState && selectedFilter == "all") {
                        onLoadMoreAction
                    } else {
                        null
                    },
                    errorMessage = errorMessage,
                    onRetry = {
                        errorMessage = null
                        hasNextPageState = true
                    },
                    emptyMessage = if (selectedFilter == "all") {
                        "No titles in this list yet."
                    } else {
                        "No titles match this filter."
                    },
                    emptyActionLabel = if (selectedFilter != "all") "Show all" else null,
                    onEmptyAction = { selectedFilter = "all" },
                    includeBottomNavPadding = false,
                    onItemClick = { media -> openZettaMediaDetails(this@MediaListViewActivity, media) },
                    onItemLongClick = { media ->
                        if (!media.isSkeleton && supportFragmentManager.findFragmentByTag("list") == null) {
                            MediaListDialogSmallFragment.newInstance(media)
                                .show(supportFragmentManager, "list")
                        }
                    },
                    listItemContent = { media ->
                        MediaLargeCard(media, this@MediaListViewActivity)
                    },
                )
            }
        }
    }

    private fun configureSystemBars() {
        if (!PrefManager.getVal<Boolean>(PrefName.ImmersiveMode)) {
            this.window.statusBarColor = ContextCompat.getColor(this, R.color.nav_bg_inv)
        } else {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            hideSystemBarsExtendView()
        }
        val surface = getThemeColor(com.google.android.material.R.attr.colorSurface)
        window.statusBarColor = surface
        window.navigationBarColor = surface
    }

    @Composable
    private fun PagingEffect(gridState: LazyGridState, mediaList: MutableList<Media>) {
        LaunchedEffect(gridState) {
            snapshotFlow { !gridState.canScrollForward }.collect { atEnd ->
                if (atEnd && hasNextPageState && !loadingMore && mediaList.isNotEmpty()) {
                    loadingMore = true
                    val (added, curPage, more, error) = withContext(Dispatchers.IO) {
                        loadMoreRecommendations(pageState, mediaList.toList(), hasNextPageState)
                    }
                    pageState = curPage
                    hasNextPageState = more
                    if (error != null) {
                        errorMessage = error
                    } else {
                        errorMessage = null
                    }
                    if (added.isNotEmpty()) {
                        mediaList.addAll(added)
                    }
                    loadingMore = false
                }
            }
        }
    }

    private fun isRecommended(): Boolean =
        intent.getStringExtra("type") == "RECOMMENDED" ||
            intent.getStringExtra("title") == getString(R.string.recommended)

    /** Fetches the next page(s) of recommendations that are not already listed. */
    private suspend fun loadMoreRecommendations(
        startPage: Int,
        existing: List<Media>,
        hasNext: Boolean,
    ): PagingResult {
        var page = startPage
        var hasNextPage = hasNext
        val added = arrayListOf<Media>()
        var attempts = 0
        var curPage = page
        var error: String? = null
        while (added.isEmpty() && hasNextPage && attempts < 3) {
            attempts++
            curPage++
            try {
                val (newMedia, more) = Anilist.query.getRecommendations(curPage)
                hasNextPage = more
                page = curPage
                val ids = existing.map { it.id }.toSet()
                added.addAll(newMedia.filter { it.id !in ids })
            } catch (e: Exception) {
                Logger.log("Failed to load more recommendations: ${e.message}")
                error = "Failed to load more items. Tap Retry."
                break
            }
        }
        return PagingResult(added, page, hasNextPage, error)
    }

    private data class PagingResult(
        val added: List<Media>,
        val page: Int,
        val hasNextPage: Boolean,
        val error: String?,
    )

    companion object {
        var passedMedia: ArrayList<Media>? = null
    }
}
