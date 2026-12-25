package io.github.shivytyahoo.glidetube.ui.screens.shorts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.toVideo
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.player.shorts.ShortsPlayerPool
import io.github.shivytyahoo.glidetube.ui.OnTabReselected
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.GlideTab
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.LocalMediaNavigator
import io.github.shivytyahoo.glidetube.ui.components.shared.CommentSortFilter
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideDescriptionBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideLoadingIndicator
import io.github.shivytyahoo.glidetube.ui.components.shared.applyVideoCommentFilters
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberVideoShareAction
import io.github.shivytyahoo.glidetube.ui.components.shared.videoCommentSortFor
import io.github.shivytyahoo.glidetube.ui.components.shorts.SHORTS_SHEET_HEIGHT_FRACTION
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsDownloadDialog
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsSettingsSheet
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsSettingsSheetState
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsTopBar
import io.github.shivytyahoo.glidetube.ui.components.shorts.rememberShortsReelSettings
import io.github.shivytyahoo.glidetube.ui.components.shorts.rememberShortsSheetInsetState
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrim
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSheetFocusTrap
import io.github.shivytyahoo.glidetube.ui.utils.rememberIsOnUnmeteredNetwork
import io.github.shivytyahoo.glidetube.utils.YouTubeLink
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

private val SnackbarBottomPadding = 80.dp

@Composable
fun ShortsScreen(
    source: ShortsQueueSource,
    onBack: () -> Unit,
    onChannelClick: (String) -> Unit,
    bottomNavOverlayPadding: Dp = 0.dp,
    enableDpadPaging: Boolean = false,
    modifier: Modifier = Modifier,
    viewModel: ShortsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val navigator = LocalMediaNavigator.current
    val playerPreferences = remember(context) { PlayerPreferences(context) }
    val reelSettings = rememberShortsReelSettings(playerPreferences, dpadEnabled = enableDpadPaging)
    val uiState by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val shareVideo = rememberVideoShareAction()

    val isInPip by GlobalPlayerState.isInPipMode.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMessage by viewModel.snackbarMessage.collectAsState()
    // Tapping the Shorts tab again reloads the feed from the start, like every other
    // tab's reselect refresh (2026-11-12).
    OnTabReselected(GlideTab.Shorts.route) { viewModel.retry(source) }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
            viewModel.clearSnackbar()
        }
    }
    val voteUnavailable by viewModel.voteUnavailable.collectAsState()
    LaunchedEffect(voteUnavailable) {
        voteUnavailable?.let {
            snackbarHostState.showSnackbar(
                message = context.getString(R.string.shorts_sign_in_to_vote),
                duration = SnackbarDuration.Short,
            )
            viewModel.clearVoteUnavailable()
        }
    }

    val isWifi = rememberIsOnUnmeteredNetwork()
    // Null until DataStore has actually emitted. Resolving against a placeholder height would key
    // the playback-stream cache differently from the ViewModel's prefetch (which reads the real
    // preference), guaranteeing a miss — and the correction would then re-resolve and reload all
    // three pooled players on every entry to the screen.
    val shortsQualityPair by remember(playerPreferences) {
        playerPreferences.shortsQualityWifi.combine(playerPreferences.shortsQualityCellular, ::Pair)
    }.collectAsState(initial = null)
    val shortsTargetHeight by remember(isWifi, shortsQualityPair) {
        derivedStateOf { shortsQualityPair?.let { (wifi, cellular) -> shortsTargetHeight(isWifi, wifi, cellular) } }
    }

    var showCommentsSheet by remember { mutableStateOf(false) }
    var showDescriptionSheet by remember { mutableStateOf(false) }
    val settingsSheet = remember { ShortsSettingsSheetState() }
    var commentSortFilter by remember { mutableStateOf(CommentSortFilter.TOP) }
    var commentsTimedOnly by remember { mutableStateOf(false) }
    val comments by viewModel.commentsState.collectAsState()
    val isLoadingComments by viewModel.isLoadingComments.collectAsState()
    val commentsHasMore by viewModel.commentsHasMore.collectAsState()
    val isLoadingMoreComments by viewModel.isLoadingMoreComments.collectAsState()
    val commentSortOptions by viewModel.commentSortOptions.collectAsState()
    val commentTotalText by viewModel.commentTotalText.collectAsState()
    val createCommentParams by viewModel.createCommentParams.collectAsState()
    val canPostComment = createCommentParams != null
    val visibleComments =
        remember(comments, commentSortFilter, commentsTimedOnly) {
            applyVideoCommentFilters(comments, commentSortFilter, commentsTimedOnly)
        }

    LaunchedEffect(source) { viewModel.load(source) }

    // TV focus: the pager owns a requester, and closing any sheet hands focus back
    // to it; the sheets themselves trap focus while open (side panel or trap below).
    val pagerFocusRequester = remember { FocusRequester() }
    val railFocusRequester = remember { FocusRequester() }
    val metadataFocusRequester = remember { FocusRequester() }
    var railHasFocus by remember { mutableStateOf(false) }
    var metadataHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(showCommentsSheet, showDescriptionSheet, settingsSheet.isOpen, enableDpadPaging) {
        if (!enableDpadPaging) return@LaunchedEffect
        if (!showCommentsSheet && !showDescriptionSheet && !settingsSheet.isOpen) pagerFocusRequester.requestFocus()
    }

    // Release the pool on the way out — unless a later Shorts screen has claimed it in the meantime.
    // An external /shorts/ link arriving while the Shorts tab is open pushes a second destination,
    // and the outgoing screen's dispose runs after the incoming one has already prepared its players.
    DisposableEffect(Unit) {
        val playerPool = ShortsPlayerPool.getInstance()
        val hostToken = playerPool.acquireHost()
        viewModel.onScreenVisible()
        onDispose {
            viewModel.onScreenHidden()
            playerPool.releaseIfHost(hostToken)
        }
    }

    val sheetInsets = rememberShortsSheetInsetState()
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                .background(PlayerScrim),
    ) {
        val canShrinkReel = maxHeight > maxWidth
        // A TV is always landscape, so gating on orientation left the sheet with no
        // bounded height and its weighted list collapsed; on TV the height is fixed
        // regardless of orientation.
        val sheetExpandedHeight = (maxHeight * SHORTS_SHEET_HEIGHT_FRACTION).takeIf { canShrinkReel || enableDpadPaging }
        val sheetExpandedHeightPx = with(density) { (sheetExpandedHeight ?: 0.dp).toPx() }
        SideEffect {
            sheetInsets.containerHeightPx = constraints.maxHeight.toFloat()
            sheetInsets.shrinkEnabled = canShrinkReel
        }
        // The download dialog counts too: media and Space keys must not act behind it,
        // and auto-advance waits while it is up.
        val screenSheetOpen =
            showCommentsSheet || showDescriptionSheet || settingsSheet.isOpen ||
                settingsSheet.downloadVideo != null

        when {
            uiState.isLoading && uiState.shorts.isEmpty() -> {
                GlideLoadingIndicator()
            }

            uiState.error != null && uiState.shorts.isEmpty() -> {
                GlideErrorState(
                    error = uiState.error ?: stringResource(R.string.error_short_load),
                    onRetry = { viewModel.retry(source) },
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            // Loaded but empty is a state of its own, with a retry the remote can reach,
            // never a blank screen with nowhere for focus to land.
            !uiState.isLoading && uiState.shorts.isEmpty() -> {
                GlideErrorState(
                    error = stringResource(R.string.error_no_shorts_found),
                    onRetry = { viewModel.retry(source) },
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            uiState.shorts.isNotEmpty() -> {
                ShortsPager(
                    shorts = uiState.shorts,
                    currentIndex = uiState.currentIndex,
                    isLoadingMore = uiState.isLoadingMore,
                    isInPip = isInPip,
                    shortsTargetHeight = shortsTargetHeight,
                    playerPreferences = playerPreferences,
                    viewModel = viewModel,
                    reelSettings = reelSettings,
                    settingsSheet = settingsSheet,
                    sheetInsets = sheetInsets,
                    screenSheetOpen = screenSheetOpen,
                    bottomNavOverlayPadding = bottomNavOverlayPadding,
                    enableDpadPaging = enableDpadPaging,
                    pagerFocusRequester = pagerFocusRequester,
                    railFocusRequester = railFocusRequester,
                    railHasFocus = railHasFocus,
                    onRailFocusChanged = { railHasFocus = it },
                    metadataFocusRequester = metadataFocusRequester,
                    metadataHasFocus = metadataHasFocus,
                    onMetadataFocusChanged = { metadataHasFocus = it },
                    onChannelClick = onChannelClick,
                    onCommentsClick = { short ->
                        viewModel.loadComments(short.id)
                        showCommentsSheet = true
                    },
                    onDescriptionClick = { short ->
                        viewModel.loadShortDescription(short.id)
                        showDescriptionSheet = true
                    },
                    onShareClick = { short -> shareVideo(short.id, short.title, true) },
                    // The pivot panel header names the track's own video when the sound
                    // comes from one, and the pill opens the Shorts player at it. Original
                    // audio has no video of its own, so search stays the fallback there.
                    onSoundClick = { short ->
                        short.soundAudioVideoId
                            ?.let { navigator.openLink(YouTubeLink.Short(it)) }
                            ?: navigator.openSearch(short.soundTitle)
                    },
                )
            }
        }

        ShortsCommentsSheets(
            showCommentsSheet = showCommentsSheet,
            enableDpadPaging = enableDpadPaging,
            comments = visibleComments,
            isLoading = isLoadingComments,
            selectedFilter = commentSortFilter,
            totalText = commentTotalText,
            timedOnly = commentsTimedOnly,
            onTimedChange = { commentsTimedOnly = it },
            onFilterChanged = { filter ->
                commentSortFilter = filter
                videoCommentSortFor(commentSortOptions, filter)?.let { sort ->
                    uiState.shorts
                        .getOrNull(uiState.currentIndex)
                        ?.id
                        ?.let { videoId -> viewModel.selectCommentSort(videoId, sort) }
                }
            },
            onLoadReplies = { viewModel.loadCommentReplies(it) },
            onLoadMoreReplies = { viewModel.loadMoreCommentReplies(it) },
            isSignedIn = YouTube.isSignedIn(),
            onRequireSignIn =
                if (!YouTube.isSignedIn()) {
                    {
                        io.github.shivytyahoo.glidetube.ui.screens.settings.account
                            .launchGoogleSignIn(context)
                    }
                } else {
                    null
                },
            canPostComment = canPostComment,
            onPostComment = viewModel::postComment,
            onToggleLike = viewModel::toggleCommentLike,
            onToggleDislike = viewModel::toggleCommentDislike,
            onPostReply = { comment, text, onResult -> viewModel.postCommentReply(comment, text, onResult) },
            onEditComment = { comment, text, onResult -> viewModel.editComment(comment, text, onResult) },
            onDeleteComment = { comment, onResult -> viewModel.deleteComment(comment, onResult) },
            onAuthorClick = { authorChannelRef ->
                showCommentsSheet = false
                onChannelClick(authorChannelRef)
            },
            onDismiss = { showCommentsSheet = false },
            isLoadingMore = isLoadingMoreComments,
            onLoadMore = viewModel::loadMoreComments,
            hasMore = commentsHasMore,
            sheetInsets = sheetInsets,
            sheetExpandedHeight = sheetExpandedHeight,
            sheetExpandedHeightPx = sheetExpandedHeightPx,
        )

        if (showDescriptionSheet && uiState.shorts.isNotEmpty()) {
            DisposableEffect(Unit) { onDispose { sheetInsets.release() } }
            val safeIndex = uiState.currentIndex.coerceIn(0, uiState.shorts.size - 1)
            TvSheetFocusTrap(enabled = enableDpadPaging, isOpen = true) {
                GlideDescriptionBottomSheet(
                    video = uiState.shorts[safeIndex].toVideo(),
                    descriptionPage = uiState.shorts[safeIndex].descriptionPage,
                    expandedHeight = sheetExpandedHeight,
                    onHashtagClick = navigator::openSearch,
                    onTagClick = navigator::openSearch,
                    onSheetProgressChange = { progress -> sheetInsets.follow(sheetExpandedHeightPx * progress) },
                    dismissOnOutsideTap = true,
                    onDismiss = { showDescriptionSheet = false },
                )
            }
        }

        val settingsShort = settingsSheet.targetId?.let { id -> uiState.shorts.firstOrNull { it.id == id } }
        if (settingsShort != null) {
            DisposableEffect(Unit) { onDispose { sheetInsets.release() } }
            TvSheetFocusTrap(enabled = enableDpadPaging, isOpen = true) {
                ShortsSettingsSheet(
                    short = settingsShort,
                    settings = reelSettings,
                    state = settingsSheet,
                    playerPool = ShortsPlayerPool.getInstance(),
                    viewModel = viewModel,
                    playerPreferences = playerPreferences,
                    onWantMore = { viewModel.wantMoreLikeThis(settingsShort) },
                    onNotInterested = { viewModel.notInterested(settingsShort) },
                    onBlockChannel = { viewModel.blockChannel(settingsShort) },
                    onDownload = { scope.launch { settingsSheet.prepareDownload(settingsShort, viewModel) } },
                    onDismiss = settingsSheet::close,
                    expandedHeight = sheetExpandedHeight,
                    onSheetProgressChange = { progress -> sheetInsets.follow(sheetExpandedHeightPx * progress) },
                    bottomContentPadding = bottomNavOverlayPadding,
                )
            }
        }
        ShortsDownloadDialog(state = settingsSheet, style = reelSettings.downloadDialogStyle)

        ShortsTopBar(
            visible = uiState.shorts.isNotEmpty() && !isInPip,
            showBackButton = source != ShortsQueueSource.Feed,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
            dpadEnabled = enableDpadPaging,
        )

        if (isInPip) return@BoxWithConstraints
        SnackbarHost(
            hostState = snackbarHostState,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = SnackbarBottomPadding),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shape = MaterialTheme.shapes.medium,
            )
        }
    }
}
