package io.github.shivytyahoo.glidetube.ui.screens.search

import android.content.Intent
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.ContentType
import io.github.shivytyahoo.glidetube.data.local.HomeFeedColumns
import io.github.shivytyahoo.glidetube.data.local.SearchFilter
import io.github.shivytyahoo.glidetube.data.local.WatchState
import io.github.shivytyahoo.glidetube.data.model.Channel
import io.github.shivytyahoo.glidetube.data.model.Playlist
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.paging.SearchResultItem
import io.github.shivytyahoo.glidetube.data.paging.supportsVideoFilters
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.ui.components.FEED_MAX_AUTO_COLUMNS
import io.github.shivytyahoo.glidetube.ui.components.FeedCardMinWidth
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.LocalMediaNavigator
import io.github.shivytyahoo.glidetube.ui.components.rememberFeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.search.SearchFilterBar
import io.github.shivytyahoo.glidetube.ui.components.search.SearchResultActions
import io.github.shivytyahoo.glidetube.ui.components.search.SearchResults
import io.github.shivytyahoo.glidetube.ui.components.search.SearchShortsGrid
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedGridSkeleton
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.components.shared.quickactions.QuickActionsViewModel
import io.github.shivytyahoo.glidetube.utils.YouTubeLink
import io.github.shivytyahoo.glidetube.utils.parseYouTubeLink

private val FilterBarVerticalPadding = 4.dp

/**
 * Runs typed text as a search with the given filters, or opens it when it is a YouTube link, the way
 * every search field in the app treats a pasted link.
 */
@Composable
internal fun rememberSearchSubmitter(
    viewModel: SearchViewModel,
    state: SearchScreenState,
    quickActions: QuickActionsViewModel,
): (String, SearchFilter) -> Unit {
    val mediaNavigator = LocalMediaNavigator.current
    return remember(viewModel, state, quickActions, mediaNavigator) {
        { raw, filters ->
            val text = raw.trim()
            val link = parseYouTubeLink(text)
            val search: (String) -> Unit = { query ->
                state.onSubmit(query)
                viewModel.submit(query, filters)
            }
            when {
                text.isEmpty() -> Unit
                link == null -> search(text)
                link is YouTubeLink.Search -> search(link.query)
                !mediaNavigator.openLink(link) -> quickActions.announce(R.string.link_not_supported)
            }
        }
    }
}

/**
 * A finished search: the filter bar over the results, through their loading, error and empty states.
 * [maxAutoColumns] and [minCellWidth] size the grid the way the caller's canvas needs.
 */
@Composable
internal fun ColumnScope.SearchResultsBody(
    viewModel: SearchViewModel,
    filters: SearchFilter,
    shortsEnabled: Boolean,
    isGridMode: Boolean,
    feedColumns: HomeFeedColumns,
    pagingItems: LazyPagingItems<SearchResultItem>,
    gridState: LazyGridState,
    quickActions: QuickActionsViewModel,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (Channel) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onShortsQueue: (ShortsQueueSource) -> Unit,
    dismissKeyboard: () -> Unit,
    maxAutoColumns: Int = FEED_MAX_AUTO_COLUMNS,
    minCellWidth: Dp = FeedCardMinWidth,
    /** TV: submitting a search lands focus on the filter bar, the results' first stop. */
    resultsFocusRequester: FocusRequester? = null,
) {
    val subscribedIds by quickActions.subscribedChannelIds.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val currentOnVideoClick by rememberUpdatedState(onVideoClick)

    SearchFilterBar(
        filter = filters,
        shortsEnabled = shortsEnabled,
        onFilterChange = viewModel::updateFilters,
        modifier =
            Modifier
                .padding(vertical = FilterBarVerticalPadding)
                .then(
                    resultsFocusRequester?.let { Modifier.focusRequester(it).focusGroup() } ?: Modifier,
                ),
    )

    val refreshState = pagingItems.loadState.refresh
    BoxWithConstraints(modifier = Modifier.weight(1f)) {
        val feedLayout = rememberFeedGridLayout(maxWidth, feedColumns, maxAutoColumns, minCellWidth)
        val actions =
            remember(feedLayout, subscribedIds) {
                SearchResultActions(
                    onVideoClick = { currentOnVideoClick(it) },
                    onShortsClick = { shelf, tapped ->
                        onShortsQueue(viewModel.shortsShelfSource(shelf, tapped))
                    },
                    onChannelClick = onChannelClick,
                    onPlaylistClick = onPlaylistClick,
                    dismissKeyboard = dismissKeyboard,
                    isSubscribed = { it in subscribedIds },
                    onSubscribeToggle = { channel ->
                        if (!YouTube.isSignedIn()) {
                            io.github.shivytyahoo.glidetube.ui.screens.settings.account
                                .launchGoogleSignIn(context)
                        } else {
                            quickActions.toggleSubscription(channel.id, channel.name, channel.thumbnailUrl)
                        }
                    },
                )
            }

        when {
            refreshState is LoadState.Loading -> {
                FeedGridSkeleton(
                    layout = feedLayout,
                    listMode = isGridMode,
                    compactRowSpacing = if (isGridMode) 0.dp else feedLayout.cardSpacing,
                )
            }

            refreshState is LoadState.Error && pagingItems.itemCount == 0 -> {
                GlideErrorState(
                    error = refreshState.error.localizedMessage ?: stringResource(R.string.search_failed),
                    onRetry = pagingItems::retry,
                )
            }

            pagingItems.itemCount == 0 -> {
                GlideEmptyState(
                    title = stringResource(filters.emptyResultsRes()),
                    icon = Icons.Rounded.Search,
                    onRetry = pagingItems::refresh,
                )
            }

            filters.contentType == ContentType.SHORTS -> {
                SearchShortsGrid(pagingItems, gridState, feedLayout, actions)
            }

            else -> {
                SearchResults(pagingItems, gridState, feedLayout, isGridMode, actions)
            }
        }
    }
}

private fun SearchFilter.emptyResultsRes(): Int =
    when {
        !contentType.supportsVideoFilters() -> R.string.no_results_found
        watchState == WatchState.WATCHED -> R.string.search_watch_empty_watched
        watchState == WatchState.UNWATCHED -> R.string.search_watch_empty_unwatched
        else -> R.string.no_results_found
    }
