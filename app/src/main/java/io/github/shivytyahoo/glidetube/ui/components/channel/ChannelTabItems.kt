package io.github.shivytyahoo.glidetube.ui.components.channel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.HomeFeedColumns
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabKind
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityPost
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItem
import io.github.shivytyahoo.glidetube.ui.components.PlaylistCard
import io.github.shivytyahoo.glidetube.ui.components.PlaylistCardLayout
import io.github.shivytyahoo.glidetube.ui.components.rememberFeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedPagingFooter
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideLoadingIndicator
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaShortCard
import io.github.shivytyahoo.glidetube.ui.components.shared.ShortCardDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.card.MediaVideoCard
import io.github.shivytyahoo.glidetube.ui.components.shared.card.VideoCardDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.card.VideoCardLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadUpExitTo
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberFeedGridPlan

/**
 * Every channel tab's list, whatever it holds.
 *
 * Laid out by the same [rememberFeedGridPlan] as every other feed, so a tablet lays a channel out
 * like the rest of the app. Playlists, shows and podcasts are rows on a phone and in list mode, and
 * shelf cards in a wide grid; a thumbnail-left row shrunk into a grid cell is two words and a stamp.
 */
@Composable
internal fun ChannelTabItems(
    pagingItems: LazyPagingItems<FeedItem>?,
    kind: ChannelTabKind,
    isGridView: Boolean,
    columnPreference: HomeFeedColumns,
    hasFilterBar: Boolean,
    listState: LazyGridState,
    contentPadding: PaddingValues,
    topInset: Dp,
    /** This tab's own Down target, owned by ChannelContent — never the pager's. */
    contentFocus: FocusRequester,
    /** Where Up out of the grid goes: the filter bar, or the tab row when there is none. */
    upFocus: FocusRequester? = null,
    onVideoClick: (Video) -> Unit,
    onShortClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onPostComments: (CommunityPost) -> Unit = {},
    onPostShare: (CommunityPost) -> Unit = {},
    onPostLike: (CommunityPost) -> Unit = {},
) {
    if (pagingItems == null || pagingItems.loadState.refresh is LoadState.Loading) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = topInset)
                    .then(if (LocalDpadNavigation.current) Modifier.focusRequester(contentFocus) else Modifier)
                    .dpadUpExitTo(upFocus)
                    .dpadFocusGroup(),
        ) { GlideLoadingIndicator() }
        return
    }

    // A refresh that failed is not an empty tab: it gets an error with retry, not the
    // "no videos found" empty state.
    if (pagingItems.loadState.refresh is LoadState.Error) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = topInset)
                    .then(if (LocalDpadNavigation.current) Modifier.focusRequester(contentFocus) else Modifier)
                    .dpadUpExitTo(upFocus)
                    .dpadFocusGroup(),
        ) {
            GlideErrorState(
                error = stringResource(R.string.error_failed_to_load_channel),
                onRetry = pagingItems::retry,
            )
        }
        return
    }

    if (pagingItems.itemCount == 0) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = topInset)
                    .then(if (LocalDpadNavigation.current) Modifier.focusRequester(contentFocus) else Modifier)
                    .dpadUpExitTo(upFocus)
                    .dpadFocusGroup(),
            contentAlignment = Alignment.Center,
        ) { GlideEmptyState(title = stringResource(kind.emptyLabel()), onRetry = pagingItems::refresh) }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val feedLayout = rememberFeedGridLayout(maxWidth, columnPreference)
        val isShorts = kind == ChannelTabKind.Shorts
        val plan =
            rememberFeedGridPlan(
                layout = feedLayout,
                listMode = !isGridView,
                itemCount = pagingItems.itemCount,
                spansOwnRow = { pagingItems.peek(it).spansRow() },
                includeLastRun = pagingItems.loadState.append.endOfPaginationReached,
                itemsKey = pagingItems.itemSnapshotList,
                compactRowSpacing = feedLayout.cardSpacing,
            )
        val sidePadding = if (isShorts) ShortCardDefaults.gridPadding(feedLayout) else plan.horizontalPadding
        val padding =
            remember(contentPadding, sidePadding) {
                PaddingValues(
                    start = sidePadding,
                    end = sidePadding,
                    top = contentPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding(),
                )
            }
        // Even a zero-height item collects the row gutter, so a wide window with chips above adds none.
        val topGap = if (feedLayout.isCompact || !hasFilterBar) 8.dp else null
        val append = pagingItems.loadState.append

        LazyVerticalGrid(
            columns = if (isShorts) GridCells.Adaptive(ShortCardDefaults.MinWidth) else plan.cells,
            state = listState,
            // The grid owns its tab's Down target: a requester on the pager resolves to the first
            // composed page, which is the wrong tab while the pager still holds its neighbour.
            // Gated to a D-pad so phones keep no requester attached here at all.
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (LocalDpadNavigation.current) Modifier.focusRequester(contentFocus) else Modifier)
                    .dpadUpExitTo(upFocus)
                    .dpadFocusGroup(),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(if (isShorts) ShortCardDefaults.Spacing else 0.dp),
            verticalArrangement = Arrangement.spacedBy(if (isShorts) ShortCardDefaults.Spacing else plan.rowSpacing),
        ) {
            if (topGap != null) {
                fullSpanItem(key = "top_gap") { Spacer(Modifier.height(topGap)) }
            }
            items(
                count = pagingItems.itemCount,
                key = { index -> pagingItems.peek(index)?.itemKey() ?: "placeholder:$index" },
                contentType = { index -> pagingItems.peek(index)?.contentType() ?: "placeholder" },
                span = { index ->
                    if (isShorts) {
                        GridItemSpan(1)
                    } else {
                        plan.span(index, pagingItems.peek(index).spansRow(), maxLineSpan)
                    }
                },
            ) { index ->
                when (val item = pagingItems[index]) {
                    is FeedItem.VideoItem -> {
                        MediaVideoCard(
                            video = item.video,
                            layout = if (plan.isListCard(index)) VideoCardLayout.Row else VideoCardLayout.Stacked,
                            showChannel = false,
                            onClick = { onVideoClick(item.video) },
                            thumbnailWidth = plan.listThumbnailWidth,
                        )
                    }

                    is FeedItem.ShortItem -> {
                        MediaShortCard(
                            video = item.video,
                            onClick = { onShortClick(item.video.id) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    is FeedItem.PlaylistItem -> {
                        val asRow = plan.isListCard(index) || feedLayout.isCompact
                        PlaylistCard(
                            playlist = item.playlist,
                            onClick = { onPlaylistClick(item.playlist.id) },
                            layout = if (asRow) PlaylistCardLayout.LIST else PlaylistCardLayout.SHELF,
                            modifier = if (asRow) Modifier else Modifier.padding(horizontal = VideoCardDefaults.Inset),
                        )
                    }

                    is FeedItem.RelatedChannelItem -> {
                        ChannelRow(channel = item.channel, onClick = { onChannelClick(item.channel.id) })
                    }

                    is FeedItem.PostItem -> {
                        // A post in a tab grid renders as a post, full row:
                        // dropping it left a blank gap in the grid.
                        CommunityPostCard(
                            post = item.post,
                            onAuthorClick = null,
                            onCommentsClick = { onPostComments(item.post) },
                            onShareClick = { onPostShare(item.post) },
                            onLikeClick = { onPostLike(item.post) },
                            onVideoClick = onVideoClick,
                        )
                    }

                    null -> {
                        Unit
                    }
                }
            }
            if (append is LoadState.Loading || append is LoadState.Error) {
                fullSpanItem(key = "append_footer") {
                    FeedPagingFooter(appendState = append, itemCount = pagingItems.itemCount, onRetry = pagingItems::retry)
                }
            }
            fullSpanItem(key = "bottom_gap") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun LazyGridScope.fullSpanItem(
    key: String,
    content: @Composable () -> Unit,
) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

private fun FeedItem?.spansRow(): Boolean =
    when (this) {
        is FeedItem.RelatedChannelItem, is FeedItem.PostItem -> true
        is FeedItem.VideoItem, is FeedItem.ShortItem, is FeedItem.PlaylistItem, null -> false
    }

private fun FeedItem.contentType(): String =
    when (this) {
        is FeedItem.VideoItem -> "video"
        is FeedItem.ShortItem -> "short"
        is FeedItem.PlaylistItem -> "playlist"
        is FeedItem.RelatedChannelItem -> "channel"
        is FeedItem.PostItem -> "post"
    }

private fun FeedItem.itemKey(): String =
    when (this) {
        is FeedItem.VideoItem -> "v_${video.id}"
        is FeedItem.ShortItem -> "s_${video.id}"
        is FeedItem.PlaylistItem -> "p_${playlist.id}"
        is FeedItem.RelatedChannelItem -> "c_${channel.id}"
        is FeedItem.PostItem -> "b_${post.id}"
    }

private fun ChannelTabKind.emptyLabel(): Int =
    when (this) {
        ChannelTabKind.Shorts -> R.string.error_no_shorts_found
        ChannelTabKind.Live -> R.string.error_no_live_videos_found
        ChannelTabKind.Playlists, ChannelTabKind.Podcasts, ChannelTabKind.Courses -> R.string.error_no_playlists_found
        else -> R.string.error_no_videos_found
    }
