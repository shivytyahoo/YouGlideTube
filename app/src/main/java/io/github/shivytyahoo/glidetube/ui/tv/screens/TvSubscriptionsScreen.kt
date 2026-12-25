package io.github.shivytyahoo.glidetube.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.HomeFeedColumns
import io.github.shivytyahoo.glidetube.data.model.Channel
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSearchField
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionSortMode
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsEmptyState
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsFeedContent
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsFeedEffects
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsManageContent
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsViewModel
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.labelRes
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.rememberSubscriptionChannels
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import kotlinx.coroutines.launch

/** Grid cells sit edge to edge and each card insets itself, so this much of the margin is already there. */
private val CardInset = 16.dp
private val HeaderHorizontalPadding = 16.dp

/**
 * TV Subscriptions: the phone's feed (quick access avatars, refresh status, the Shorts
 * shelf, the video grid), its channel list behind "View all" with the same search and
 * sort, and the same header actions. Selecting Subscriptions on the rail again scrolls
 * up and refreshes, as reselecting the tab does on a phone.
 */
@Composable
fun TvSubscriptionsScreen(
    viewModel: SubscriptionsViewModel,
    onVideoClick: (Video) -> Unit,
    onShortClick: (ShortsQueueSource) -> Unit,
    showShorts: Boolean,
    onChannelClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = LocalTvDimens.current
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val feedGridState = rememberLazyGridState()
    var isManagingSubs by remember { mutableStateOf(false) }
    var manageShowsMusic by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }
    val sortSelectedFocus =
        remember {
            androidx.compose.ui.focus
                .FocusRequester()
        }
    androidx.compose.runtime.LaunchedEffect(showSortMenu) {
        if (showSortMenu) {
            androidx.compose.runtime.withFrameNanos {}
            runCatching { sortSelectedFocus.requestFocus() }
        }
    }
    val channels = rememberSubscriptionChannels(uiState)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    SubscriptionsFeedEffects(
        viewModel = viewModel,
        feedGridState = feedGridState,
        videos = uiState.recentVideos,
        isManagingSubs = isManagingSubs,
    )
    BackHandler(enabled = isManagingSubs) {
        isManagingSubs = false
        searchQuery = ""
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .padding(top = dimens.overscanVertical, end = dimens.overscanHorizontal - CardInset),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = HeaderHorizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isManagingSubs) {
                    GlideSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = stringResource(R.string.subscriptions_search_placeholder),
                        modifier = Modifier.width(dimens.subscriptionsSearchFieldWidth),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box {
                        IconButton(onClick = { showSortMenu = true }, modifier = Modifier.dpadFocusHighlight()) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.subscriptions_sort_label),
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            Text(
                                text = stringResource(R.string.subscriptions_sort_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                            SubscriptionSortMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    modifier =
                                        Modifier
                                            .dpadFocusHighlight()
                                            .then(
                                                if (uiState.sortMode == mode) {
                                                    Modifier.focusRequester(sortSelectedFocus)
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    text = { Text(stringResource(mode.labelRes())) },
                                    onClick = {
                                        viewModel.setSortMode(mode)
                                        showSortMenu = false
                                    },
                                    trailingIcon = {
                                        if (uiState.sortMode == mode) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::refreshFeed, modifier = Modifier.dpadFocusHighlight()) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.home_refresh_feed),
                        )
                    }
                    IconButton(onClick = { viewModel.toggleViewMode() }, modifier = Modifier.dpadFocusHighlight()) {
                        Icon(
                            imageVector =
                                if (uiState.isFullWidthView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                            contentDescription = stringResource(R.string.toggle_view_mode),
                        )
                    }
                    IconButton(
                        onClick = {
                            manageShowsMusic = false
                            isManagingSubs = true
                        },
                        modifier = Modifier.dpadFocusHighlight(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.search_subscriptions),
                        )
                    }
                }
            }

            when {
                isManagingSubs -> {
                    SubscriptionsManageContent(
                        channels = channels.sorted,
                        searchQuery = searchQuery,
                        mutedChannelIds = uiState.mutedChannelIds,
                        excludedShortsChannelIds = uiState.excludedShortsChannelIds,
                        onChannelClick = onChannelClick,
                        onNotificationChange = viewModel::updateNotificationState,
                        onShortsExcludeChange = viewModel::setShortsChannelExcluded,
                        onUnsubscribe = { channel ->
                            viewModel.unsubscribe(channel.id)
                            scope.launch {
                                val result =
                                    snackbarHostState.showSnackbar(
                                        message =
                                            context.getString(
                                                R.string.unsubscribed_from_template,
                                                channel.name,
                                            ),
                                        actionLabel = context.getString(R.string.undo),
                                        duration = SnackbarDuration.Short,
                                    )
                                if (result == SnackbarResult.ActionPerformed) {
                                    viewModel.subscribeChannel(channel)
                                }
                            }
                        },
                        showsMusic = manageShowsMusic,
                        onShowsMusicChange = { manageShowsMusic = it },
                    )
                }

                uiState.subscribedChannels.isEmpty() && uiState.recentVideos.isEmpty() -> {
                    SubscriptionsEmptyState(modifier = Modifier.fillMaxSize())
                }

                else -> {
                    SubscriptionsFeedContent(
                        state = uiState,
                        videos = uiState.recentVideos,
                        topChannels = channels.quickAccess,
                        gridState = feedGridState,
                        columnPreference = HomeFeedColumns.AUTO,
                        onRefresh = viewModel::refreshFeed,
                        onVideoClick = onVideoClick,
                        onShortClick = onShortClick,
                        onChannelClick = onChannelClick,
                        onViewAllClick = {
                            manageShowsMusic = false
                            isManagingSubs = true
                        },
                        onMusicSubscriptionsClick = {
                            manageShowsMusic = true
                            isManagingSubs = true
                        },
                        onRetryFailedChannels = viewModel::retryFailedChannels,
                        onDismissFailedChannels = viewModel::dismissFailedChannels,
                        maxAutoColumns = dimens.feedMaxColumns,
                        minCellWidth = dimens.feedCardMinWidth,
                        showShorts = showShorts,
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
