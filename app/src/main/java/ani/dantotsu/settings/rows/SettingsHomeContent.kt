package ani.dantotsu.settings.rows

import ani.dantotsu.zoomEntrance
import androidx.compose.foundation.lazy.rememberLazyListState
import ani.dantotsu.ui.components.fadingEdges
import ani.dantotsu.ui.theme.padding
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.content.Intent
import ani.dantotsu.R
import ani.dantotsu.connections.anilist.Anilist
import ani.dantotsu.connections.comick.Comick
import ani.dantotsu.connections.mal.MAL
import ani.dantotsu.connections.mangabaka.MangaBaka
import ani.dantotsu.settings.SettingsAccountActivity
import ani.dantotsu.settings.search.SearchableSetting
import ani.dantotsu.ui.components.ZettaTopBar
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.theme.PoppinsFamily
import ani.dantotsu.ui.tv.rememberTvEditState
import ani.dantotsu.ui.tv.tvClickToEdit
import kotlinx.coroutines.launch

/** What the logo and the footer do; the activity owns the behaviour. */
class SettingsHomeActions(
    val onBack: () -> Unit,
    val onLogoClick: () -> Unit,
    val onLogoLongClick: (() -> Unit)?,
    val onCoffee: () -> Unit,
    val onDiscord: () -> Unit,
    val onForgejo: () -> Unit,
    val onVersionClick: (() -> Unit)?,
    val onResultClick: (SearchableSetting) -> Unit,
    val onVersionLongClick: () -> Unit,
)

fun SettingsHomeActions.withVersionClick(onClick: () -> Unit) = SettingsHomeActions(
    onBack, onLogoClick, onLogoLongClick, onCoffee, onDiscord, onForgejo, onClick, onResultClick, onVersionLongClick,
)

/** The settings home: floating ZettaTopBar, search pill, Account/Sync summary card, grouped cards, and footer. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsHomeContent(
    items: List<ScreenItem>,
    host: SettingsHost,
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<SearchableSetting>,
    versionText: String,
    topInset: Dp,
    bottomInset: Dp,
    actions: SettingsHomeActions,
) {
    val focus = LocalFocusManager.current
    val density = LocalDensity.current
    val imeVisible = WindowInsets.isImeVisible
    // The keyboard takes the first back itself, then back clears the search, then leaves.
    BackHandler(enabled = !imeVisible) {
        if (query.isNotBlank()) onQueryChange("") else actions.onBack()
    }
    LaunchedEffect(imeVisible) { if (!imeVisible) focus.clearFocus() }

    val searching = query.isNotBlank()
    val state = rememberLazyListState()
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    val topBarHeight = with(density) { topBarHeightPx.toDp() }.coerceAtLeast(
        topInset + ZettaTokens.Spacing.TopBarLargeMinHeight,
    )
    val isScrolled by remember {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 12 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(
                top = topBarHeight + ZettaTokens.Spacing.Sm,
                bottom = bottomInset + ZettaTokens.Spacing.NavBarHeight + ZettaTokens.Spacing.Xl,
            ),
            modifier = Modifier
                .fillMaxSize()
                .fadingEdges(state)
                // A tap outside the search bar closes the keyboard.
                .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } },
        ) {
            item(key = "home-search") { SearchPill(query, onQueryChange) }
            if (!searching) {
                item(key = "home-sync-card") { AccountSyncSummaryCard(host) }
            }
            when {
                searching && results.isEmpty() -> item(key = "home-empty") { EmptyResults() }
                searching -> itemsIndexed(results, key = { _, r -> "${r.targetActivity.name}:${r.rowId}" }) { i, r ->
                    SectionCard(first = i == 0, last = i == results.lastIndex, topMargin = 0.dp) {
                        SearchResultRow(r) { actions.onResultClick(r) }
                    }
                }
                else -> settingsItems(items, host, tick = 0, iconSlot = true, highlightId = null, onToggleSection = {})
            }
            if (!searching) item(key = "home-footer") { Footer(versionText, actions) }
        }

        // Floating ZettaTopBar with scrolled glass treatment (glass ONLY on floating chrome)
        ZettaTopBar(
            title = stringResource(R.string.settings),
            largeTitle = true,
            onBack = actions.onBack,
            scrolled = isScrolled,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(2f)
                .onSizeChanged { topBarHeightPx = it.height },
        )
    }
}

@Composable
private fun AccountSyncSummaryCard(host: SettingsHost) {
    val context = LocalContext.current
    val services = remember {
        listOf(
            "MangaBaka" to (MangaBaka.token != null),
            "ComicK" to (Comick.token != null),
            "AniList" to (Anilist.token != null),
            "MAL" to (MAL.token != null),
        )
    }
    val connectedCount = services.count { it.second }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = ZettaTokens.Shapes.Card,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = ZettaTokens.Spacing.ScreenHorizontal,
                end = ZettaTokens.Spacing.ScreenHorizontal,
                bottom = ZettaTokens.Spacing.Sm,
            )
            .clip(ZettaTokens.Shapes.Card)
            .clickable {
                host.activity.startActivity(Intent(context, SettingsAccountActivity::class.java))
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZettaTokens.Spacing.Lg, vertical = ZettaTokens.Spacing.Md),
            verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_round_person_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(ZettaTokens.Spacing.Md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.accounts),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = if (connectedCount > 0) {
                            "$connectedCount connected • Tap to manage sync"
                        } else {
                            "Sign in to sync your reading library"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_round_arrow_back_ios_new_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(180f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
            ) {
                services.forEach { (name, connected) ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(ZettaTokens.Shapes.Chip)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (connected) ZettaTokens.Colors.StatusReleasing
                                    else MaterialTheme.colorScheme.outline,
                                ),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = if (connected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (connected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchPill(query: String, onQueryChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val editState = rememberTvEditState()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                start = ZettaTokens.Spacing.ScreenHorizontal,
                end = ZettaTokens.Spacing.ScreenHorizontal,
                bottom = ZettaTokens.Spacing.Md,
            )
            .heightIn(min = 52.dp)
            .clip(ZettaTokens.Shapes.Pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_round_search_24),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Box(Modifier.weight(1f).padding(start = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    stringResource(R.string.search_settings),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = TextStyle(fontFamily = PoppinsFamily, fontSize = 15.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                readOnly = editState.readOnly,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = PoppinsFamily, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { editState.deactivate(); focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().tvClickToEdit(editState),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_round_close_24),
                    contentDescription = stringResource(com.google.android.material.R.string.clear_text_end_icon_content_description),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EmptyResults() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.ic_round_search_24),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(64.dp)
                .alpha(0.4f),
        )
        Text(
            stringResource(R.string.no_settings_found),
            color = MaterialTheme.colorScheme.onSurface,
            style = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp),
            modifier = Modifier.padding(top = 12.dp),
        )
        Text(
            stringResource(R.string.search_settings_no_results_desc),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = TextStyle(fontFamily = PoppinsFamily, fontSize = 13.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = 4.dp)
                .alpha(0.6f),
        )
    }
}

@Composable
private fun SearchResultRow(item: SearchableSetting, onClick: () -> Unit) {
    Row(
        Modifier
            .zoomEntrance()
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(item.icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(end = 16.dp)
                .size(24.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                item.title,
                color = MaterialTheme.colorScheme.onSurface,
                style = TextStyle(fontFamily = PoppinsFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
            )
            if (!item.desc.isNullOrBlank()) {
                Text(
                    item.desc,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = TextStyle(fontFamily = PoppinsFamily, fontSize = 12.sp),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (item.breadcrumbs.isNotBlank()) {
                Text(
                    item.breadcrumbs,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = TextStyle(fontFamily = PoppinsFamily, fontSize = 11.sp),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Icon(
            painterResource(R.drawable.ic_round_arrow_back_ios_new_24),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(start = 8.dp)
                .size(24.dp)
                .rotate(180f),
        )
    }
}

@Composable
private fun Footer(versionText: String, actions: SettingsHomeActions) {
    val body = TextStyle(fontFamily = PoppinsFamily, fontSize = 14.sp, textAlign = TextAlign.Center)
    val onBg = MaterialTheme.colorScheme.onBackground
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.donate_desc),
            color = onBg,
            style = body.copy(fontWeight = FontWeight.Bold),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 32.dp),
        )
        // The sponsor button pops once when the screen opens and on every tap.
        val scale = remember { Animatable(1f) }
        val scope = rememberCoroutineScope()
        suspend fun pop() {
            scale.animateTo(1.25f, tween(120))
            scale.animateTo(1f, tween(100))
        }
        LaunchedEffect(Unit) { pop() }
        Image(
            painterResource(R.drawable.ic_github_sponsor_button),
            contentDescription = null,
            modifier = Modifier
                .padding(vertical = 16.dp)
                .scale(scale.value)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    scope.launch { pop() }
                    actions.onCoffee()
                },
        )
        Text(
            stringResource(R.string.donate_goal),
            color = onBg,
            style = body,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .alpha(0.58f),
        )
        Row(Modifier.alpha(0.5f), verticalAlignment = Alignment.CenterVertically) {
            SocialIcon(R.drawable.ic_discord, actions.onDiscord)
            SocialIcon(R.drawable.ic_forgejo, actions.onForgejo)
        }
        Text(
            versionText,
            color = onBg,
            style = body,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 64.dp)
                .alpha(0.58f)
                .combinedClickable(
                    onClick = { actions.onVersionClick?.invoke() },
                    onLongClick = actions.onVersionLongClick,
                ),
        )
    }
}

@Composable
private fun SocialIcon(icon: Int, onClick: () -> Unit) {
    Icon(
        painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .padding(MaterialTheme.padding.small)
            .size(width = 48.dp, height = 64.dp)
            .clickable(onClick = onClick)
            .padding(6.dp),
    )
}
