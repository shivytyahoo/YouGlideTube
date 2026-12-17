package io.github.shivytyahoo.glidetube.ui.tv.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.local.ThumbnailQuality
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.ui.components.rememberFeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeFeedBody
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeFeedEffects
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeViewModel
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.HomeChipRow
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.topTopicChannels
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.topicChannels
import io.github.shivytyahoo.glidetube.ui.screens.home.rememberHomeGridStates
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSignInUnavailableDialog
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import io.github.shivytyahoo.glidetube.utils.NetworkState
import io.github.shivytyahoo.glidetube.utils.ThumbnailPrefetcher
import kotlinx.coroutines.flow.collectLatest

/** Grid cells sit edge to edge and each card insets itself, so this much of the margin is already there. */
private val CardInset = 16.dp

/**
 * TV Home: Home's own chips and feed, with the phone's cards, shelves, states and
 * prefetch. No page title (the rail says where you are) and no Refresh button: selecting Home on the
 * rail again scrolls up and then refreshes, as reselecting the tab does on a phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TvHomeScreen(
    viewModel: HomeViewModel,
    onVideoClick: (Video) -> Unit,
    onShortClick: (ShortsQueueSource) -> Unit,
    onOpenShortsFeed: () -> Unit,
    onOpenSearch: (String) -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    settings: TvHomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val dimens = LocalTvDimens.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val chips by viewModel.chips.collectAsStateWithLifecycle()
    val feedEnabled by settings.feedEnabled.collectAsStateWithLifecycle()
    val refreshOnReselect by settings.refreshOnReselect.collectAsStateWithLifecycle()
    val gridStates = rememberHomeGridStates()
    var showSignInUnavailable by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val refreshFailed = stringResource(R.string.home_refresh_failed)
    val retryLabel = stringResource(R.string.retry)
    LaunchedEffect(viewModel) {
        viewModel.refreshFailures.collectLatest {
            val result =
                snackbarHostState.showSnackbar(
                    refreshFailed,
                    actionLabel = retryLabel,
                    duration = SnackbarDuration.Long,
                )
            if (result == SnackbarResult.ActionPerformed) viewModel.refreshFeed()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.initialize(context.applicationContext)
    }
    // Warm the disk cache for the thumbnails just past the first screen, so scrolling into
    // them reads from disk instead of opening a network fetch per card. The warm uses the
    // same effective quality the cards use, runs only on an unmetered network, and each video
    // is warmed once per home session.
    val warmedThumbnailIds = remember { mutableSetOf<String>() }
    LaunchedEffect(uiState.videos) {
        val quality =
            TvMemoryPolicy.thumbnailQualityForTv(PlayerPreferences(context).currentThumbnailQuality())
        if (quality == ThumbnailQuality.OFF || NetworkState.isMetered(context)) return@LaunchedEffect
        ThumbnailPrefetcher.prefetchUpcoming(
            SingletonImageLoader.get(context),
            context,
            uiState.videos,
            warmedThumbnailIds,
            quality,
        )
    }
    HomeFeedEffects(
        viewModel = viewModel,
        uiState = uiState,
        chips = chips,
        gridStates = gridStates,
        homeFeedEnabled = feedEnabled,
        refreshHomeOnReselect = refreshOnReselect,
    )

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(top = dimens.overscanVertical),
    ) {
        if (feedEnabled && chips.chips.size > 1) {
            HomeChipRow(
                state = chips,
                scrollState = rememberTopAppBarState(),
                onSelect = viewModel::selectChip,
                modifier = Modifier.dpadFocusGroup(),
                moreLabels =
                    if (uiState.showLocalFeatures) {
                        (topicChannels.keys - topTopicChannels.toSet()).toList()
                    } else {
                        emptyList()
                    },
            )
        }
        BoxWithConstraints(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(end = dimens.overscanHorizontal - CardInset),
        ) {
            HomeFeedBody(
                viewModel = viewModel,
                uiState = uiState,
                chips = chips,
                gridStates = gridStates,
                feedLayout =
                    rememberFeedGridLayout(
                        maxWidth = maxWidth,
                        maxAutoColumns = dimens.feedMaxColumns,
                        minCellWidth = dimens.feedCardMinWidth,
                    ),
                isListView = false,
                homeFeedEnabled = feedEnabled,
                onVideoClick = onVideoClick,
                onShortClick = onShortClick,
                onNavigateToHistory = onOpenLibrary,
                onOpenShortsFeed = onOpenShortsFeed,
                onOpenSearch = onOpenSearch,
                onSignIn = { showSignInUnavailable = true },
                showShorts = true,
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = dimens.overscanVertical)
                    .dpadFocusHighlight(),
        )
        if (showSignInUnavailable) {
            TvSignInUnavailableDialog(onDismiss = { showSignInUnavailable = false })
        }
    }
}
