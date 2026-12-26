package ani.dantotsu.home

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import android.widget.ImageView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import ani.dantotsu.R
import ani.dantotsu.connections.mapping.IdMapper
import ani.dantotsu.media.CarouselLogoResolver
import ani.dantotsu.media.Media
import ani.dantotsu.media.MediaDetailsActivity
import ani.dantotsu.media.Selected
import ani.dantotsu.settings.saving.PrefManager
import ani.dantotsu.settings.saving.PrefName
import ani.dantotsu.ui.components.NetworkImage
import ani.dantotsu.ui.design.ZettaTokens
import ani.dantotsu.ui.design.ZettaTypography
import kotlinx.coroutines.delay
import java.io.Serializable
import java.util.Locale

internal fun zettaScoreText(media: Media): String? {
    val raw = if (media.userScore != 0) media.userScore else media.meanScore ?: 0
    if (raw <= 0) return null
    val value = raw / 10.0
    return String.format(Locale.US, "%.1f", value)
}

internal fun zettaTotalChapters(media: Media): Int? {
    if (media.manga == null) return null
    val serviceOrMapper = media.manga.totalChapters ?: IdMapper.getCachedChapters(media)
    val extLatest = runCatching {
        PrefManager.getNullableCustomVal("Selected-${media.id}", null, Selected::class.java)
            ?.latest
            ?.toInt()
            ?.takeIf { it > 0 }
    }.getOrNull()
    return when {
        extLatest != null && serviceOrMapper != null -> maxOf(extLatest, serviceOrMapper)
        extLatest != null -> extLatest
        else -> serviceOrMapper
    }
}

internal fun zettaIsReleasing(media: Media): Boolean {
    val status = media.status?.uppercase(Locale.US) ?: return false
    return status == "RELEASING" || status == "PUBLISHING" || status == "CURRENTLY_PUBLISHING" || status == "ONGOING"
}

internal fun zettaChapterProgressText(media: Media): String {
    val read = media.userProgress?.takeIf { it >= 0 }?.toString() ?: "~"
    val total = zettaTotalChapters(media)?.toString() ?: "??"
    return "$read | $total"
}

internal fun openZettaMediaDetails(context: Context, media: Media) {
    if (media.isSkeleton) return
    val intent = Intent(context, MediaDetailsActivity::class.java)
        .putExtra("media", media as Serializable)
    ContextCompat.startActivity(context, intent, null)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ZettaSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    showArrow: Boolean = false,
    onAction: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = ZettaTokens.Spacing.ScreenHorizontal,
                end = ZettaTokens.Spacing.ScreenHorizontal,
                top = ZettaTokens.Spacing.Sm,
                bottom = ZettaTokens.Spacing.Sm,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .combinedClickable(
                    enabled = onLongClick != null,
                    onClick = {},
                    onLongClick = onLongClick,
                ),
        )
        if (onAction != null) {
            if (!actionLabel.isNullOrBlank()) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(ZettaTokens.Shapes.Chip)
                        .clickable(onClick = onAction)
                        .padding(horizontal = ZettaTokens.Spacing.Sm, vertical = ZettaTokens.Spacing.Xs),
                )
            } else if (showArrow) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(ZettaTokens.Shapes.Pill)
                        .clickable(onClick = onAction),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(eltos.simpledialogfragment.R.drawable.ic_arrow_forward),
                        contentDescription = "See all $title",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ZettaScoreBadge(
    score: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 10.dp, bottomEnd = ZettaTokens.Radius.Cover))
            .background(ZettaTokens.Colors.ScoreBadgeBackground)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = score,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 12.sp,
            ),
            color = ZettaTokens.Colors.ScoreBadgeContent,
            maxLines = 1,
        )
        Text(
            text = "★",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 12.sp,
            ),
            color = ZettaTokens.Colors.ScoreBadgeContent,
            maxLines = 1,
        )
    }
}

@Composable
internal fun ZettaReleasingDot(
    modifier: Modifier = Modifier,
    size: Dp = 12.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(1.5.dp)
            .clip(CircleShape)
            .background(ZettaTokens.Colors.StatusReleasing),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ZettaPosterCard(
    media: Media,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 112.dp,
    onLongClick: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val score = remember(media.id, media.userScore, media.meanScore) { zettaScoreText(media) }
    val releasing = remember(media.id, media.status) { zettaIsReleasing(media) }
    val progress = remember(media.id, media.userProgress, media.manga?.totalChapters) {
        zettaChapterProgressText(media)
    }
    val shape = ZettaTokens.Shapes.Cover

    Column(
        modifier = modifier
            .then(if (cardWidth != Dp.Unspecified) Modifier.width(cardWidth) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(
                    if (focused) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    } else {
                        Modifier
                    }
                ),
        ) {
            NetworkImage(
                url = media.cover,
                modifier = Modifier.fillMaxSize(),
                scaleType = ImageView.ScaleType.CENTER_CROP,
            )
            if (releasing) {
                ZettaReleasingDot(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 6.dp),
                )
            }
            if (score != null) {
                ZettaScoreBadge(
                    score = score,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = media.displayTitle(),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                lineHeight = 16.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = progress,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ZettaContinueCard(
    media: Media,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 132.dp,
    onLongClick: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val releasing = remember(media.id, media.status) { zettaIsReleasing(media) }
    val read = media.userProgress ?: 0
    val total = remember(media.id, media.manga?.totalChapters) { zettaTotalChapters(media) }
    val fraction = if (total != null && total > 0) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
    val progressLabel = "${media.userProgress ?: "~"} | ${total ?: "??"}"
    val shape = ZettaTokens.Shapes.Cover

    Column(
        modifier = modifier
            .width(cardWidth)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(
                    if (focused) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    } else {
                        Modifier
                    }
                ),
        ) {
            NetworkImage(
                url = media.cover,
                modifier = Modifier.fillMaxSize(),
                scaleType = ImageView.ScaleType.CENTER_CROP,
            )
            if (releasing) {
                ZettaReleasingDot(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = if (fraction != null) 10.dp else 6.dp),
                )
            }
            if (fraction != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = media.displayTitle(),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                lineHeight = 16.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = progressLabel,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * Ranked trending item matching `07-trending-angka.jpg`:
 * Large hollow/outlined rank numeral rendered behind the left edge of the poster cover.
 * Zero TV/CC/mic badges.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ZettaRankedTrendingCard(
    rank: Int,
    media: Media,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val releasing = remember(media.id, media.status) { zettaIsReleasing(media) }
    val score = remember(media.id, media.userScore, media.meanScore) { zettaScoreText(media) }
    val strokeWidthPx = with(LocalDensity.current) { 2.2.dp.toPx() }
    val coverWidth = 112.dp
    val coverHeight = 168.dp
    val numeralOverlap = if (rank >= 10) 74.dp else 48.dp
    val shape = ZettaTokens.Shapes.Cover

    Column(
        modifier = modifier
            .width(coverWidth + numeralOverlap)
            .onFocusChanged { focused = it.isFocused }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeight),
        ) {
            // Outline rank numeral behind the cover card, clearly visible to the left
            Text(
                text = rank.toString(),
                style = TextStyle(
                    fontFamily = ZettaTypography.BuiltInPoppins,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (rank >= 10) 88.sp else 112.sp,
                    lineHeight = if (rank >= 10) 88.sp else 112.sp,
                    drawStyle = Stroke(
                        width = strokeWidthPx,
                        join = StrokeJoin.Round,
                    ),
                ),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 0.dp, y = 10.dp)
                    .zIndex(0f),
            )
            // Poster cover placed in front of the numeral
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(coverWidth)
                    .aspectRatio(2f / 3f)
                    .zIndex(1f)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .then(
                        if (focused) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                        } else {
                            Modifier
                        }
                    ),
            ) {
                NetworkImage(
                    url = media.cover,
                    modifier = Modifier.fillMaxSize(),
                    scaleType = ImageView.ScaleType.CENTER_CROP,
                )
                if (releasing) {
                    ZettaReleasingDot(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 6.dp, bottom = 6.dp),
                    )
                }
                if (score != null) {
                    ZettaScoreBadge(
                        score = score,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = media.displayTitle(),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 15.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = numeralOverlap)
                .fillMaxWidth(),
        )
    }
}

@Composable
internal fun ZettaSkeletonRow(
    ranked: Boolean = false,
    count: Int = 4,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = ZettaTokens.Spacing.ScreenHorizontal),
        horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Md),
        userScrollEnabled = false,
    ) {
        items(count) {
            Column(
                modifier = Modifier.width(if (ranked) 160.dp else 112.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(ZettaTokens.Shapes.Cover)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(12.dp)
                        .clip(ZettaTokens.Shapes.Badge)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(10.dp)
                        .clip(ZettaTokens.Shapes.Badge)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
            }
        }
    }
}

@Composable
internal fun ZettaEmptyStateCard(
    @DrawableRes iconRes: Int,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = ZettaTokens.Shapes.Card,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ZettaTokens.Spacing.ScreenHorizontal),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZettaTokens.Spacing.Xl, vertical = ZettaTokens.Spacing.Xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Sm),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Button(
                    onClick = onAction,
                    shape = ZettaTokens.Shapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.padding(top = ZettaTokens.Spacing.Xs),
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun ZettaErrorBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = ZettaTokens.Shapes.Cover,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ZettaTokens.Spacing.ScreenHorizontal),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZettaTokens.Spacing.Lg, vertical = ZettaTokens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Md),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_round_wifi_off_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "Retry",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .clip(ZettaTokens.Shapes.Chip)
                    .clickable(onClick = onRetry)
                    .padding(horizontal = ZettaTokens.Spacing.Sm, vertical = ZettaTokens.Spacing.Xs),
            )
        }
    }
}

/**
 * Swipeable Featured Hero Banner / Carousel at the top of Zetta's HomeScreen.
 *
 * Strictly Manga & Novel items only. Uses [CarouselLogoResolver] with bold title fallback,
 * blurred/gradient edge-to-edge backdrop fading into the AMOLED/dark background, cover poster
 * with score badge + releasing dot, 3-line synopsis, status label, and bottom chapter/genre row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ZettaHeroCarousel(
    items: List<Media>,
    topInset: Dp,
    onItemClick: (Media) -> Unit,
    modifier: Modifier = Modifier,
    newChapterBadges: Map<Int, String> = emptyMap(),
) {
    if (items.isEmpty()) return
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { items.size })

    LaunchedEffect(items.size) {
        if (items.size <= 1) return@LaunchedEffect
        while (true) {
            delay(ZettaTokens.Motion.BannerAutoScrollMs)
            val next = (pagerState.currentPage + 1) % items.size
            pagerState.animateScrollToPage(next)
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val media = items[page]
            ZettaHeroSlide(
                media = media,
                topInset = topInset,
                badgeLabel = newChapterBadges[media.id],
                onClick = { onItemClick(media) },
            )
        }

        if (items.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(items.size) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(if (active) 18.dp else 5.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.28f),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ZettaHeroSlide(
    media: Media,
    topInset: Dp,
    badgeLabel: String? = null,
    onClick: () -> Unit,
) {
    val bgColor = MaterialTheme.colorScheme.background
    val score = remember(media.id, media.userScore, media.meanScore) { zettaScoreText(media) }
    val releasing = remember(media.id, media.status) { zettaIsReleasing(media) }
    val totalChapters = remember(media.id, media.manga?.totalChapters) { zettaTotalChapters(media) }
    val chaptersLabel = remember(totalChapters) {
        when {
            totalChapters != null && totalChapters > 0 -> "$totalChapters Chapters"
            else -> "Ongoing"
        }
    }
    val genresLabel = remember(media.id, media.genres) {
        media.genres.take(3).joinToString(" • ")
    }
    val synopsis = remember(media.id, media.description) {
        media.description
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?.let { html ->
                runCatching {
                    AnnotatedString.fromHtml(
                        html.replace("\\n", "<br>").replace("\\\"", "\""),
                    ).text.replace('\n', ' ').trim()
                }.getOrNull()
            }
            ?.takeIf { it.isNotBlank() }
    }
    val statusText = remember(media.id, media.status) {
        media.status?.replace('_', ' ')?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        // Edge-to-edge blurred backdrop smoothly fading into AMOLED/dark background
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(0.dp)),
        ) {
            NetworkImage(
                url = media.banner ?: media.cover,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(18.dp),
                scaleType = ImageView.ScaleType.CENTER_CROP,
            )
            // Soft dark tint so text & floating top bar remain legible
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to bgColor.copy(alpha = 0.62f),
                            0.28f to bgColor.copy(alpha = 0.42f),
                            0.62f to bgColor.copy(alpha = 0.78f),
                            0.90f to bgColor.copy(alpha = 0.96f),
                            1.0f to bgColor,
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to bgColor.copy(alpha = 0.35f),
                            0.5f to Color.Transparent,
                            1.0f to bgColor.copy(alpha = 0.45f),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = topInset + ZettaTokens.Spacing.Xl + ZettaTokens.Spacing.Lg,
                    start = ZettaTokens.Spacing.ScreenHorizontal,
                    end = ZettaTokens.Spacing.ScreenHorizontal,
                    bottom = ZettaTokens.Spacing.Lg,
                ),
            verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Lg),
                verticalAlignment = Alignment.Bottom,
            ) {
                // Left: rounded 16dp cover poster with releasing dot & score badge
                Box(
                    modifier = Modifier
                        .width(112.dp)
                        .aspectRatio(2f / 3f)
                        .clip(ZettaTokens.Shapes.Cover)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    NetworkImage(
                        url = media.cover,
                        modifier = Modifier.fillMaxSize(),
                        scaleType = ImageView.ScaleType.CENTER_CROP,
                    )
                    if (releasing) {
                        ZettaReleasingDot(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 8.dp, bottom = 8.dp),
                        )
                    }
                    if (score != null) {
                        ZettaScoreBadge(
                            score = score,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 4.dp, bottom = 4.dp),
                        )
                    }
                }

                // Right: Logo/Title, synopsis (max 3 lines), uppercase status
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(ZettaTokens.Spacing.Xs),
                ) {
                    ZettaHeroTitle(media = media)
                    if (synopsis != null) {
                        Text(
                            text = synopsis,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                            ),
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.80f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (statusText != null || !badgeLabel.isNullOrBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (statusText != null) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.1.sp,
                                        fontSize = 11.sp,
                                    ),
                                    color = if (releasing) {
                                        ZettaTokens.Colors.StatusReleasing
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    maxLines = 1,
                                )
                            }
                            if (!badgeLabel.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(ZettaTokens.Colors.StatusReleasing.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = badgeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            letterSpacing = 0.4.sp,
                                        ),
                                        color = ZettaTokens.Colors.StatusReleasing,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom row: Chapter count (left) • Genres (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = chaptersLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.90f),
                    maxLines = 1,
                )
                if (genresLabel.isNotBlank()) {
                    Text(
                        text = genresLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = ZettaTokens.Spacing.Md),
                    )
                }
            }
        }
    }
}

@Composable
private fun ZettaHeroTitle(media: Media) {
    var logo by remember(media.id) { mutableStateOf(media.clearLogo) }
    val wantsLogo = remember { PrefManager.getVal<Boolean>(PrefName.CarouselClearLogo) }
    LaunchedEffect(media.id) {
        if (wantsLogo && logo == null) {
            delay(350L)
            logo = runCatching { CarouselLogoResolver.resolve(media) }.getOrNull()
        }
    }
    val url = logo
    if (wantsLogo && !url.isNullOrBlank()) {
        NetworkImage(
            url = url,
            modifier = Modifier
                .height(48.dp)
                .widthIn(max = 190.dp),
            scaleType = ImageView.ScaleType.FIT_START,
        )
    } else {
        Text(
            text = media.displayTitle(),
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 26.sp,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

