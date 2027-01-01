package io.github.shivytyahoo.glidetube.ui.tv

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.compose.rememberNavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.account.warmAccountSubscriptions
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.music.model.toMusicTrack
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.player.EnhancedMusicPlayerManager
import io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.player.preview.FeedPreviewController
import io.github.shivytyahoo.glidetube.ui.YouGlideTubeLaunchIntro
import io.github.shivytyahoo.glidetube.ui.components.equalizer.LocalEqualizerState
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.LocalMediaNavigator
import io.github.shivytyahoo.glidetube.ui.components.music.common.ProvideMusicPlaybackState
import io.github.shivytyahoo.glidetube.ui.components.music.sheet.LocalMusicMenus
import io.github.shivytyahoo.glidetube.ui.components.music.sheet.MusicMenuSheets
import io.github.shivytyahoo.glidetube.ui.components.music.sheet.rememberMusicMenus
import io.github.shivytyahoo.glidetube.ui.components.shared.DpadTextEntryRequest
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalBatterySaver
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadTextEntry
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalFlowSheetPresenter
import io.github.shivytyahoo.glidetube.ui.isMix
import io.github.shivytyahoo.glidetube.ui.screens.equalizer.EqualizerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeViewModel
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.playlists.LinkedPlaylistViewModel
import io.github.shivytyahoo.glidetube.ui.screens.search.SearchViewModel
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsViewModel
import io.github.shivytyahoo.glidetube.ui.screens.update.UPDATE_ROUTE
import io.github.shivytyahoo.glidetube.ui.screens.update.UpdateLaunchEffect
import io.github.shivytyahoo.glidetube.ui.screens.widgets.WidgetPlaybackViewModel
import io.github.shivytyahoo.glidetube.ui.theme.FestivalBackground
import io.github.shivytyahoo.glidetube.ui.theme.FestivalBackgroundLayer
import io.github.shivytyahoo.glidetube.ui.theme.MorpheCirclesBackground
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSheetPresenter
import io.github.shivytyahoo.glidetube.ui.tv.music.TvMusicNowPlaying
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TV_NOTIFICATIONS_ROUTE
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TvMediaNavigator
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TvPendingAction
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TvRoutes
import io.github.shivytyahoo.glidetube.ui.tv.navigation.translateTvPendingRoute
import io.github.shivytyahoo.glidetube.ui.tv.player.TvCommentComposer
import io.github.shivytyahoo.glidetube.ui.tv.player.TvPlayerScreen
import io.github.shivytyahoo.glidetube.ui.tv.player.TvVideoMiniBar
import io.github.shivytyahoo.glidetube.ui.tv.theme.GlideTvTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun GlideTvApp(
    deeplinkVideoId: String? = null,
    isShort: Boolean = false,
    onDeeplinkConsumed: () -> Unit = {},
    openMusicPlayerRequest: Int = 0,
    pendingRoute: String? = null,
    onPendingRouteConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val homeViewModel: HomeViewModel = hiltViewModel(activity)
    val playerViewModel: VideoPlayerViewModel = hiltViewModel(activity)
    val subscriptionsViewModel: SubscriptionsViewModel = hiltViewModel(activity)
    val searchViewModel: SearchViewModel = hiltViewModel(activity)
    val musicViewModel: MusicViewModel = hiltViewModel(activity)
    val musicPlayerViewModel: MusicPlayerViewModel = hiltViewModel(activity)
    val shellViewModel: TvShellViewModel = hiltViewModel(activity)
    val equalizerViewModel: EqualizerViewModel = hiltViewModel(activity)
    val linkedPlaylistViewModel: LinkedPlaylistViewModel = hiltViewModel(activity)
    val widgetPlaybackViewModel: WidgetPlaybackViewModel = hiltViewModel(activity)
    val scope = rememberCoroutineScope()
    val navigation by shellViewModel.navigation.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val preferences = remember { PlayerPreferences(context) }
    val animatedBackground by preferences.animatedBackground.collectAsStateWithLifecycle(initialValue = "none")
    val shortsContentEnabled by preferences.shortsContentEnabled.collectAsStateWithLifecycle(initialValue = true)
    val disableShortsPlayer by preferences.effectiveDisableShortsPlayer.collectAsStateWithLifecycle(initialValue = false)
    val disableShortsPlayerNow by rememberUpdatedState(disableShortsPlayer)
    // The glass blur's source: the frozen background layers only, never the scrolling
    // feed — the blur then renders once over static content instead of re-blurring
    // every scroll frame on weak TV chips.
    // A low-RAM TV gets no blur either: the per-frame full-screen blur costs frames
    // the feed needs, and the surfaces underneath are opaque already.
    val backgroundHaze = rememberHazeState()
    // Either signal drops the blur: a weak chip with a big heap and a low-RAM
    // (memory-class) TV with a decent chip both jank under a full-screen blur.
    val isLowRamTv = remember(context) { TvMemoryPolicy.isLowRamTv(context) || TvMemoryPolicy.isWeakTv(context) }
    val hazeEnabled = TvMemoryPolicy.hazeEnabled(isLowRamTv)
    val hazeState: HazeState? = if (hazeEnabled) backgroundHaze else null
    val onboardingDone by preferences.onboardingDone.collectAsStateWithLifecycle(initialValue = null)
    val needsOnboarding = onboardingDone?.not()
    // Refresh subscriptions on startup, as the phone does: warm the account feed once
    // when the setting is on, so the Subscriptions tab is fresh when first opened.
    val refreshSubscriptionsOnStartup by preferences.subscriptionRefreshOnStartup
        .collectAsStateWithLifecycle(initialValue = false)
    LaunchedEffect(refreshSubscriptionsOnStartup) {
        if (refreshSubscriptionsOnStartup) {
            warmAccountSubscriptions(context.applicationContext)
        }
    }
    val activeVideo by GlobalPlayerState.currentVideo.collectAsStateWithLifecycle()
    val activeMusicTrack by EnhancedMusicPlayerManager.currentTrack.collectAsStateWithLifecycle()
    val musicPlayerState by EnhancedMusicPlayerManager.playerState.collectAsStateWithLifecycle()
    var musicExpanded by rememberSaveable { mutableStateOf(false) }
    // Back from the player (or Background play) shrinks the video to the mini bar over
    // the shell instead of closing it; playback itself never stops.
    var videoMinimized by rememberSaveable { mutableStateOf(false) }
    val videoPlayerState by EnhancedPlayerManager.getInstance().playerState.collectAsStateWithLifecycle()
    var textEntryRequest by remember { mutableStateOf<DpadTextEntryRequest?>(null) }

    // The manager restores the last session's track (paused) at startup. Only
    // surface the mini player once something has actually played this session.
    var musicSessionActive by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(musicPlayerState.isPlaying) {
        if (musicPlayerState.isPlaying) {
            musicSessionActive = true
            // One player at a time, as on the phone: a song starting pauses any video
            // (including the minimized mini bar) instead of fighting it for audio focus.
            EnhancedPlayerManager.getInstance().pause()
        }
    }

    // Playback is edge-to-edge black: the system bars hide while a video plays, so no
    // theme-coloured strip can show above or below the picture on TVs that inset the
    // window for them. Browsing gets the bars back.
    LaunchedEffect(activeVideo != null, videoMinimized) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (activeVideo != null && !videoMinimized) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun play(video: Video) {
        videoMinimized = false
        // Carry a feed preview's position into the player, as the phone does: read it
        // before playVideo stops the preview.
        val previewMs = FeedPreviewController.positionIfPreviewing(video.id).takeIf { it > 1_000L }
        EnhancedMusicPlayerManager.pause()
        GlobalPlayerState.setCurrentVideo(video)
        playerViewModel.playVideo(video, startPositionMs = previewMs)
    }

    fun playPlaylist(
        videos: List<Video>,
        startIndex: Int,
        title: String,
        shuffle: Boolean,
    ) {
        val start = videos.getOrNull(startIndex) ?: return
        EnhancedMusicPlayerManager.pause()
        GlobalPlayerState.setCurrentVideo(start)
        playerViewModel.playPlaylist(videos, startIndex, title, shuffle)
    }

    // Metadata is resolved by playVideo -> loadVideoInfo; the stub only seeds the id.
    fun playById(
        videoId: String,
        short: Boolean = false,
    ) = play(
        Video(
            id = videoId,
            title = "",
            channelName = "",
            channelId = "",
            thumbnailUrl = "",
            duration = 0,
            viewCount = 0L,
            uploadDate = "",
            isShort = short,
        ),
    )

    fun closePlayer() {
        videoMinimized = false
        playerViewModel.clearVideo()
        GlobalPlayerState.setCurrentVideo(null)
    }

    // A page asked for before the shell's NavHost has set its graph, as from a player a link opened.
    var pendingRoute by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        navController.currentBackStackEntryFlow.first { it != null }
        navController.navigate(route)
        pendingRoute = null
    }

    // A tapped reel (or a short link) opens the Shorts player unless the viewer turned
    // that player off, in which case it plays in the normal player like on the phone.
    fun openShort(videoId: String) {
        if (disableShortsPlayerNow) {
            playById(videoId, short = true)
        } else {
            pendingRoute = TvRoutes.shorts(ShortsQueueSource.SeededFeed(videoId))
        }
    }
    val mediaNavigator =
        remember(navController) {
            TvMediaNavigator(
                navController = navController,
                beforeNavigate = {
                    musicExpanded = false
                    videoMinimized = false
                    if (GlobalPlayerState.currentVideo.value != null) closePlayer()
                },
                playVideo = { playById(it) },
                openShort = { openShort(it) },
                navigateWhenReady = { pendingRoute = it },
            )
        }

    LaunchedEffect(deeplinkVideoId) {
        val videoId = deeplinkVideoId ?: return@LaunchedEffect
        if (isShort) openShort(videoId) else playById(videoId)
        onDeeplinkConsumed()
    }

    // A widget/notification asked for the music player: expand it once a track exists,
    // closing any video first, exactly as the phone shell answers the same request.
    var handledMusicPlayerRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(openMusicPlayerRequest, activeMusicTrack?.videoId) {
        if (openMusicPlayerRequest > handledMusicPlayerRequest && activeMusicTrack != null) {
            handledMusicPlayerRequest = openMusicPlayerRequest
            if (GlobalPlayerState.currentVideo.value != null) closePlayer()
            musicSessionActive = true
            musicExpanded = true
        }
    }

    // Phone-shaped pending routes (widget taps, shared links, update/notification
    // routes) used to be dropped on TV because they were never passed here. Translate
    // each one to a TV page or playback action and consume it exactly once.
    LaunchedEffect(pendingRoute) {
        val route = pendingRoute ?: return@LaunchedEffect
        when (val action = translateTvPendingRoute(route)) {
            is TvPendingAction.Navigate -> {
                musicExpanded = false
                if (GlobalPlayerState.currentVideo.value != null) closePlayer()
                navController.currentBackStackEntryFlow.first { it != null }
                if (navController.currentBackStackEntry?.destination?.route != action.route) {
                    navController.navigate(action.route)
                }
            }

            is TvPendingAction.PlayMusic -> {
                if (GlobalPlayerState.currentVideo.value != null) closePlayer()
                musicSessionActive = true
                musicExpanded = true
                scope.launch {
                    val queue =
                        action.playlistId?.takeUnless(::isMix)?.let {
                            linkedPlaylistViewModel.musicQueue(action.videoId, it)
                        }
                    if (queue != null) {
                        val startTrack = queue.items.getOrNull(queue.startIndex)
                        if (startTrack != null) {
                            musicPlayerViewModel.loadAndPlayTrack(startTrack, queue.items)
                        } else {
                            musicPlayerViewModel.playFromLink(action.videoId)
                        }
                    } else {
                        musicPlayerViewModel.playFromLink(action.videoId)
                    }
                }
            }

            is TvPendingAction.PlayLinkedPlaylist -> {
                musicExpanded = false
                scope.launch {
                    val queue = linkedPlaylistViewModel.videoQueue(action.playlistId, action.videoId)
                    if (queue != null) {
                        playPlaylist(queue.items, queue.startIndex, queue.title.orEmpty(), shuffle = false)
                    } else {
                        playById(action.videoId)
                    }
                }
            }

            is TvPendingAction.PlayWidgetPlaylist -> {
                scope.launch {
                    val (playlist, videos) = widgetPlaybackViewModel.playlist(action.playlistId)
                    if (playlist != null && videos.isNotEmpty()) {
                        val start = videos.indexOfFirst { it.id == action.startVideoId }.coerceAtLeast(0)
                        val music = if (action.startVideoId != null) videos[start].isMusic else playlist.isMusic
                        if (music) {
                            if (GlobalPlayerState.currentVideo.value != null) closePlayer()
                            val tracks =
                                videos
                                    .filter { it.isMusic }
                                    .map { it.toMusicTrack() }
                                    .let { if (action.shuffle) it.shuffled() else it }
                            val first =
                                if (action.startVideoId != null) {
                                    videos[start].toMusicTrack()
                                } else {
                                    tracks.firstOrNull() ?: return@launch
                                }
                            musicSessionActive = true
                            musicExpanded = true
                            musicPlayerViewModel.loadAndPlayTrack(first, tracks, playlist.name)
                        } else {
                            musicExpanded = false
                            playPlaylist(videos, start, playlist.name, action.shuffle)
                        }
                    }
                }
            }

            TvPendingAction.ShuffleOnRepeat -> {
                if (GlobalPlayerState.currentVideo.value != null) closePlayer()
                musicSessionActive = true
                musicExpanded = true
                scope.launch {
                    musicPlayerViewModel.shuffleOnRepeat(
                        context.getString(R.string.widget_on_repeat),
                    )
                }
            }

            TvPendingAction.Drop -> {
                Unit
            }
        }
        onPendingRouteConsumed()
    }

    // A notification tap's post request: open the channel's Community tab on that post's comments.
    val pendingPostComments by GlobalPlayerState.pendingPostComments.collectAsStateWithLifecycle()
    LaunchedEffect(pendingPostComments) {
        val pending = pendingPostComments ?: return@LaunchedEffect
        navController.currentBackStackEntryFlow.first { it != null }
        navController.navigate(TvRoutes.channelWithPost(pending.channelId, pending.postId, pending.targetCommentId))
        GlobalPlayerState.consumePendingPostComments()
    }

    // A summary notification's request to open the in-app Notifications section.
    val openNotificationsRequest by GlobalPlayerState.openNotificationsRequest.collectAsStateWithLifecycle()
    var lastOpenNotificationsRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(openNotificationsRequest) {
        if (openNotificationsRequest == lastOpenNotificationsRequest) return@LaunchedEffect
        lastOpenNotificationsRequest = openNotificationsRequest
        navController.currentBackStackEntryFlow.first { it != null }
        navController.navigate(TV_NOTIFICATIONS_ROUTE)
    }

    val musicMenus = rememberMusicMenus()

    GlideTvTheme {
        CompositionLocalProvider(
            LocalMediaNavigator provides mediaNavigator,
            LocalFlowSheetPresenter provides TvSheetPresenter,
            LocalMusicMenus provides musicMenus,
            // Battery saver is a mobile setting: TV never trims effects on it, so the
            // subtree always sees it off, even when the stored preference is still on.
            LocalBatterySaver provides false,
            LocalEqualizerState provides equalizerViewModel.state,
            LocalDpadTextEntry provides { request -> textEntryRequest = request },
        ) {
            // The launch update prompt and What's New, as on the phone: TV never ran
            // them, so a TV install was never told an update existed.
            UpdateLaunchEffect(
                needsOnboarding = needsOnboarding,
                onOpenUpdate = {
                    musicExpanded = false
                    if (GlobalPlayerState.currentVideo.value != null) closePlayer()
                    scope.launch {
                        navController.currentBackStackEntryFlow.first { it != null }
                        navController.navigate(UPDATE_ROUTE)
                    }
                },
            )
            ProvideMusicPlaybackState(surfacesVisible = !musicExpanded && activeVideo == null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    // Pure black behind the player: letterbox and pillarbox areas must
                    // never show the theme colour around the video.
                    color = if (activeVideo != null && !videoMinimized) Color.Black else MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ) {
                    val video = activeVideo
                    val visibleMusicTrack = activeMusicTrack.takeIf { musicSessionActive }
                    // The TV screens draw no background of their own, so the root layers
                    // show through on every tab. On TV they stay frozen: the circles and
                    // festival layers redraw a full screen every frame while they drift,
                    // which starves the feed of frame budget on weak TV chips. Frozen keeps
                    // the look — a static mid-drift pose — and costs zero frames. They are
                    // also the glass blur's source, marked here with the rail as a sibling
                    // — never inside the source, where it would blur itself.
                    if (activeVideo == null || videoMinimized) {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .then(if (hazeEnabled) Modifier.hazeSource(backgroundHaze) else Modifier),
                        ) {
                            MorpheCirclesBackground(
                                modifier = Modifier.fillMaxSize(),
                                animated = false,
                            )
                            FestivalBackgroundLayer(
                                background = FestivalBackground.byId(animatedBackground),
                                modifier = Modifier.fillMaxSize(),
                                animated = false,
                            )
                        }
                    }
                    if (video != null && videoMinimized) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                val tvNavigation = navigation
                                val onboarding = needsOnboarding
                                if (tvNavigation != null && onboarding != null) {
                                    TvShell(
                                        navigation = tvNavigation,
                                        needsOnboarding = onboarding,
                                        navController = navController,
                                        homeViewModel = homeViewModel,
                                        musicViewModel = musicViewModel,
                                        musicPlayerViewModel = musicPlayerViewModel,
                                        subscriptionsViewModel = subscriptionsViewModel,
                                        searchViewModel = searchViewModel,
                                        onPlayVideo = ::play,
                                        onPlayPlaylist = ::playPlaylist,
                                        onPlayVideoId = { playById(it) },
                                        shortsContentEnabled = shortsContentEnabled,
                                        disableShortsPlayer = disableShortsPlayer,
                                        activeMusicTrack = visibleMusicTrack,
                                        onExpandMusic = { musicExpanded = true },
                                        onDismissMusic = {
                                            musicExpanded = false
                                            musicSessionActive = false
                                            EnhancedMusicPlayerManager.clearCurrentTrack()
                                        },
                                        hazeState = hazeState,
                                    )
                                }
                            }
                            TvVideoMiniBar(
                                video = video,
                                isPlaying = videoPlayerState.isPlaying,
                                onTogglePlay = {
                                    val manager = EnhancedPlayerManager.getInstance()
                                    if (manager.playerState.value.isPlaying) manager.pause() else manager.play()
                                },
                                onExpand = {
                                    videoMinimized = false
                                    playerViewModel.showVideoPlayer()
                                },
                                onClose = ::closePlayer,
                            )
                        }
                    } else if (video == null && musicExpanded && visibleMusicTrack != null) {
                        TvMusicNowPlaying(
                            track = visibleMusicTrack,
                            onCollapse = { musicExpanded = false },
                        )
                    } else if (video == null) {
                        val tvNavigation = navigation ?: return@Surface
                        val onboarding = needsOnboarding ?: return@Surface
                        TvShell(
                            navigation = tvNavigation,
                            needsOnboarding = onboarding,
                            navController = navController,
                            homeViewModel = homeViewModel,
                            musicViewModel = musicViewModel,
                            musicPlayerViewModel = musicPlayerViewModel,
                            subscriptionsViewModel = subscriptionsViewModel,
                            searchViewModel = searchViewModel,
                            onPlayVideo = ::play,
                            onPlayPlaylist = ::playPlaylist,
                            onPlayVideoId = { playById(it) },
                            shortsContentEnabled = shortsContentEnabled,
                            disableShortsPlayer = disableShortsPlayer,
                            activeMusicTrack = visibleMusicTrack,
                            onExpandMusic = { musicExpanded = true },
                            onDismissMusic = {
                                musicExpanded = false
                                musicSessionActive = false
                                EnhancedMusicPlayerManager.clearCurrentTrack()
                            },
                            hazeState = hazeState,
                        )
                    } else {
                        TvPlayerScreen(
                            video = video,
                            viewModel = playerViewModel,
                            onClose = ::closePlayer,
                            onOpenChannel = mediaNavigator::openChannel,
                            onMinimize = { videoMinimized = true },
                        )
                    }
                    YouGlideTubeLaunchIntro()
                }
            }
            MusicMenuSheets(musicMenus)
            // The letter keyboard behind every D-pad text field (create playlist,
            // download rename/clip times, segment submit): Back cancels, submit
            // hands the typed text back exactly once.
            textEntryRequest?.let { request ->
                BackHandler { textEntryRequest = null }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    TvCommentComposer(
                        onPost = { text, onResult ->
                            request.onSubmit(text)
                            onResult(true)
                        },
                        onCancel = { textEntryRequest = null },
                        onPosted = { textEntryRequest = null },
                        submitLabel =
                            request.submitLabel
                                ?: stringResource(
                                    R.string.save,
                                ),
                        titleText = request.title,
                        initialText = request.initialText,
                        placeholderText = request.title,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
