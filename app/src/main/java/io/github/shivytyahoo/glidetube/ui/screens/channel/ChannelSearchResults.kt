package io.github.shivytyahoo.glidetube.ui.screens.channel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.HomeFeedColumns
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.rememberFeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideFeedProgress
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideLoadingIndicator
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.card.MediaVideoCard
import io.github.shivytyahoo.glidetube.ui.components.shared.card.VideoCardLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadUpExitTo
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberFeedGridPlan

@Composable
internal fun ChannelSearchResults(
    uiState: ChannelUiState,
    listState: LazyGridState,
    contentPadding: PaddingValues,
    topInset: Dp,
    isGridView: Boolean,
    columnPreference: HomeFeedColumns,
    /** The Videos tab's own Down target, owned by ChannelContent — never the pager's. */
    contentFocus: FocusRequester,
    /** Where Up out of the results goes: the filter bar's search field. */
    upFocus: FocusRequester? = null,
    onVideoClick: (Video) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit = {},
) {
    val dpad = LocalDpadNavigation.current
    // Loading, error and empty states carry the content requester too, so Down from the
    // search field lands somewhere real instead of stranding focus in the field.
    val stateFocus =
        if (dpad) {
            Modifier
                .focusRequester(contentFocus)
                .dpadUpExitTo(upFocus)
                .dpadFocusGroup()
        } else {
            Modifier
        }
    when {
        uiState.isSearching -> {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(stateFocus)
                        .padding(top = topInset),
                contentAlignment = Alignment.Center,
            ) { GlideLoadingIndicator() }
        }

        uiState.searchErrorLog != null -> {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(stateFocus)
                        .padding(top = topInset),
                contentAlignment = Alignment.Center,
            ) {
                ChannelRequestErrorState(
                    message = stringResource(R.string.channel_search_failed),
                    errorLog = uiState.searchErrorLog,
                    onRetry = onRetry,
                )
            }
        }

        uiState.searchResults.isEmpty() -> {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(stateFocus)
                        .padding(top = topInset),
                contentAlignment = Alignment.Center,
            ) {
                GlideEmptyState(title = stringResource(R.string.channel_search_no_results, uiState.searchQuery))
            }
        }

        else -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val feedLayout = rememberFeedGridLayout(maxWidth, columnPreference)
                val plan =
                    rememberFeedGridPlan(
                        layout = feedLayout,
                        listMode = !isGridView,
                        itemCount = uiState.searchResults.size,
                        spansOwnRow = { false },
                        includeLastRun = true,
                        itemsKey = uiState.searchResults,
                        compactRowSpacing = if (!isGridView) 0.dp else feedLayout.cardSpacing,
                    )
                val padding =
                    remember(contentPadding, plan.horizontalPadding) {
                        plan.contentPadding(
                            top = contentPadding.calculateTopPadding(),
                            bottom = contentPadding.calculateBottomPadding(),
                        )
                    }
                LazyVerticalGrid(
                    columns = plan.cells,
                    state = listState,
                    // Same per-tab Down target as the tab grid: the search branch replaces it
                    // while a search is active, so the bar's Down must land here, not on the
                    // tab grid underneath. Gated to a D-pad, as there.
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .then(if (LocalDpadNavigation.current) Modifier.focusRequester(contentFocus) else Modifier)
                            .dpadUpExitTo(upFocus)
                            .dpadFocusGroup(),
                    contentPadding = padding,
                    verticalArrangement = Arrangement.spacedBy(plan.rowSpacing),
                ) {
                    itemsIndexed(
                        items = uiState.searchResults,
                        key = { _, video -> "search_${video.id}" },
                        contentType = { _, _ -> "video" },
                        span = { index, _ -> plan.span(index, spansOwnRow = false, maxLineSpan = maxLineSpan) },
                    ) { index, video ->
                        MediaVideoCard(
                            video = video,
                            layout = if (plan.isListCard(index)) VideoCardLayout.Row else VideoCardLayout.Stacked,
                            showChannel = false,
                            onClick = { onVideoClick(video) },
                            thumbnailWidth = plan.listThumbnailWidth,
                        )
                    }
                    if (uiState.searchContinuation != null) {
                        item(key = "search_load_more", span = { GridItemSpan(maxLineSpan) }) {
                            LaunchedEffect(uiState.searchResults.lastOrNull()?.id) { onLoadMore() }
                            if (uiState.isLoadingMoreSearch) {
                                GlideFeedProgress()
                            } else {
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                    item(key = "bottom_gap", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}
