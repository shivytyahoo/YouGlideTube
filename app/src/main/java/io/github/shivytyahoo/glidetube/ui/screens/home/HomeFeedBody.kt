package io.github.shivytyahoo.glidetube.ui.screens.home

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.ui.TabScrollEventBus
import io.github.shivytyahoo.glidetube.ui.components.FeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedGridSkeleton
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSearchField
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.ChipFeed
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.HomeChipContent
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.HomeChipsState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private const val IMPRESSION_DEBOUNCE_MS = 500L
private const val SKELETON_CARD_COUNT = 12

/** The main feed's scroll position and one per chip, each kept for the session. */
@Stable
internal class HomeGridStates(
    val feed: LazyGridState,
) {
    private val chipStates = HashMap<String, LazyGridState>()

    fun forChips(chips: HomeChipsState): LazyGridState = if (chips.isAll) feed else chipStates.getOrPut(chips.selected) { LazyGridState() }

    fun existingFor(chips: HomeChipsState): LazyGridState? = if (chips.isAll) feed else chipStates[chips.selected]
}

@Composable
internal fun rememberHomeGridStates(): HomeGridStates {
    val feed = rememberLazyGridState()
    return remember(feed) { HomeGridStates(feed) }
}

/**
 * What keeps the feed fed while Home shows: visibility, the viewport-driven prefetch, dwelt-in-view
 * impressions, and the tab reselect that scrolls up and then refreshes. Shared by the phone and TV Home.
 */
@OptIn(FlowPreview::class)
@Composable
internal fun HomeFeedEffects(
    viewModel: HomeViewModel,
    uiState: HomeUiState,
    chips: HomeChipsState,
    gridStates: HomeGridStates,
    homeFeedEnabled: Boolean,
    refreshHomeOnReselect: Boolean,
) {
    val gridState = gridStates.feed
    val currentChips by rememberUpdatedState(chips)
    // TV shelves report their own truly visible cards (see TvHomeShelfGrid): the grid-level
    // flow below reads video ids off grid items, and a shelf's key is not one, so on TV it
    // would only ever report -1 and overwrite the shelves' real position.
    val isDpad = LocalDpadNavigation.current

    LifecycleStartEffect(viewModel, homeFeedEnabled) {
        if (homeFeedEnabled) {
            viewModel.onHomeVisible()
        } else {
            viewModel.onHomeHidden()
        }
        onStopOrDispose { viewModel.onHomeHidden() }
    }

    val videoIndexById =
        remember(uiState.videos) {
            buildMap(uiState.videos.size) {
                uiState.videos.forEachIndexed { index, video -> put(video.id, index) }
            }
        }
    // Pairing the index with the scroll state matters: a user parked on the last item keeps the
    // same index, so an index-only flow can never re-arm a prefetch that came back empty. Each
    // further scroll attempt toggles isScrollInProgress and gives the feed another chance.
    LaunchedEffect(gridState, videoIndexById) {
        // TV shelves report their own truly visible cards; the grid items here are shelves,
        // not videos, so this flow would only ever report -1 and overwrite their position.
        if (isDpad) return@LaunchedEffect
        snapshotFlow {
            var lastVisibleVideoIndex = -1
            gridState.layoutInfo.visibleItemsInfo.forEach { item ->
                val index = videoIndexById[item.key as? String] ?: return@forEach
                if (index > lastVisibleVideoIndex) lastVisibleVideoIndex = index
            }
            lastVisibleVideoIndex to gridState.isScrollInProgress
        }.distinctUntilChanged()
            .collect { (lastVisibleVideoIndex, _) ->
                viewModel.onHomeViewportChanged(lastVisibleVideoIndex)
            }
    }

    // Viewport impressions: only items dwelt in view are recorded as "shown".
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .debounce(IMPRESSION_DEBOUNCE_MS)
            .collect { viewModel.recordImpressions(it) }
    }

    // A selected chip's grid pages the same way: near the end, the next page loads.
    val chipGridState = if (!chips.isAll) gridStates.forChips(chips) else null
    val chipVideos = (chips.feed as? ChipFeed.Videos)?.videos.orEmpty()
    val chipVideoIndexById =
        remember(chipVideos) {
            buildMap(chipVideos.size) {
                chipVideos.forEachIndexed { index, video -> put(video.id, index) }
            }
        }
    LaunchedEffect(chipGridState, chipVideoIndexById) {
        if (isDpad) return@LaunchedEffect
        val state = chipGridState ?: return@LaunchedEffect
        snapshotFlow {
            var lastVisibleVideoIndex = -1
            state.layoutInfo.visibleItemsInfo.forEach { item ->
                val index = chipVideoIndexById[item.key as? String] ?: return@forEach
                if (index > lastVisibleVideoIndex) lastVisibleVideoIndex = index
            }
            lastVisibleVideoIndex to state.isScrollInProgress
        }.distinctUntilChanged()
            .collect { (lastVisibleVideoIndex, _) ->
                viewModel.onChipViewportChanged(lastVisibleVideoIndex)
            }
    }

    LaunchedEffect(refreshHomeOnReselect) {
        TabScrollEventBus.scrollToTopEvents
            .filter { it == "home" }
            .collectLatest {
                // Down the feed a reselect only scrolls back up; at the top it refreshes (#1171).
                val grid = gridStates.existingFor(currentChips) ?: return@collectLatest
                val atTop = grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0
                if (!atTop) {
                    grid.animateScrollToItem(0)
                } else if (refreshHomeOnReselect) {
                    if (currentChips.isAll) viewModel.refreshFeed() else viewModel.refreshSelectedChip()
                }
            }
    }
}

/**
 * Home's feed below its chips: the selected chip's feed, or the main feed through its loading,
 * error and loaded states. [showShorts] false leaves out the Shorts shelf, as TV does.
 */
@Composable
internal fun HomeFeedBody(
    viewModel: HomeViewModel,
    uiState: HomeUiState,
    chips: HomeChipsState,
    gridStates: HomeGridStates,
    feedLayout: FeedGridLayout,
    isListView: Boolean,
    homeFeedEnabled: Boolean,
    onVideoClick: (Video) -> Unit,
    onShortClick: (ShortsQueueSource) -> Unit,
    onNavigateToHistory: () -> Unit,
    onOpenShortsFeed: () -> Unit,
    onOpenSearch: ((String) -> Unit)? = null,
    onSignIn: (() -> Unit)? = null,
    showShorts: Boolean = true,
) {
    val context = LocalContext.current
    when {
        !homeFeedEnabled -> {
            HomeFeedDisabledState(modifier = Modifier.fillMaxSize())
        }

        !chips.isAll -> {
            HomeChipContent(
                state = chips,
                feedLayout = feedLayout,
                isListView = isListView,
                gridState = gridStates.forChips(chips),
                onVideoClick = onVideoClick,
                onRefresh = viewModel::refreshSelectedChip,
                onRetryLoadMore = viewModel::retryChipLoadMore,
                onEnrichVideo = viewModel::enrichChipVideo,
                onTvShelfViewportChanged = viewModel::onChipViewportChanged,
            )
        }

        uiState.isLoading && uiState.videos.isEmpty() -> {
            FeedGridSkeleton(
                layout = feedLayout,
                listMode = isListView,
                stackedInset = !feedLayout.cardsBleed,
                placeholderCount = SKELETON_CARD_COUNT,
                compactRowSpacing = if (isListView) 0.dp else feedLayout.cardSpacing,
            )
        }

        uiState.error != null && uiState.videos.isEmpty() -> {
            // TV passes neither callback, so it keeps the plain error state.
            if (uiState.isGuest && onOpenSearch != null && onSignIn != null) {
                GuestEmptyState(
                    onOpenSearch = onOpenSearch,
                    onSignIn = onSignIn,
                    onRetry = { viewModel.retry() },
                )
            } else {
                GlideErrorState(
                    error = uiState.error ?: stringResource(R.string.error_occurred),
                    onRetry = { viewModel.retry() },
                )
            }
        }

        else -> {
            ReportDrawnWhen {
                uiState.videos.isNotEmpty() ||
                    uiState.shorts.isNotEmpty() ||
                    uiState.continueWatchingVideos.isNotEmpty()
            }

            HomeFeedGrid(
                uiState = uiState,
                feedLayout = feedLayout,
                isListView = isListView,
                gridState = gridStates.feed,
                onVideoClick = onVideoClick,
                onEnrichChannelMetadata = viewModel::enrichChannelMetadataIfMissing,
                onContinueWatchingClick = { entry -> onVideoClick(entry.toResumeVideo()) },
                onContinueWatchingRemove = viewModel::removeContinueWatchingEntry,
                onShortClick = { shelf, tapped ->
                    onShortClick(viewModel.shortsShelfSource(shelf, tapped))
                },
                onSeeAllHistory = onNavigateToHistory,
                onOpenShortsFeed = onOpenShortsFeed,
                onShortsShown = viewModel::recordShelfImpressions,
                onRefresh = { viewModel.refreshFeed() },
                onRetryLoadMore = viewModel::retryLoadMore,
                // Since v5 the feed can end at a few dozen cards; a list that just stops reads as broken (#1317).
                footerMinVideos = 0,
                showShorts = showShorts,
                showGreeting = uiState.isGuest,
                onInterestClick = { query -> onOpenSearch?.invoke(query) },
                onTvShelfViewportChanged = viewModel::onHomeViewportChanged,
            )
        }
    }
}

/**
 * Signed out and nothing loaded at all: the old landing's sign-in, with a search field above it.
 * Searching fills the feed without signing in, so the empty home is a way in, not a dead end.
 */
@Composable
private fun GuestEmptyState(
    onOpenSearch: (String) -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.home_guest_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.home_guest_message),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val dpad = LocalDpadNavigation.current
            GlideSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.search_videos_channels_placeholder),
                // A remote cannot type into the field: on TV it opens the letter-keyboard
                // search instead of trapping focus in a text box.
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (dpad) {
                                Modifier.clickable { onOpenSearch(query.trim()) }.dpadFocusHighlight()
                            } else {
                                Modifier
                            },
                        ),
                onSearch = { if (query.isNotBlank()) onOpenSearch(query.trim()) },
            )
            Button(onClick = onSignIn, modifier = Modifier.dpadFocusHighlight()) {
                Text(stringResource(R.string.home_guest_sign_in))
            }
            TextButton(onClick = onRetry, modifier = Modifier.dpadFocusHighlight()) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}
