package io.github.shivytyahoo.glidetube.ui.screens.subscriptions

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.shivytyahoo.glidetube.data.model.Channel
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.TabScrollEventBus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

private const val QUICK_ACCESS_CHANNEL_LIMIT = 15
private const val STALE_REFRESH_INTERVAL_MS = 3 * 60 * 1000L
private const val LOAD_MORE_AHEAD_ITEMS = 12

/** The channels in the user's sort order, and the first of them for the quick access row. */
internal class SubscriptionChannels(
    val sorted: List<Channel>,
    val quickAccess: List<Channel>,
)

@Composable
internal fun rememberSubscriptionChannels(uiState: SubscriptionsUiState): SubscriptionChannels {
    val sorted =
        remember(uiState.subscribedChannels, uiState.sortMode, uiState.recentVideos) {
            sortSubscriptions(uiState.subscribedChannels, uiState.sortMode, uiState.recentVideos)
        }
    return remember(sorted) { SubscriptionChannels(sorted, quickAccessOrder(sorted).take(QUICK_ACCESS_CHANNEL_LIMIT)) }
}

/**
 * What keeps the feed current while it shows: the first start, the stale check while resumed, the
 * tab reselect that scrolls up and refreshes, and the visible-video report the enrichment uses.
 * Shared by the phone and TV Subscriptions.
 */
@Composable
internal fun SubscriptionsFeedEffects(
    viewModel: SubscriptionsViewModel,
    feedGridState: LazyGridState,
    videos: List<Video>,
    isManagingSubs: Boolean,
) {
    LaunchedEffect(viewModel) { viewModel.ensureStarted() }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.refreshIfStaleOrMissedUploads()
            while (true) {
                delay(STALE_REFRESH_INTERVAL_MS)
                viewModel.refreshIfStaleOrMissedUploads()
            }
        }
    }

    LaunchedEffect(Unit) {
        TabScrollEventBus.scrollToTopEvents
            .filter { it == "subscriptions" }
            .collectLatest {
                feedGridState.animateScrollToItem(0)
                viewModel.refreshFeed()
            }
    }

    LaunchedEffect(feedGridState, videos, isManagingSubs) {
        if (isManagingSubs) {
            viewModel.updateVisibleVideoIds(emptySet())
            return@LaunchedEffect
        }

        val feedVideoIds = videos.mapTo(HashSet(videos.size)) { it.id }
        snapshotFlow {
            feedGridState.layoutInfo.visibleItemsInfo
                .mapNotNull { item -> item.key as? String }
                .toSet()
        }.collectLatest { visibleKeys ->
            viewModel.updateVisibleVideoIds(visibleKeys.filterTo(HashSet()) { it in feedVideoIds })
        }
    }

    LaunchedEffect(feedGridState, videos, isManagingSubs) {
        if (isManagingSubs || videos.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val info = feedGridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - LOAD_MORE_AHEAD_ITEMS
        }.collectLatest { nearEnd -> if (nearEnd) viewModel.loadMoreFeed() }
    }

    DisposableEffect(viewModel) {
        onDispose { viewModel.updateVisibleVideoIds(emptySet()) }
    }
}
