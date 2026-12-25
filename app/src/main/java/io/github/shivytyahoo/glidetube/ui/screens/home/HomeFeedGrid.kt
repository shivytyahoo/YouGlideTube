package io.github.shivytyahoo.glidetube.ui.screens.home

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.VideoHistoryEntry
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.player.preview.FeedPreviewController
import io.github.shivytyahoo.glidetube.ui.components.FeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.home.ContinueWatchingShelf
import io.github.shivytyahoo.glidetube.ui.components.home.ContinueWatchingShelfDefaults
import io.github.shivytyahoo.glidetube.ui.components.layout.flowBottomContentPadding
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedPreviewSurface
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideFeedProgress
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalBatterySaver
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaShortsShelf
import io.github.shivytyahoo.glidetube.ui.components.shared.card.MediaVideoCard
import io.github.shivytyahoo.glidetube.ui.components.shared.card.VideoCardLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.card.tvFlatCardFocusPadding
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import io.github.shivytyahoo.glidetube.ui.components.shared.feedStripCardWidth
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberFeedGridPlan
import io.github.shivytyahoo.glidetube.ui.tv.focus.ProvideTvRowPivot
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import io.github.shivytyahoo.glidetube.utils.NetworkState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val FEED_FOOTER_MIN_VIDEOS = 100

/** Cards in the first TV shelf before the Continue Watching / Shorts / guest shelves. */
internal const val TV_FIRST_RUN_VIDEOS = 9

/** Scroll must rest this long before the most-visible card starts its muted preview. */
private const val PREVIEW_DWELL_MS = 400L
private val FeedTopPadding = 4.dp

@Composable
internal fun HomeFeedGrid(
    uiState: HomeUiState,
    feedLayout: FeedGridLayout,
    isListView: Boolean,
    gridState: LazyGridState,
    onVideoClick: (Video) -> Unit,
    onEnrichChannelMetadata: (Video) -> Unit,
    onContinueWatchingClick: (VideoHistoryEntry) -> Unit,
    onContinueWatchingRemove: (String) -> Unit,
    onShortClick: (List<Video>, Video) -> Unit,
    onSeeAllHistory: () -> Unit,
    onOpenShortsFeed: () -> Unit,
    onShortsShown: (ids: List<String>) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryLoadMore: () -> Unit = {},
    footerMinVideos: Int = FEED_FOOTER_MIN_VIDEOS,
    showShorts: Boolean = true,
    /** The main feed only: chip feeds pass a bare state and no greeting. */
    showGreeting: Boolean = false,
    onInterestClick: (String) -> Unit = {},
    /**
     * TV only: a shelf's furthest truly visible video, so the viewport prefetch and the TV
     * feed trim run off what the remote has actually reached instead of a shelf's last video.
     */
    onTvShelfViewportChanged: (Int) -> Unit = {},
    /** TV shelf title for the first video run; null keeps the Recommended heading. */
    shelfTitle: String? = null,
) {
    val videos = uiState.videos
    val channelMemoryReason = stringResource(R.string.home_reason_channel_memory)
    val dpad = LocalDpadNavigation.current
    val rows =
        remember(
            videos,
            feedLayout.columns,
            dpad,
            uiState.continueWatchingVideos.isNotEmpty(),
            showShorts && uiState.shorts.isNotEmpty(),
            showGreeting,
            uiState.isGuest,
            uiState.todayWatchedMinutes,
            uiState.interests,
            uiState.shelves,
        ) {
            homeFeedRows(
                videos = videos,
                // On TV the feed is shelves, not a grid. The first run is bounded when
                // shelves follow it, so Continue Watching, Shorts and the guest shelves
                // are a short scroll down instead of sitting under an endless first
                // shelf; the rest of the feed continues in its own shelf below them.
                // With no shelves to surface (a chip feed, a bare signed-in feed) the
                // run is chunked into shelves by tvHomeShelfItems, so Right scrolls
                // along a shelf and Down reaches the next chunk of the same feed.
                columns =
                    when {
                        !dpad -> {
                            feedLayout.columns
                        }

                        uiState.continueWatchingVideos.isNotEmpty() ||
                            (showShorts && uiState.shorts.isNotEmpty()) ||
                            (uiState.isGuest && (uiState.shelves.isNotEmpty() || uiState.interests.isNotEmpty())) -> {
                            TV_FIRST_RUN_VIDEOS
                        }

                        else -> {
                            Int.MAX_VALUE
                        }
                    },
                showContinueWatching = uiState.continueWatchingVideos.isNotEmpty(),
                showShorts = showShorts && uiState.shorts.isNotEmpty(),
                showGreeting = showGreeting,
                minutesToday = uiState.todayWatchedMinutes,
                // Signed in, the server feed is the feed: stale local interests and shelves
                // never render under it.
                interests = if (uiState.isGuest) uiState.interests else emptyList(),
                shelves = if (uiState.isGuest) uiState.shelves else emptyList(),
            )
        }
    // The preview state and lifecycle handling are shared by both paths below: the phone
    // grid previews the most-visible card while scrolling, the TV shelf grid previews the
    // settled focused card. Both pause with the screen and release the player on dispose.
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewVideoId by FeedPreviewController.previewVideoId.collectAsState()
    val previewReady by FeedPreviewController.previewReady.collectAsState()

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> FeedPreviewController.pause()
                    Lifecycle.Event.ON_RESUME -> FeedPreviewController.resume()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) { onDispose { FeedPreviewController.release() } }

    // TV renders the same rows as horizontal shelves instead of the phone's vertical grid, so
    // the remote moves along a shelf and down between shelves. Each shelf is one row of the
    // whole run, and it reports its own truly visible cards for the viewport prefetch: a
    // shelf's key is not a video id, so the grid-level prefetch that reads video ids off grid
    // items ignores it, and the reselect scroll-to-top that reads video ids keeps working
    // unchanged on the phone grid.
    if (LocalDpadNavigation.current) {
        TvHomeShelfGrid(
            uiState = uiState,
            rows = rows,
            feedLayout = feedLayout,
            gridState = gridState,
            onVideoClick = onVideoClick,
            onEnrichChannelMetadata = onEnrichChannelMetadata,
            onContinueWatchingClick = onContinueWatchingClick,
            onContinueWatchingRemove = onContinueWatchingRemove,
            onShortClick = onShortClick,
            onSeeAllHistory = onSeeAllHistory,
            onOpenShortsFeed = onOpenShortsFeed,
            onShortsShown = onShortsShown,
            onRefresh = onRefresh,
            onRetryLoadMore = onRetryLoadMore,
            footerMinVideos = footerMinVideos,
            channelMemoryReason = channelMemoryReason,
            onInterestClick = onInterestClick,
            onShelfViewportChanged = onTvShelfViewportChanged,
            shelfTitle = shelfTitle,
            previewVideoId = previewVideoId,
            previewReady = previewReady,
            modifier = modifier,
        )
        return
    }
    val plan =
        rememberFeedGridPlan(
            layout = feedLayout,
            listMode = isListView,
            itemCount = rows.size,
            spansOwnRow = { rows[it].spansRow },
            includeLastRun = !uiState.hasMorePages,
            itemsKey = rows,
            compactRowSpacing = if (isListView) 0.dp else feedLayout.cardSpacing,
        )
    val stripCardWidth = feedStripCardWidth(feedLayout.rowWidth, ContinueWatchingShelfDefaults.CardWidth)

    // The most-visible card previews once scrolling settles; the dwell keeps a fast fling
    // from minting an extraction per card it passes. Live and upcoming videos never preview.
    // A Shorts shelf previews its first visible short the same way, fed by the shelf's own
    // visible-ids report, so the shelf is no longer the one row that never previews. The
    // effect restarts when that id changes, so a horizontal shelf swipe re-targets the
    // preview without waiting for a vertical scroll. TV previews live in TvHomeShelfGrid
    // instead: the remote moves focus card to card, so a TV preview starts only after
    // focus has settled on one card, never while browsing.
    val batterySaver = LocalBatterySaver.current
    var shelfFirstVisibleShortId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(gridState, rows, shelfFirstVisibleShortId, batterySaver) {
        // Battery saver: no feed previews at all — stop any playing one and stay stopped
        // until the saver is off again (the key change restarts the effect then).
        if (batterySaver) {
            FeedPreviewController.stop()
            return@LaunchedEffect
        }
        snapshotFlow { gridState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) return@collect
            delay(PREVIEW_DWELL_MS)
            val info = gridState.layoutInfo
            val viewportHeight = info.viewportSize.height
            val fallback =
                info.visibleItemsInfo.firstNotNullOfOrNull { item ->
                    val row = rows.getOrNull(item.index) as? HomeFeedRow.VideoCard ?: return@firstNotNullOfOrNull null
                    val video = row.video
                    if (video.isLive || video.isUpcoming) null else video.id
                }
            val firstFullyVisible =
                info.visibleItemsInfo
                    .firstOrNull { item ->
                        item.offset.y >= 0 && item.offset.y + item.size.height <= viewportHeight
                    }?.let { rows.getOrNull(it.index) }
            val viewportTarget =
                when (firstFullyVisible) {
                    is HomeFeedRow.Shorts -> {
                        shelfFirstVisibleShortId
                    }

                    is HomeFeedRow.VideoCard -> {
                        firstFullyVisible.video.takeIf { !it.isLive && !it.isUpcoming }?.id ?: fallback
                    }

                    else -> {
                        fallback
                    }
                }
            val target = viewportTarget
            val targetIsShort = firstFullyVisible is HomeFeedRow.Shorts
            if (target != null) FeedPreviewController.play(context, target, targetIsShort) else FeedPreviewController.stop()
        }
    }

    LazyVerticalGrid(
        columns = plan.cells,
        modifier =
            modifier
                .fillMaxSize()
                .dpadFocusGroup()
                .testTag("home_feed"),
        state = gridState,
        contentPadding = plan.contentPadding(top = FeedTopPadding, bottom = flowBottomContentPadding()),
        verticalArrangement = Arrangement.spacedBy(plan.rowSpacing),
    ) {
        itemsIndexed(
            items = rows,
            key = { _, row -> row.key },
            contentType = { _, row -> row::class },
            span = { index, row -> plan.span(index, row.spansRow, maxLineSpan) },
        ) { index, row ->
            when (row) {
                is HomeFeedRow.VideoCard -> {
                    LaunchedEffect(row.video.id, row.video.channelId, row.video.channelThumbnailUrl) {
                        onEnrichChannelMetadata(row.video)
                    }
                    MediaVideoCard(
                        video = row.video,
                        layout = if (plan.isListCard(index)) VideoCardLayout.Row else VideoCardLayout.Stacked,
                        onClick = { onVideoClick(row.video) },
                        useInternalPadding = !feedLayout.cardsBleed,
                        thumbnailWidth = plan.listThumbnailWidth,
                        reason = channelMemoryReason.takeIf { uiState.origins[row.video.id]?.kind == HomeCardOrigin.Kind.CHANNEL_MEMORY },
                        whyShown = uiState.origins[row.video.id]?.label(),
                        modifier = Modifier.testTag("home_video_card"),
                        previewContent =
                            if (!plan.isListCard(index) && row.video.id == previewVideoId) {
                                { FeedPreviewSurface(previewReady) }
                            } else {
                                null
                            },
                    )
                }

                HomeFeedRow.ContinueWatching -> {
                    ContinueWatchingShelf(
                        entries = uiState.continueWatchingVideos,
                        onVideoClick = { videoId ->
                            uiState.continueWatchingVideos
                                .find { it.videoId == videoId }
                                ?.let(onContinueWatchingClick)
                        },
                        onRemove = onContinueWatchingRemove,
                        onSeeAllClick = onSeeAllHistory,
                        cardWidth = stripCardWidth,
                        modifier = Modifier.testTag("home_continue_watching_shelf"),
                    )
                }

                HomeFeedRow.Shorts -> {
                    MediaShortsShelf(
                        shorts = uiState.shorts,
                        onShortClick = onShortClick,
                        onSeeAllClick = onOpenShortsFeed,
                        onShortsShown = { ids ->
                            onShortsShown(ids)
                            shelfFirstVisibleShortId = ids.firstOrNull()
                        },
                        previewVideoId = previewVideoId,
                        previewReady = previewReady,
                        modifier = Modifier.testTag("home_shorts_shelf"),
                    )
                }

                is HomeFeedRow.Greeting -> {
                    HomeGreeting(
                        minutesToday = row.minutesToday,
                        modifier = Modifier.testTag("home_greeting"),
                    )
                }

                is HomeFeedRow.Interests -> {
                    HomeInterests(
                        words = row.words,
                        onInterestClick = onInterestClick,
                        modifier = Modifier.testTag("home_interests"),
                    )
                }

                is HomeFeedRow.Shelf -> {
                    HomeShelfRow(
                        shelf = row.shelf,
                        cardWidth = feedStripCardWidth(feedLayout.rowWidth, 260.dp),
                        onVideoClick = onVideoClick,
                        onEnrichChannelMetadata = onEnrichChannelMetadata,
                        modifier = Modifier.testTag("home_shelf"),
                    )
                }
            }
        }

        if (uiState.isLoadingMore) {
            item(
                key = "loading_indicator",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                GlideFeedProgress()
            }
        }

        if (uiState.loadMoreFailed && !uiState.isLoadingMore) {
            item(
                key = "load_more_failed",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                HomeLoadMoreFailed(onRetry = onRetryLoadMore)
            }
        }

        if (!uiState.hasMorePages && videos.size > footerMinVideos && !uiState.isLoadingMore) {
            item(
                key = "feed_footer",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                GlideFeedFooter(
                    videoCount = videos.size,
                    onRefresh = onRefresh,
                )
            }
        }
    }
}

/** Videos per TV shelf chunk: long enough to scroll right, short enough that Down always has a next row. */
internal const val TV_SHELF_CHUNK_VIDEOS = 24

/** One shelf of the TV home: a chunk of video cards, or one of the full-width rows. */
internal sealed interface TvHomeShelfItem {
    val key: String

    /**
     * A horizontal row of cards holding one chunk of a video run. Its key is the chunk's
     * ordinal in the shelf list, never a video id: the grid-level viewport prefetch maps
     * grid keys to video indices, so a key that was a video id would report the run's last
     * video as visible the moment the shelf paints, and the feed would prefetch — and
     * trim — as if the viewer had already reached the end of the run. The ordinal also
     * survives both directions the feed moves: appending a page adds later chunks without
     * touching earlier keys, and the TV trim dropping the head past the retained cap
     * shifts which videos sit in each chunk while every chunk keeps its key, so the row
     * the remote is in keeps its scroll position and focus instead of being rebuilt
     * around a new head video.
     */
    data class Videos(
        val videos: List<Video>,
        /** This chunk's place among the video shelves; the key, and the title choice. */
        val ordinal: Int,
    ) : TvHomeShelfItem {
        override val key: String get() = "tv_shelf:$ordinal"
        val isFirst: Boolean get() = ordinal == 0
    }

    data class Section(
        val row: HomeFeedRow,
    ) : TvHomeShelfItem {
        override val key: String get() = row.key
    }
}

/**
 * Groups the flat feed rows into TV shelves: each continuous run of video cards is cut
 * into chunks of [chunkSize] shelves, and every other row keeps its own shelf. Only the
 * first video shelf carries the feed title; later chunks are the continuation.
 *
 * A chunk is deliberately wider than the viewport: a shelf cut to the screen holds
 * exactly the cards that fit, so its row never overflows, never scrolls, and Right on
 * its last card has nowhere to go inside the row. Chunking a bare signed-in feed (no
 * Continue Watching or Shorts shelf to split it) is what gives that feed rows to move
 * down through as well as right along, instead of one endless shelf.
 */
internal fun tvHomeShelfItems(
    rows: List<HomeFeedRow>,
    chunkSize: Int = TV_SHELF_CHUNK_VIDEOS,
): List<TvHomeShelfItem> {
    var ordinal = 0
    return buildList {
        var run = mutableListOf<Video>()

        fun flush() {
            if (run.isEmpty()) return
            run.chunked(chunkSize.coerceAtLeast(1)).forEach { chunk ->
                add(TvHomeShelfItem.Videos(chunk, ordinal = ordinal))
                ordinal++
            }
            run = mutableListOf()
        }
        rows.forEach { row ->
            if (row is HomeFeedRow.VideoCard) {
                run.add(row.video)
            } else {
                flush()
                add(TvHomeShelfItem.Section(row))
            }
        }
        flush()
    }
}

/** One shelf card's width: [cardsPerRow] cards and their gutters fill [rowWidth] exactly. */
internal fun tvShelfCardWidth(
    rowWidth: Dp,
    cardsPerRow: Int,
    cardSpacing: Dp,
): Dp = (rowWidth - cardSpacing * (cardsPerRow - 1)) / cardsPerRow

/** The furthest video actually visible in a shelf, or -1 when none of the ids is a feed video. */
internal fun tvShelfLastVisibleIndex(
    visibleIds: List<String>,
    videoIndexById: Map<String, Int>,
): Int = visibleIds.maxOfOrNull { videoIndexById[it] ?: -1 } ?: -1

/**
 * Whether a shelf may report its visible cards as the feed viewport. Only the shelf the
 * remote is in reports (the first shelf until focus lands): shelves composed below the
 * fold would otherwise report chunk-start indices as visible at first paint, arming the
 * next-page fetch against the thumbnails still loading on screen.
 */
internal fun tvShelfReportsViewport(
    ordinal: Int,
    focusedOrdinal: Int?,
): Boolean = focusedOrdinal?.let { it == ordinal } ?: (ordinal == 0)

private val TvShelfSpacing = 24.dp

/** The gutter the shelf card width is sized against, so widening the visible gap keeps card size. */
private val TvShelfCardWidthGutter = 8.dp
private val TvShelfTitleSpacing = 12.dp

/** TV home: the same feed as vertical shelves of horizontal card rows, with pivot scrolling. */
@Composable
private fun TvHomeShelfGrid(
    uiState: HomeUiState,
    rows: List<HomeFeedRow>,
    feedLayout: FeedGridLayout,
    gridState: LazyGridState,
    onVideoClick: (Video) -> Unit,
    onEnrichChannelMetadata: (Video) -> Unit,
    onContinueWatchingClick: (VideoHistoryEntry) -> Unit,
    onContinueWatchingRemove: (String) -> Unit,
    onShortClick: (List<Video>, Video) -> Unit,
    onSeeAllHistory: () -> Unit,
    onOpenShortsFeed: () -> Unit,
    onShortsShown: (ids: List<String>) -> Unit,
    onRefresh: () -> Unit,
    onRetryLoadMore: () -> Unit,
    footerMinVideos: Int,
    channelMemoryReason: String,
    onInterestClick: (String) -> Unit,
    onShelfViewportChanged: (Int) -> Unit,
    shelfTitle: String?,
    previewVideoId: String?,
    previewReady: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val batterySaver = LocalBatterySaver.current
    val items = remember(rows) { tvHomeShelfItems(rows) }
    // The card the remote is resting on, if it can preview. Focus reports arrive through
    // each card's onFocusChanged (hasFocus, so moving between a card and its channel name
    // does not count as leaving it); the tracker decides when a running or pending preview
    // must stop, and the settle effect below asks it when the preview is due. A stop here
    // is synchronous in the focus callback, so a preview never keeps playing — or keeps a
    // pending start — past the frame focus moves on.
    var tvFocusedVideoId by remember { mutableStateOf<String?>(null) }
    var tvFocusedShelfOrdinal by remember { mutableStateOf<Int?>(null) }
    val tvPreviewTracker = remember { TvFeedPreviewSettleTracker() }
    val onTvCardFocusChanged: (Video, Boolean) -> Unit = { video, hasFocus ->
        val nowMs = SystemClock.uptimeMillis()
        if (hasFocus) {
            tvFocusedShelfOrdinal =
                items
                    .filterIsInstance<TvHomeShelfItem.Videos>()
                    .firstOrNull { shelf -> shelf.videos.any { it.id == video.id } }
                    ?.ordinal
            val id = tvPreviewVideoId(video)
            if (tvPreviewTracker.onFocusChanged(id, nowMs) == TvFeedPreviewDecision.Cancel) {
                FeedPreviewController.stop()
            }
            tvFocusedVideoId = id
        } else if (video.id == tvFocusedVideoId) {
            if (tvPreviewTracker.onFocusChanged(null, nowMs) == TvFeedPreviewDecision.Cancel) {
                FeedPreviewController.stop()
            }
            tvFocusedVideoId = null
        }
    }
    // The preview starts only after focus has rested on one card for TV_PREVIEW_SETTLE_MS:
    // the effect restarts on every focus move, so its delay is the settle, and the tracker
    // is the second gate — it fires at most once per stop and only for the still-focused
    // card. Nothing here runs while the remote is moving, and a preview that cannot start
    // cheaply stays off rather than janking the browse: the player only re-points at a
    // fixed 360p video-only stream (see playTvPreview), and the surface is a transparent
    // overlay on the unchanged thumbnail, so starting or stopping it never reflows a card.
    val isLowRamTv = remember(context) { TvMemoryPolicy.isLowRamTv(context) }
    LaunchedEffect(tvFocusedVideoId, batterySaver) {
        val id = tvFocusedVideoId
        if (id == null) {
            FeedPreviewController.stop()
            return@LaunchedEffect
        }
        // No preview on a low-RAM TV or a metered network, battery saver included:
        // the decode plus extraction is browse jank there, not a nicety.
        if (!tvPreviewAllowed(isLowRamTv, NetworkState.isMetered(context), batterySaver)) {
            FeedPreviewController.stop()
            tvPreviewTracker.onPreviewStopped()
            return@LaunchedEffect
        }
        delay(TV_PREVIEW_SETTLE_MS)
        if (!tvPreviewAllowed(isLowRamTv, NetworkState.isMetered(context), batterySaver)) {
            return@LaunchedEffect
        }
        tvPreviewTracker.settledVideoId(SystemClock.uptimeMillis())?.let { settledId ->
            FeedPreviewController.playTvPreview(context, settledId)
        }
    }
    val dimens = LocalTvDimens.current
    // The card keeps the size the old 8 dp gutter gave it; the wider gutter between cards is
    // paid by the shelf scrolling a little further, never by shrinking the cards.
    val cardWidth = tvShelfCardWidth(feedLayout.rowWidth, dimens.shelfCardsPerRow, TvShelfCardWidthGutter)
    // The focused card scales around its centre while the shelf row clamps to its bounds: without
    // room inside the row the first card's title loses its first characters at the row's left edge
    // (the pivot clamps there), the last card's at the right, and the row's top and bottom cut the
    // thumbnail and the metadata line. The row's content padding holds that overhang on all four
    // sides, sized from the card itself so it tracks the focus scale.
    val shelfFocusPadding = tvFlatCardFocusPadding(cardWidth)
    val stripCardWidth = feedStripCardWidth(feedLayout.rowWidth, ContinueWatchingShelfDefaults.CardWidth)
    val videos = uiState.videos
    // The grid-level viewport flow reads video ids off grid items, and a shelf's key is not one,
    // so each shelf reports the furthest card it actually shows. That is the prefetch and TV
    // trim signal on this path: reporting the shelf's last video instead would prefetch the
    // whole feed the moment the shelf paints.
    val videoIndexById = remember(videos) { videos.mapIndexed { index, video -> video.id to index }.toMap() }

    LazyVerticalGrid(
        columns = GridCells.Fixed(1),
        modifier =
            modifier
                .fillMaxSize()
                .dpadFocusGroup()
                .testTag("home_feed"),
        state = gridState,
        contentPadding = PaddingValues(top = FeedTopPadding, bottom = flowBottomContentPadding()),
        verticalArrangement = Arrangement.spacedBy(TvShelfSpacing),
    ) {
        itemsIndexed(
            items = items,
            key = { _, item -> item.key },
            contentType = { _, item -> item::class },
        ) { _, item ->
            when (item) {
                is TvHomeShelfItem.Videos -> {
                    // One state per shelf, kept by the grid item's key: Right scrolls the row
                    // underneath the focused card, and the state survives pages appending and
                    // the head trim because the shelf's key is its ordinal, not a video.
                    val rowState = remember { LazyListState() }
                    val currentOnShelfViewportChanged by rememberUpdatedState(onShelfViewportChanged)
                    val reportsViewport = tvShelfReportsViewport(item.ordinal, tvFocusedShelfOrdinal)
                    LaunchedEffect(rowState, reportsViewport) {
                        if (!reportsViewport) return@LaunchedEffect
                        snapshotFlow {
                            tvShelfLastVisibleIndex(
                                rowState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String },
                                videoIndexById,
                            )
                        }.distinctUntilChanged()
                            .filter { it >= 0 }
                            .collect { currentOnShelfViewportChanged(it) }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(TvShelfTitleSpacing)) {
                        run {
                            Text(
                                text =
                                    if (item.isFirst) {
                                        shelfTitle ?: stringResource(R.string.section_recommended)
                                    } else {
                                        stringResource(R.string.section_more_recommended)
                                    },
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        ProvideTvRowPivot {
                            LazyRow(
                                state = rowState,
                                modifier = Modifier.fillMaxWidth().dpadFocusGroup(),
                                contentPadding = shelfFocusPadding,
                                horizontalArrangement = Arrangement.spacedBy(dimens.shelfCardSpacing),
                            ) {
                                items(item.videos, key = { video -> video.id }) { video ->
                                    LaunchedEffect(video.id, video.channelId, video.channelThumbnailUrl) {
                                        onEnrichChannelMetadata(video)
                                    }
                                    val reason =
                                        channelMemoryReason.takeIf {
                                            uiState.origins[video.id]?.kind == HomeCardOrigin.Kind.CHANNEL_MEMORY
                                        }
                                    MediaVideoCard(
                                        video = video,
                                        layout = VideoCardLayout.Stacked,
                                        onClick = { onVideoClick(video) },
                                        useInternalPadding = false,
                                        reason = reason,
                                        whyShown = uiState.origins[video.id]?.label(),
                                        modifier = Modifier.width(cardWidth).testTag("home_video_card"),
                                        onFocusChanged = { hasFocus -> onTvCardFocusChanged(video, hasFocus) },
                                        previewContent =
                                            if (video.id == previewVideoId) {
                                                // No mute button: the TV preview is video-only
                                                // and always muted, so there is no sound to
                                                // toggle and no extra focus stop to trap the
                                                // remote on its way to the next card.
                                                { FeedPreviewSurface(previewReady, showMuteButton = false) }
                                            } else {
                                                null
                                            },
                                    )
                                }
                            }
                        }
                    }
                }

                is TvHomeShelfItem.Section -> {
                    when (val row = item.row) {
                        is HomeFeedRow.VideoCard -> {
                            Unit
                        }

                        HomeFeedRow.ContinueWatching -> {
                            ContinueWatchingShelf(
                                entries = uiState.continueWatchingVideos,
                                onVideoClick = { videoId ->
                                    uiState.continueWatchingVideos
                                        .find { it.videoId == videoId }
                                        ?.let(onContinueWatchingClick)
                                },
                                onRemove = onContinueWatchingRemove,
                                onSeeAllClick = onSeeAllHistory,
                                cardWidth = stripCardWidth,
                                modifier = Modifier.testTag("home_continue_watching_shelf"),
                            )
                        }

                        HomeFeedRow.Shorts -> {
                            MediaShortsShelf(
                                shorts = uiState.shorts,
                                onShortClick = onShortClick,
                                onSeeAllClick = onOpenShortsFeed,
                                onShortsShown = onShortsShown,
                                modifier = Modifier.testTag("home_shorts_shelf"),
                            )
                        }

                        is HomeFeedRow.Greeting -> {
                            HomeGreeting(
                                minutesToday = row.minutesToday,
                                modifier = Modifier.testTag("home_greeting"),
                            )
                        }

                        is HomeFeedRow.Interests -> {
                            HomeInterests(
                                words = row.words,
                                onInterestClick = onInterestClick,
                                modifier = Modifier.testTag("home_interests"),
                            )
                        }

                        is HomeFeedRow.Shelf -> {
                            HomeShelfRow(
                                shelf = row.shelf,
                                cardWidth = feedStripCardWidth(feedLayout.rowWidth, 260.dp),
                                onVideoClick = onVideoClick,
                                onEnrichChannelMetadata = onEnrichChannelMetadata,
                                modifier = Modifier.testTag("home_shelf"),
                            )
                        }
                    }
                }
            }
        }

        if (uiState.isLoadingMore) {
            item(
                key = "loading_indicator",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                GlideFeedProgress()
            }
        }

        if (uiState.loadMoreFailed && !uiState.isLoadingMore) {
            item(
                key = "load_more_failed",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                HomeLoadMoreFailed(onRetry = onRetryLoadMore)
            }
        }

        if (!uiState.hasMorePages && videos.size > footerMinVideos && !uiState.isLoadingMore) {
            item(
                key = "feed_footer",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                GlideFeedFooter(
                    videoCount = videos.size,
                    onRefresh = onRefresh,
                )
            }
        }
    }
}
