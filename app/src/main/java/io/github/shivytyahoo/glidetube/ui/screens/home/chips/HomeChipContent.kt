package io.github.shivytyahoo.glidetube.ui.screens.home.chips

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.FeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedGridSkeleton
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeFeedGrid
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeUiState

private const val SKELETON_CARDS = 6

/** The selected chip's name, for the TV shelf heading; a More topic is not in the row. */
@Composable
private fun HomeChipsState.selectedShelfTitle(): String =
    when (val chip = chips.firstOrNull { it.key == selected }) {
        HomeChip.Discover -> stringResource(R.string.home_chip_discover)
        is HomeChip.TopicChannel -> chip.label
        is HomeChip.Topic -> chip.label
        else -> selected.substringAfter("topic-channel:").substringAfter("topic:")
    }

/** What the selected chip shows, in the same grid the All feed uses. */
@Composable
internal fun HomeChipContent(
    state: HomeChipsState,
    feedLayout: FeedGridLayout,
    isListView: Boolean,
    gridState: LazyGridState,
    onVideoClick: (Video) -> Unit,
    onRefresh: () -> Unit,
    onRetryLoadMore: () -> Unit = {},
    onEnrichVideo: (Video) -> Unit,
    modifier: Modifier = Modifier,
    /** TV only: a shelf's furthest truly visible video; the chip feed pages off it. */
    onTvShelfViewportChanged: (Int) -> Unit = {},
) {
    when (val feed = state.feed) {
        null, ChipFeed.Loading -> {
            FeedGridSkeleton(
                layout = feedLayout,
                listMode = isListView,
                stackedInset = !feedLayout.cardsBleed,
                placeholderCount = SKELETON_CARDS,
                compactRowSpacing = if (isListView) 0.dp else feedLayout.cardSpacing,
                modifier = modifier,
            )
        }

        is ChipFeed.Videos -> {
            HomeFeedGrid(
                uiState =
                    HomeUiState(
                        videos = feed.videos,
                        hasMorePages = feed.hasMorePages,
                        isFlowFeed = true,
                        isLoadingMore = feed.isLoadingMore,
                        loadMoreFailed = feed.loadMoreFailed,
                    ),
                feedLayout = feedLayout,
                isListView = isListView,
                gridState = gridState,
                onVideoClick = onVideoClick,
                onEnrichChannelMetadata = onEnrichVideo,
                onContinueWatchingClick = {},
                onContinueWatchingRemove = {},
                onShortClick = { _, _ -> },
                onSeeAllHistory = {},
                onOpenShortsFeed = {},
                onShortsShown = {},
                onRefresh = onRefresh,
                onRetryLoadMore = onRetryLoadMore,
                modifier = modifier,
                onTvShelfViewportChanged = onTvShelfViewportChanged,
                shelfTitle = state.selectedShelfTitle(),
            )
        }

        ChipFeed.Empty -> {
            GlideEmptyState(
                title = stringResource(R.string.home_chip_empty_title),
                subtitle = stringResource(R.string.home_chip_empty_body),
                icon = Icons.Outlined.VideoLibrary,
                modifier = modifier.fillMaxSize(),
                onRetry = onRefresh,
            )
        }

        ChipFeed.Failed -> {
            GlideErrorState(
                error = stringResource(R.string.home_chip_failed),
                onRetry = onRefresh,
                modifier = modifier,
            )
        }
    }
}
