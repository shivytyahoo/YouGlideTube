package io.github.shivytyahoo.glidetube.ui.components.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.data.local.HomeFeedColumns
import io.github.shivytyahoo.glidetube.data.model.Channel
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityPost
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItem
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedShelf
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedShelfStyle
import io.github.shivytyahoo.glidetube.ui.components.FEED_MAX_AUTO_COLUMNS
import io.github.shivytyahoo.glidetube.ui.components.PlaylistCard
import io.github.shivytyahoo.glidetube.ui.components.PlaylistCardLayout
import io.github.shivytyahoo.glidetube.ui.components.feedCardsFormGrid
import io.github.shivytyahoo.glidetube.ui.components.feedShelfPreviewCount
import io.github.shivytyahoo.glidetube.ui.components.rememberFeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.card.MediaVideoCard
import io.github.shivytyahoo.glidetube.ui.components.shared.card.VideoCardLayout
import kotlinx.coroutines.delay

@Composable
internal fun ShelfItem(
    item: FeedItem,
    gridCard: Boolean,
    rowThumbnailWidth: Dp,
    actions: FeedShelfActions,
    slots: FeedShelfSlots,
    showChannelInfo: Boolean,
) {
    when (item) {
        is FeedItem.VideoItem -> {
            ShelfVideoCard(
                video = item.video,
                gridCard = gridCard,
                rowThumbnailWidth = rowThumbnailWidth,
                showChannelInfo = showChannelInfo,
                onClick = { actions.onVideoClick(item.video) },
            )
        }

        is FeedItem.ShortItem -> {
            ShelfVideoCard(
                video = item.video,
                gridCard = gridCard,
                rowThumbnailWidth = rowThumbnailWidth,
                showChannelInfo = showChannelInfo,
                onClick = { actions.onShortClick(item.video.id) },
            )
        }

        is FeedItem.PlaylistItem -> {
            if (gridCard) {
                PlaylistCard(
                    playlist = item.playlist,
                    onClick = { actions.onPlaylistClick(item.playlist.id) },
                    layout = PlaylistCardLayout.SHELF,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            } else {
                PlaylistCard(playlist = item.playlist, onClick = { actions.onPlaylistClick(item.playlist.id) })
            }
        }

        is FeedItem.RelatedChannelItem -> {
            slots.channelRow?.invoke(item.channel, item.channel.id in actions.subscribedChannelIds)
        }

        is FeedItem.PostItem -> {
            slots.post?.invoke(item.post, false)
        }
    }
}

/** Expanding a shelf slides the rows below it down and fades the new cards in, on the theme's springs. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LazyGridItemScope.shelfItemMotion(): Modifier {
    // Placement animation on every shelf item is pure cost on a 2 GB TV, where the
    // remote moves focus rather than watching rows slide.
    if (LocalDpadNavigation.current) return Modifier
    val motion = MaterialTheme.motionScheme
    return Modifier.animateItem(
        fadeInSpec = motion.defaultEffectsSpec(),
        placementSpec = motion.defaultSpatialSpec(),
        fadeOutSpec = motion.fastEffectsSpec(),
    )
}

@Composable
private fun ShelfVideoCard(
    video: Video,
    gridCard: Boolean,
    rowThumbnailWidth: Dp,
    showChannelInfo: Boolean,
    onClick: () -> Unit,
) {
    if (gridCard) {
        MediaVideoCard(
            video = video,
            showChannel = showChannelInfo,
            onClick = onClick,
        )
    } else {
        MediaVideoCard(
            video = video,
            layout = VideoCardLayout.Row,
            showChannel = showChannelInfo,
            onClick = onClick,
            thumbnailWidth = rowThumbnailWidth,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PostsShelf(
    posts: List<CommunityPost>,
    post: @Composable (post: CommunityPost, compact: Boolean) -> Unit,
    viewportHeight: Dp = Dp.Infinity,
) {
    // The shelf never takes more than most of the panel: at 360 dp the fixed height
    // alone overflowed the screen before the next shelf could be reached.
    val shelfHeight =
        if (viewportHeight == Dp.Infinity) {
            PostShelfHeight
        } else {
            minOf(PostShelfHeight, viewportHeight * POST_SHELF_VIEWPORT_FRACTION)
        }
    val shape = MaterialTheme.shapes.medium
    HorizontalMultiBrowseCarousel(
        state = rememberCarouselState { posts.size },
        preferredItemWidth = PostShelfCardWidth,
        itemSpacing = 12.dp,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(shelfHeight),
    ) { index ->
        val item = posts[index]
        Card(
            shape = shape,
            colors = CardDefaults.outlinedCardColors(),
            modifier =
                Modifier
                    .fillMaxHeight()
                    .maskClip(shape)
                    .maskBorder(CardDefaults.outlinedCardBorder(), shape),
        ) {
            post(item, true)
        }
    }
}

@Composable
internal fun ShelfHeader(
    title: String?,
    hasMore: Boolean,
    onClick: () -> Unit,
    takeFocus: Boolean = false,
) {
    if (title.isNullOrBlank()) return
    // Returning from a shelf's see-all page lands back on its header, not the top bar.
    val headerFocus = remember { FocusRequester() }
    if (takeFocus && LocalDpadNavigation.current) {
        LaunchedEffect(Unit) {
            repeat(SHELF_HEADER_FOCUS_ATTEMPTS) {
                if (runCatching { headerFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
                delay(SHELF_HEADER_FOCUS_RETRY_MS)
            }
        }
    }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (takeFocus) Modifier.focusRequester(headerFocus) else Modifier)
                .then(if (hasMore) Modifier.clickable(onClick = onClick).dpadFocusHighlight() else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (hasMore) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShelfExpander(
    isExpanded: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = Modifier.dpadFocusHighlight()) {
            Icon(
                imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val PostShelfCardWidth = 380.dp

/** Header, four lines of text, a 16:9 crop of the item width and the action row. */
private val PostShelfHeight = 440.dp
private const val POST_SHELF_VIEWPORT_FRACTION = 0.8f

private const val SHELF_HEADER_FOCUS_ATTEMPTS = 30
private const val SHELF_HEADER_FOCUS_RETRY_MS = 50L
