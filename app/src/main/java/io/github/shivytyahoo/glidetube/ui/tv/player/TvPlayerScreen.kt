package io.github.shivytyahoo.glidetube.ui.tv.player

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.PlayerOverlayPreferences
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.player.subtitle.SubtitleChoice
import io.github.shivytyahoo.glidetube.ui.components.rememberDeArrowResult
import io.github.shivytyahoo.glidetube.ui.components.shared.ChannelAvatarImage
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.HdrBadge
import io.github.shivytyahoo.glidetube.ui.components.shared.SaveVideoSheet
import io.github.shivytyahoo.glidetube.ui.components.shared.card.LocalVideoCardPreferences
import io.github.shivytyahoo.glidetube.ui.components.shared.card.rememberKnownOriginalTitle
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift
import io.github.shivytyahoo.glidetube.ui.components.shared.videoMetadataLine
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.UpcomingVideoOverlay
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.VideoPlayerSurface
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.PlayerControlActions
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.ScrimEdge
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.playerEdgeScrim
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.overlay.AutoplayCountdownOverlay
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.overlay.SponsorBlockSkipButton
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.overlay.findActiveManualSponsorSegment
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.subtitle.Media3SubtitleOverlay
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.effects.KeepScreenOnEffect
import io.github.shivytyahoo.glidetube.ui.screens.player.effects.PositionTrackingEffect
import io.github.shivytyahoo.glidetube.ui.screens.player.effects.WatchProgressSaveEffect
import io.github.shivytyahoo.glidetube.ui.screens.player.state.PlayerSheet
import io.github.shivytyahoo.glidetube.ui.screens.player.state.rememberPlayerCommentsUiState
import io.github.shivytyahoo.glidetube.ui.screens.player.state.rememberPlayerScreenState
import io.github.shivytyahoo.glidetube.ui.screens.player.state.rememberVideoPlayerPreferences
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContent
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContentSecondary
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimEdgeGradient
import io.github.shivytyahoo.glidetube.ui.tv.input.TvPlayerAction
import io.github.shivytyahoo.glidetube.ui.tv.player.state.TvOverlayMode
import io.github.shivytyahoo.glidetube.ui.tv.player.state.TvPlayerOverlayController
import io.github.shivytyahoo.glidetube.ui.tv.player.state.TvScrubController
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import io.github.shivytyahoo.glidetube.utils.formatLikeCount
import kotlinx.coroutines.delay

private const val MEDIA_KEY_SEEK_MS = 10_000L

/** Room between the HDR badge and the top-left title, so the two never overlap. */
private val TvTitleBadgeClearance = 40.dp
private val AvatarSize = 28.dp
private val ChannelNameMaxWidth = 240.dp
private val ChannelButtonPadding = PaddingValues(start = 6.dp, end = 16.dp)

/**
 * Full-screen TV player: the phone player's surface, captions, seek bar, transport, skip button,
 * autoplay countdown and sheets, driven by the remote. Keys go through [TvPlayerInput]; scrubbing is
 * preview-then-commit through [TvScrubController]; the controls hide on one restartable delay.
 */
@Composable
fun TvPlayerScreen(
    video: Video,
    viewModel: VideoPlayerViewModel,
    onClose: () -> Unit,
    onOpenChannel: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Back with the controls hidden shrinks to the mini bar instead of closing, when offered. */
    onMinimize: (() -> Unit)? = null,
) {
    val manager = remember { EnhancedPlayerManager.getInstance() }
    val playerState by manager.playerState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = rememberVideoPlayerPreferences(context)
    val screenState = rememberPlayerScreenState()
    val commentsUiState = rememberPlayerCommentsUiState(viewModel)
    val overlayPreferences by prefs.preferences.overlayPreferences.collectAsState(initial = remember { PlayerOverlayPreferences() })
    val sponsorColors =
        remember(overlayPreferences.sponsorCategoryColors) {
            overlayPreferences.sponsorCategoryColors.mapValues { (_, argb) -> Color(argb) }
        }

    val overlayController = remember { TvPlayerOverlayController { SystemClock.uptimeMillis() } }
    val scrubController = remember { TvScrubController() }
    val overlayState by overlayController.state.collectAsStateWithLifecycle()
    var scrubUiState by remember { mutableStateOf(TvScrubController.ScrubState()) }
    var showSave by remember { mutableStateOf(false) }
    var showSignIn by remember { mutableStateOf(false) }
    // The decoded aspect ratio, for the resize frame: 16:9 until the player reports the real one.
    var videoAspectRatio by remember(video.id) { mutableFloatStateOf(16f / 9f) }

    val rootFocusRequester = remember { FocusRequester() }
    val seekBarFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val channelFocusRequester = remember { FocusRequester() }
    val upNextFocusRequester = remember { FocusRequester() }
    val countdownFocusRequester = remember { FocusRequester() }
    var seekBarFocused by remember { mutableStateOf(false) }
    var titleRowFocused by remember { mutableStateOf(false) }
    var upNextShown by remember { mutableStateOf(false) }
    // Up Next was asked for while its videos were still loading: honoured on arrival
    // while the transport is still up, dropped when the controls hide.
    var pendingUpNext by remember(video.id) { mutableStateOf(false) }
    var sponsorSkipFocused by remember { mutableStateOf(false) }
    // Sheets opened from another sheet (More -> Queue, Description -> Chapters) remember
    // their parent, so Back returns there instead of closing every panel at once.
    var sheetParents by remember { mutableStateOf<List<PlayerSheet>>(emptyList()) }
    // Up Next browsing state lives here, keyed by video: closing and reopening the rail
    // (or a page appending inside it) keeps each row's scroll and the focused card.
    val upNextRelatedListState = remember(video.id) { LazyListState() }
    val upNextQueueListState = remember(video.id) { LazyListState() }
    val upNextScrollState = remember(video.id) { ScrollState(0) }
    var upNextFocusedVideoId by remember(video.id) { mutableStateOf<String?>(null) }
    var pendingFocusTarget by remember { mutableStateOf(TvPlayerFocusTarget.PLAY_PAUSE) }

    val autoplayCountdown by manager.autoplayCountdown.collectAsStateWithLifecycle()
    val sponsorSegments by manager.sponsorSegments.collectAsStateWithLifecycle()
    val queueVideos by manager.queueVideos.collectAsStateWithLifecycle()
    val currentQueueIndex by manager.currentQueueIndexState.collectAsStateWithLifecycle()

    // Stable position lambdas: fresh lambdas here used to make the controls an unstable-param
    // recomposition on every 250 ms position tick. These instances never change — they read the
    // screen state when called — so the controls only recompose when their own inputs change.
    val positionMs = remember(screenState) { { screenState.currentPosition } }
    val durationMs = remember(screenState) { { screenState.duration } }
    // SponsorBlock only needs whole seconds: coarsening here drops this screen's recompositions
    // from four per second to one, while the skip button stays correct to the second.
    val sponsorBlockPositionMs by remember(screenState) {
        derivedStateOf { (screenState.currentPosition / 1_000L) * 1_000L }
    }
    // The like count the phone's like pill shows: the cached video's count (backfilled from the
    // dislike-counts service) plus the viewer's own tap since load. Zero shows no count.
    val likeCount =
        (
            (uiState.cachedVideo?.takeIf { it.id == video.id }?.likeCount ?: video.likeCount) +
                uiState.likeCountDelta
        ).coerceAtLeast(0L)
    val likeCountText =
        likeCount.takeIf { it > 0L }?.let { formatLikeCount(it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()) }

    PositionTrackingEffect(
        isPlaying = playerState.isPlaying,
        screenState = screenState,
        showsPreciseProgress = overlayState.mode == TvOverlayMode.TRANSPORT || overlayState.mode == TvOverlayMode.SEEK,
    )
    KeepScreenOnEffect(
        isPlaying = playerState.isPlaying || playerState.isBuffering,
        activity = context as? android.app.Activity,
        lifecycleOwner = lifecycleOwner,
    )
    // History and Continue Watching are written here, as the phone's player overlay does.
    WatchProgressSaveEffect(
        video = video,
        isPlaying = playerState.isPlaying,
        currentPosition = { manager.getCurrentPosition().coerceAtLeast(0L) },
        duration = { manager.getDuration().coerceAtLeast(0L) },
        uiState = uiState,
        viewModel = viewModel,
    )
    TvPlayerSheetEffects(video.id, screenState, viewModel, prefs.commentsEnabled, commentsUiState.canPostComment)

    fun openSheet(sheet: PlayerSheet) {
        sheetParents = emptyList()
        screenState.open(sheet)
        overlayController.openPanel()
    }

    fun openNestedSheet(sheet: PlayerSheet) {
        screenState.activeSheet
            .takeIf { it != PlayerSheet.None }
            ?.let { sheetParents = sheetParents + it }
        screenState.open(sheet)
        overlayController.openPanel()
    }

    fun closeSheet() {
        sheetParents = emptyList()
        screenState.closeSheet()
        overlayController.closePanel()
    }

    /** Back from a nested sheet returns to its parent; only the root sheet closes. */
    fun backFromSheet() {
        val parent = sheetParents.lastOrNull()
        if (parent == null) {
            closeSheet()
        } else {
            sheetParents = sheetParents.dropLast(1)
            screenState.open(parent)
            overlayController.openPanel()
        }
    }

    /**
     * A centred action surface owns Center and the D-pad: the load error's Retry, the
     * premiere reminder, the sponsor skip button and the save/sign-in dialogs. Without
     * this the root preview toggles playback under their focused buttons and OK is dead.
     * Read fresh on every key, never captured.
     */
    fun hasBlockingOverlay(): Boolean {
        if (showSave || showSignIn) return true
        val ui = viewModel.uiState.value
        if (ui.isUpcoming) return ui.upcomingReleaseTimeMs != null
        if (ui.error != null) return true
        return findActiveManualSponsorSegment(
            sponsorSegments = manager.sponsorSegments.value,
            currentPositionMs = screenState.currentPosition,
            skippedUuids = emptySet(),
            categoryActions = manager.sbCategoryActions,
            playbackEnded = manager.playerState.value.hasEnded,
        ) != null
    }

    // A notification tap asked for this video's comments: open the sheet once the
    // player shows that video, scrolling to the comment when it is in the loaded page.
    val pendingCommentsOpen by GlobalPlayerState.pendingCommentsOpen.collectAsStateWithLifecycle()
    LaunchedEffect(pendingCommentsOpen, video.id) {
        val pending = pendingCommentsOpen ?: return@LaunchedEffect
        if (pending.videoId != video.id) return@LaunchedEffect
        GlobalPlayerState.consumePendingCommentsOpen()
        if (screenState.activeSheet !is PlayerSheet.Comments) {
            openSheet(
                PlayerSheet.Comments(
                    fullscreen = true,
                    targetCommentId = pending.targetCommentId,
                ),
            )
        }
    }

    fun toggleSubscription() {
        if (!YouTube.isSignedIn()) {
            showSignIn = true
        } else {
            viewModel.toggleSubscription(video.channelId, video.channelName, video.channelThumbnailUrl)
        }
    }

    fun playFromPlayer(next: Video) {
        GlobalPlayerState.setCurrentVideo(next)
        viewModel.playVideo(next, userOpened = false)
        overlayController.hide()
    }

    fun revealTransport(target: TvPlayerFocusTarget) {
        val mode = overlayController.state.value.mode
        if (mode == TvOverlayMode.HIDDEN || mode == TvOverlayMode.SEEK) {
            pendingFocusTarget = target
            overlayController.showTransport()
        }
    }

    fun perform(
        action: TvPlayerAction,
        repeatCount: Int,
    ) {
        when (action) {
            TvPlayerAction.TOGGLE_PLAYBACK -> {
                if (manager.playerState.value.isPlaying) manager.pause() else manager.play()
                revealTransport(TvPlayerFocusTarget.PLAY_PAUSE)
            }

            TvPlayerAction.PLAY -> {
                manager.play()
                revealTransport(TvPlayerFocusTarget.PLAY_PAUSE)
            }

            TvPlayerAction.PAUSE -> {
                manager.pause()
                revealTransport(TvPlayerFocusTarget.PLAY_PAUSE)
            }

            TvPlayerAction.SEEK_BACK -> {
                manager.seekTo((manager.getCurrentPosition() - MEDIA_KEY_SEEK_MS).coerceAtLeast(0L))
            }

            TvPlayerAction.SEEK_FORWARD -> {
                manager.seekTo(manager.getCurrentPosition() + MEDIA_KEY_SEEK_MS)
            }

            TvPlayerAction.NEXT -> {
                viewModel.playNext()
            }

            TvPlayerAction.PREVIOUS -> {
                viewModel.playPrevious()
            }

            TvPlayerAction.TOGGLE_CAPTIONS -> {
                val state = manager.playerState.value
                if (state.selectedSubtitleUrl != null) {
                    manager.selectSubtitle(null)
                } else {
                    SubtitleChoice.preferred(state.availableSubtitles, languageTag = null)?.let { manager.selectSubtitle(it.url) }
                }
            }

            TvPlayerAction.SHOW_TRANSPORT -> {
                revealTransport(TvPlayerFocusTarget.PLAY_PAUSE)
            }

            TvPlayerAction.SHOW_UP_NEXT -> {
                // Never show an empty rail: while related videos load, remember the
                // request and focus the rail when they land (see the effect below).
                when (
                    tvUpNextRequest(
                        hasContent =
                            manager.queueVideos.value
                                .drop(manager.currentQueueIndexState.value + 1)
                                .isNotEmpty() ||
                                viewModel.uiState.value.relatedVideos
                                    .isNotEmpty(),
                        isLoading = viewModel.uiState.value.isLoading,
                    )
                ) {
                    TvUpNextRequest.SHOW -> {
                        upNextShown = true
                        revealTransport(TvPlayerFocusTarget.UP_NEXT)
                    }

                    TvUpNextRequest.WAIT_FOR_LOAD -> {
                        pendingUpNext = true
                        viewModel.loadMoreRelatedTv()
                        revealTransport(TvPlayerFocusTarget.PLAY_PAUSE)
                    }

                    TvUpNextRequest.UNAVAILABLE -> {
                        revealTransport(TvPlayerFocusTarget.PLAY_PAUSE)
                    }
                }
            }

            TvPlayerAction.SCRUB_BACK, TvPlayerAction.SCRUB_FORWARD -> {
                scrubUiState =
                    scrubController.beginOrStep(
                        direction = if (action == TvPlayerAction.SCRUB_BACK) -1 else 1,
                        repeatCount = repeatCount,
                        currentPositionMs = manager.getCurrentPosition().coerceAtLeast(0L),
                        durationMs = manager.getDuration().coerceAtLeast(0L),
                    )
                // A live stream has no seek bar to focus, so it keeps the full controls
                // with focus on play/pause; aiming at the absent seek bar stranded focus.
                if (manager.playerState.value.isLive) {
                    revealTransport(TvPlayerFocusTarget.PLAY_PAUSE)
                } else {
                    overlayController.showSeek()
                }
            }

            TvPlayerAction.COMMIT_SCRUB -> {
                scrubController.commit()?.let(manager::seekTo)
                scrubUiState = scrubController.current
            }
        }
        overlayController.onUserInteraction()
    }

    val input =
        remember {
            TvPlayerInput(
                overlayMode = {
                    if (manager.autoplayCountdown.value.isActive) TvOverlayMode.PANEL else overlayController.state.value.mode
                },
                seekBarFocused = { seekBarFocused },
                isScrubbing = { scrubController.current.isScrubbing },
                perform = ::perform,
                onInteraction = overlayController::onUserInteraction,
                titleRowFocused = { titleRowFocused },
                onDownFromControls = {
                    // Down opens Up Next only when it has cards. While they load the
                    // request is remembered (auto-hide keeps running, focus stays put);
                    // with nothing coming, Down is left to focus search.
                    if (upNextShown) {
                        false
                    } else {
                        when (
                            tvUpNextRequest(
                                hasContent =
                                    manager.queueVideos.value
                                        .drop(manager.currentQueueIndexState.value + 1)
                                        .isNotEmpty() ||
                                        viewModel.uiState.value.relatedVideos
                                            .isNotEmpty(),
                                isLoading = viewModel.uiState.value.isLoading,
                            )
                        ) {
                            TvUpNextRequest.SHOW -> {
                                upNextShown = true
                                true
                            }

                            TvUpNextRequest.WAIT_FOR_LOAD -> {
                                pendingUpNext = true
                                viewModel.loadMoreRelatedTv()
                                true
                            }

                            TvUpNextRequest.UNAVAILABLE -> {
                                false
                            }
                        }
                    }
                },
                blockingOverlay = ::hasBlockingOverlay,
            )
        }

    TvOverlayAutoHideEffect(
        overlayController,
        overlayState,
        playerState.isPlaying,
        scrubUiState.isScrubbing,
        upNextShown = upNextShown && (queueVideos.drop(currentQueueIndex + 1).isNotEmpty() || uiState.relatedVideos.isNotEmpty()),
    )
    TvZoomIndicatorEffect(screenState)
    TvOverlayFocusEffect(
        mode = overlayState.mode,
        rootFocusRequester = rootFocusRequester,
        transportTarget = {
            val target = pendingFocusTarget
            pendingFocusTarget = TvPlayerFocusTarget.PLAY_PAUSE
            when (target) {
                TvPlayerFocusTarget.SEEK_BAR -> seekBarFocusRequester
                TvPlayerFocusTarget.PLAY_PAUSE -> playPauseFocusRequester
                TvPlayerFocusTarget.UP_NEXT -> upNextFocusRequester
            }
        },
        onHidden = {
            upNextShown = false
            pendingUpNext = false
        },
    )

    LaunchedEffect(video.id) {
        rootFocusRequester.requestFocus()
    }
    // The Up Next continuation page loads on the rail's first open, not eagerly per
    // video: most watches never open the rail, and the extra page cost a network round
    // trip (and its decode) on every video start on a 2 GB TV. The loader drops the
    // call while a page is in flight or before the first page's token exists.
    var upNextContinuationLoaded by remember(video.id) { mutableStateOf(false) }
    LaunchedEffect(upNextShown, video.id) {
        if (upNextShown && !upNextContinuationLoaded) {
            upNextContinuationLoaded = true
            viewModel.loadMoreRelatedTv()
        }
    }
    val upNextHasContent = queueVideos.drop(currentQueueIndex + 1).isNotEmpty() || uiState.relatedVideos.isNotEmpty()
    LaunchedEffect(upNextShown, upNextHasContent) {
        if (upNextShown && upNextHasContent && overlayController.state.value.mode == TvOverlayMode.TRANSPORT) {
            upNextFocusRequester.requestFocus()
        } else if (upNextShown && !upNextHasContent) {
            // The rail emptied under the remote (a new video, a queue change): close it
            // and hand focus back instead of stranding it on an unattached requester.
            upNextShown = false
            if (overlayController.state.value.mode == TvOverlayMode.TRANSPORT) {
                playPauseFocusRequester.requestFocus()
            }
        } else if (!upNextShown) {
            viewModel.setTvUpNextProtectedHeadCount(Int.MAX_VALUE)
        }
    }
    // A remembered Up Next request lands as soon as its videos do, while the transport
    // is still up; if the controls hid first, the request was already dropped.
    LaunchedEffect(pendingUpNext, upNextHasContent, overlayState.mode) {
        if (pendingUpNext && upNextHasContent && overlayState.mode == TvOverlayMode.TRANSPORT) {
            pendingUpNext = false
            upNextShown = true
        }
    }
    LaunchedEffect(video.id) {
        upNextShown = false
        pendingUpNext = false
        viewModel.setTvUpNextProtectedHeadCount(Int.MAX_VALUE)
    }
    // When the sponsor skip button leaves while it held focus, focus returns to the
    // transport (or the player itself) instead of dropping out of the screen.
    val sponsorSkipActive =
        findActiveManualSponsorSegment(
            sponsorSegments = sponsorSegments,
            currentPositionMs = sponsorBlockPositionMs,
            skippedUuids = emptySet(),
            categoryActions = manager.sbCategoryActions,
            playbackEnded = playerState.hasEnded,
        ) != null
    LaunchedEffect(sponsorSkipActive) {
        if (!sponsorSkipActive && sponsorSkipFocused) {
            sponsorSkipFocused = false
            when (overlayController.state.value.mode) {
                TvOverlayMode.TRANSPORT -> playPauseFocusRequester.requestFocus()
                TvOverlayMode.HIDDEN, TvOverlayMode.SEEK -> rootFocusRequester.requestFocus()
                TvOverlayMode.PANEL -> Unit
            }
        }
    }
    LaunchedEffect(autoplayCountdown.isActive) {
        if (autoplayCountdown.isActive) countdownFocusRequester.requestFocus()
    }

    BackHandler {
        when {
            scrubController.current.isScrubbing -> {
                scrubController.cancel()
                scrubUiState = scrubController.current
            }

            overlayController.state.value.mode == TvOverlayMode.PANEL -> {
                backFromSheet()
            }

            // Back from Up Next closes only the rail and returns focus to the transport;
            // the video keeps playing and a second Back hides the controls as before.
            upNextShown -> {
                upNextShown = false
                pendingUpNext = false
                overlayController.onUserInteraction()
                playPauseFocusRequester.requestFocus()
            }

            !overlayController.onBack() -> {
                if (onMinimize != null) onMinimize() else onClose()
            }
        }
    }

    BoxWithConstraints(
        modifier =
            modifier
                .fillMaxSize()
                // Pure black edge to edge: the letterbox around the video is black in
                // every resize mode, never the theme colour.
                .background(Color.Black)
                .onPreviewKeyEvent { event ->
                    input.onKey(event.type, event.nativeKeyEvent.keyCode, event.nativeKeyEvent.repeatCount)
                },
    ) {
        // The invisible focus sink the D-pad rests on while the controls are hidden, so
        // playback keys reach the root preview above. It is a sibling of the controls,
        // never their ancestor, and it leaves the focus ring entirely while the
        // transport or a panel is up: directional search from a ring edge used to land
        // on this full-screen node and strand the remote on nothing visible.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .focusRequester(rootFocusRequester)
                    .focusProperties {
                        canFocus =
                            overlayState.mode == TvOverlayMode.HIDDEN || overlayState.mode == TvOverlayMode.SEEK
                    }.focusable(),
        )
        // The video frame is computed from the resize mode and the decoded aspect ratio, and
        // laid out at exactly that size: fillMaxSize(fraction) can only shrink to the screen —
        // its fraction is clamped to 0..1 — so the old 2x frame never grew past it, and the
        // PlayerView's own zoom is bypassed (the surface stays Fit on TV), so the picture
        // follows the mode on every surface type instead of only on a TextureView. The frame
        // is centred, and the clipped screen shows its middle, which is the crop. Captions
        // sit inside the frame, so they track the picture in every mode.
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clipToBounds(),
        ) {
            val frame =
                tvResizeFrame(
                    screenState.resizeMode,
                    videoAspectRatio,
                    constraints.maxWidth,
                    constraints.maxHeight,
                )
            Box(
                modifier =
                    Modifier
                        .align(Alignment.Center)
                        .layout { measurable, _ ->
                            val placeable = measurable.measure(Constraints.fixed(frame.width, frame.height))
                            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                        },
            ) {
                VideoPlayerSurface(
                    video = video,
                    resizeMode = screenState.resizeMode,
                    onVideoAspectRatioChanged = { videoAspectRatio = it },
                    modifier = Modifier.fillMaxSize(),
                    ambientMode = prefs.ambientModeEnabled,
                )
                Media3SubtitleOverlay(
                    enabled = playerState.selectedSubtitleUrl != null,
                    isAutoGenerated =
                        playerState.availableSubtitles
                            .firstOrNull { it.url == playerState.selectedSubtitleUrl }
                            ?.isAutoGenerated == true,
                    style = prefs.savedSubtitleStyle,
                    resizeMode = screenState.resizeMode,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // The HDR badge in the video's top-left corner, under the controls layer: the TV
        // controls are bottom-anchored, so the corner stays free even while they show. No click
        // handling and no focus, so it never steals D-pad focus from the transport.
        HdrBadge(
            state = playerState.hdrBadgeState,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        start = LocalTvDimens.current.overscanHorizontal,
                        top = LocalTvDimens.current.overscanVertical,
                    ),
        )

        // The title moves out of the bottom controls to the top-left, over the top scrim, below
        // the HDR badge so the two never overlap. The channel and subscribe buttons sit under it,
        // as on the official TV player. Non-clickable text, and shown only with the controls, so
        // a clean frame stays clean when they hide. While Up Next is open it steps aside: the
        // rail needs that height on a short screen, and the capped rail plus the title would not
        // both fit (see tvPlayerTitleVisible).
        val titleLayout = tvPlayerTitleLayout(maxHeight, uiState.chapters.isNotEmpty())
        if (tvPlayerTitleVisible(overlayState.mode, upNextShown) && titleLayout != TvTitleLayout.HIDDEN) {
            Column(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .playerEdgeScrim(ScrimEdge.Top, PlayerScrimEdgeGradient)
                        .padding(
                            start = LocalTvDimens.current.overscanHorizontal,
                            end = LocalTvDimens.current.overscanHorizontal,
                            top = LocalTvDimens.current.overscanVertical + TvTitleBadgeClearance,
                            bottom = 12.dp,
                        ),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // DeArrow and original titles apply in the TV player as on cards and the
                // phone player; both are opt-in settings.
                val cardPreferences = LocalVideoCardPreferences.current
                val deArrowTitle =
                    rememberDeArrowResult(video, cardPreferences.deArrowEnabled, useRandomFrame = false)?.title
                val originalTitle =
                    rememberKnownOriginalTitle(video.id, cardPreferences.originalTitlesEnabled)
                Text(
                    text = deArrowTitle ?: originalTitle ?: video.title,
                    style =
                        if (titleLayout == TvTitleLayout.COMPACT) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                    color = PlayerScrimContent,
                    maxLines = if (titleLayout == TvTitleLayout.COMPACT) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // On a short screen the meta line and channel row step aside with the
                // second title line, so the block never climbs over the bottom bar.
                if (titleLayout == TvTitleLayout.FULL) {
                    Text(
                        text =
                            if (playerState.isLive) {
                                listOf(video.channelName, stringResource(R.string.status_live))
                                    .filter(String::isNotBlank)
                                    .joinToString(" • ")
                            } else {
                                videoMetadataLine(video = video, isUpcoming = uiState.isUpcoming, includeChannel = true)
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = PlayerScrimContentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (video.channelId.isNotBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            TvPlayerChannelButton(
                                video = video,
                                onClick = { onOpenChannel(video.channelId) },
                                onFocusChanged = { titleRowFocused = it },
                                focusRequester = channelFocusRequester,
                                downFocusRequester =
                                    if (playerState.isLive) playPauseFocusRequester else seekBarFocusRequester,
                            )
                            TvPlayerTextButton(
                                onFocusChanged = { titleRowFocused = it },
                                text =
                                    stringResource(
                                        if (uiState.isSubscribed) R.string.subscribed else R.string.subscribe,
                                    ),
                                onClick = ::toggleSubscription,
                                downFocusRequester =
                                    if (playerState.isLive) playPauseFocusRequester else seekBarFocusRequester,
                            )
                        }
                    }
                }
            }
        }

        TvPlayerControls(
            visible = overlayState.mode == TvOverlayMode.TRANSPORT || overlayState.mode == TvOverlayMode.SEEK,
            seekOnly = overlayState.mode == TvOverlayMode.SEEK,
            isPlaying = playerState.isPlaying,
            isBuffering = playerState.isBuffering,
            isLive = playerState.isLive,
            subtitlesAvailable = playerState.availableSubtitles.isNotEmpty(),
            subtitlesOn = playerState.selectedSubtitleUrl != null,
            positionMs = positionMs,
            durationMs = durationMs,
            scrubTargetMs = scrubUiState.takeIf { it.isScrubbing }?.targetMs,
            bufferedFraction = playerState.bufferedPercentage,
            chapters = uiState.chapters,
            sponsorSegments = sponsorSegments,
            sponsorColors = sponsorColors,
            playActions =
                PlayerControlActions(
                    onPlayPause = { perform(TvPlayerAction.TOGGLE_PLAYBACK, 0) },
                    onPrevious = { perform(TvPlayerAction.PREVIOUS, 0) },
                    onNext = { perform(TvPlayerAction.NEXT, 0) },
                    onStepFrame = manager::stepFrame,
                ),
            utilityActions =
                TvPlayerUtilityActions(
                    onCaptions = { perform(TvPlayerAction.TOGGLE_CAPTIONS, 0) },
                    onSave = { showSave = true },
                    onComments = { openSheet(PlayerSheet.Comments(fullscreen = true)) },
                    onLiveChat = { openSheet(PlayerSheet.LiveChat(fullscreen = true)) },
                    onInfo = { openSheet(PlayerSheet.Description) },
                    onSettings = { openSheet(PlayerSheet.Settings()) },
                    onMore = { openSheet(PlayerSheet.More) },
                    onDownload = { openSheet(PlayerSheet.Download) },
                    onLike = {
                        if (!YouTube.isSignedIn()) {
                            showSignIn = true
                        } else if (uiState.likeState == "LIKED") {
                            viewModel.removeLikeState(video.id)
                        } else {
                            viewModel.likeVideo(video.id, video.title, video.thumbnailUrl, video.channelName)
                        }
                    },
                    onDislike = {
                        if (!YouTube.isSignedIn()) {
                            showSignIn = true
                        } else if (uiState.likeState == "DISLIKED") {
                            viewModel.removeLikeState(video.id)
                        } else {
                            viewModel.dislikeVideo(video.id)
                        }
                    },
                    isLiked = uiState.likeState == "LIKED",
                    isDisliked = uiState.likeState == "DISLIKED",
                    onResize = screenState::cycleResizeModeTv,
                    resizeMode = screenState.resizeMode,
                ),
            seekBarFocusRequester = seekBarFocusRequester,
            playPauseFocusRequester = playPauseFocusRequester,
            channelFocusRequester = channelFocusRequester,
            channelLinked = video.channelId.isNotBlank() && titleLayout == TvTitleLayout.FULL,
            onSeekBarFocusChanged = { seekBarFocused = it },
            upNextShown = upNextShown,
            upNextScrollState = upNextScrollState,
            screenHeight = maxHeight,
            upNext = { railMaxHeight ->
                TvUpNextRail(
                    queue = queueVideos,
                    currentQueueIndex = currentQueueIndex,
                    relatedVideos = uiState.relatedVideos,
                    onVideoClick = ::playFromPlayer,
                    firstItemFocusRequester = upNextFocusRequester,
                    onLoadMoreRelated = viewModel::loadMoreRelatedTv,
                    relatedListState = upNextRelatedListState,
                    queueListState = upNextQueueListState,
                    focusedVideoId = upNextFocusedVideoId,
                    onFocusedVideoChanged = { upNextFocusedVideoId = it },
                    onRelatedAnchorChanged = viewModel::setTvUpNextProtectedHeadCount,
                    railMaxHeight = railMaxHeight,
                )
            },
            likeCountText = likeCountText,
            isAtLiveEdge = playerState.isAtLiveEdge,
            onGoLive = { manager.seekToLiveEdge(resetSpeed = true) },
            showFrameStep =
                overlayPreferences.frameStepButtonsEnabled && !playerState.isPlaying &&
                    !playerState.isLive && !playerState.hasEnded && screenState.duration > 0L,
            onStepFrame = manager::stepFrame,
        )

        SponsorBlockSkipButton(
            sponsorSegments = sponsorSegments,
            currentPositionMs = sponsorBlockPositionMs,
            categoryActions = manager.sbCategoryActions,
            controlsVisible = overlayState.mode != TvOverlayMode.HIDDEN,
            playbackEnded = playerState.hasEnded,
            onSkipClick = manager::skipToSegmentEnd,
            // Reachable in every overlay mode except a panel: with the controls hidden
            // it takes focus itself, and the root preview yields Center to it.
            autoFocusOnDpad = overlayState.mode != TvOverlayMode.PANEL,
            onFocusChanged = { sponsorSkipFocused = it },
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(LocalTvDimens.current.overscanHorizontal),
        )

        TvPlayerZoomIndicator(screenState)

        TvPlayerSheets(
            video = video,
            screenState = screenState,
            playerState = playerState,
            uiState = uiState,
            viewModel = viewModel,
            prefs = prefs,
            commentsUiState = commentsUiState,
            onNavigateToChannel = onOpenChannel,
            onOpenSheet = ::openNestedSheet,
            onClose = ::closeSheet,
            // The prompt is only for a signed-out viewer: a signed-in session
            // without create params must not be told to sign in again.
            onRequireSignIn = if (!YouTube.isSignedIn()) ({ showSignIn = true }) else null,
            onBackgroundPlay = onMinimize,
            isSubscribed = uiState.isSubscribed,
            onToggleSubscription = ::toggleSubscription,
        )

        // A focus group, not a plain box: requesting focus lands on the countdown's
        // Play now button, and the D-pad walks its actions from there.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .focusRequester(countdownFocusRequester)
                    .focusGroup(),
        ) {
            AutoplayCountdownOverlay(initialFocusRequester = countdownFocusRequester)
        }

        // A video that is playing never waits: isPlaying is true only in
        // STATE_READY, so a spinner over it is always a stale flag, not a
        // stall. A genuine stall has isPlaying=false and still shows it.
        // The seek bar alone shows it too, while a seek rebuffers.
        if (uiState.isUpcoming) {
            UpcomingVideoOverlay(
                title = video.title,
                releaseTimeMs = uiState.upcomingReleaseTimeMs,
                isReminderSet = uiState.isUpcomingReminderSet,
                onToggleReminder = viewModel::toggleUpcomingReminder,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        TvPlayerStatus(
            loading =
                (overlayState.mode == TvOverlayMode.HIDDEN || overlayState.mode == TvOverlayMode.SEEK) && !playerState.isPlaying &&
                    (uiState.isLoading || playerState.isBuffering),
            error =
                if (uiState.isUpcoming) {
                    null
                } else {
                    uiState.error?.let { error -> uiState.errorHint?.let { hint -> "$error\n$hint" } ?: error }
                },
            onRetry = viewModel::retryLoadVideo,
            onResetSession = if (uiState.errorOffersSessionReset) ({ viewModel.resetSessionAndRetry() }) else null,
            modifier = Modifier.align(Alignment.Center),
        )
    }

    if (showSave) {
        SaveVideoSheet(video = video, onDismiss = { showSave = false })
    }
    if (showSignIn) {
        io.github.shivytyahoo.glidetube.ui.tv.components
            .TvSignInDialog(onDismiss = { showSignIn = false })
    }
}

/** A labelled tonal button in the top title block, such as Subscribe. */
@Composable
private fun TvPlayerTextButton(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    onFocusChanged: (Boolean) -> Unit = {},
    /** Down from the title block lands on the seek bar, never skipping past it. */
    downFocusRequester: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        interactionSource = interactionSource,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier =
            Modifier
                .onFocusChanged { onFocusChanged(it.isFocused) }
                .then(
                    downFocusRequester?.let { target ->
                        Modifier.focusProperties {
                            down = target
                            // The title row's right edge clamps instead of escaping.
                            right = FocusRequester.Cancel
                        }
                    } ?: Modifier,
                ).focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                modifier = Modifier.size(20.dp).padding(end = 8.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvPlayerChannelButton(
    video: Video,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit = {},
    /** Down from the title block lands on the seek bar, never skipping past it. */
    downFocusRequester: FocusRequester? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        interactionSource = interactionSource,
        contentPadding = ChannelButtonPadding,
        modifier =
            Modifier
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChanged(it.isFocused) }
                .then(
                    downFocusRequester?.let { target ->
                        Modifier.focusProperties {
                            down = target
                            // The title row's left edge clamps instead of escaping.
                            left = FocusRequester.Cancel
                        }
                    } ?: Modifier,
                ).focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
    ) {
        ChannelAvatarImage(
            url = video.channelThumbnailUrl,
            contentDescription = null,
            modifier =
                Modifier
                    .size(AvatarSize)
                    .clip(CircleShape),
        )
        Text(
            text = video.channelName,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).widthIn(max = ChannelNameMaxWidth),
        )
    }
}
