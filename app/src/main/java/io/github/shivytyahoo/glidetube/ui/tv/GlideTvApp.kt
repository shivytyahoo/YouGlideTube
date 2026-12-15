package io.github.shivytyahoo.glidetube.ui.tv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.EnhancedMusicPlayerManager
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.ui.YouGlideTubeLaunchIntro
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.LocalMediaNavigator
import io.github.shivytyahoo.glidetube.ui.components.music.common.ProvideMusicPlaybackState
import io.github.shivytyahoo.glidetube.ui.components.music.sheet.LocalMusicMenus
import io.github.shivytyahoo.glidetube.ui.components.music.sheet.MusicMenuSheets
import io.github.shivytyahoo.glidetube.ui.components.music.sheet.rememberMusicMenus
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalBatterySaver
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalFlowSheetPresenter
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeViewModel
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.search.SearchViewModel
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsViewModel
import io.github.shivytyahoo.glidetube.ui.theme.FestivalBackground
import io.github.shivytyahoo.glidetube.ui.theme.FestivalBackgroundLayer
import io.github.shivytyahoo.glidetube.ui.theme.MorpheCirclesBackground
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSheetPresenter
import io.github.shivytyahoo.glidetube.ui.tv.music.TvMusicNowPlaying
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TV_NOTIFICATIONS_ROUTE
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TvMediaNavigator
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TvRoutes
import io.github.shivytyahoo.glidetube.ui.tv.player.TvPlayerScreen
import io.github.shivytyahoo.glidetube.ui.tv.theme.GlideTvTheme
import kotlinx.coroutines.flow.first

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun GlideTvApp(
    deeplinkVideoId: String? = null,
    isShort: Boolean = false,
    onDeeplinkConsumed: () -> Unit = {},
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
    val navigation by shellViewModel.navigation.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val preferences = remember { PlayerPreferences(context) }
    val animatedBackground by preferences.animatedBackground.collectAsStateWithLifecycle(initialValue = "none")
    // The glass blur's source: the frozen background layers only, never the scrolling
    // feed — the blur then renders once over static content instead of re-blurring
    // every scroll frame on weak TV chips.
    // A low-RAM TV gets no blur either: the per-frame full-screen blur costs frames
    // the feed needs, and the surfaces underneath are opaque already.
    val backgroundHaze = rememberHazeState()
    val isLowRamTv = remember(context) { TvMemoryPolicy.isWeakTv(context) }
    val hazeEnabled = TvMemoryPolicy.hazeEnabled(isLowRamTv)
    val hazeState: HazeState? = if (hazeEnabled) backgroundHaze else null
    var needsOnboarding by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        needsOnboarding = !preferences.onboardingDone.first()
    }
    val activeVideo by GlobalPlayerState.currentVideo.collectAsStateWithLifecycle()
    val activeMusicTrack by EnhancedMusicPlayerManager.currentTrack.collectAsStateWithLifecycle()
    val musicPlayerState by EnhancedMusicPlayerManager.playerState.collectAsStateWithLifecycle()
    var musicExpanded by rememberSaveable { mutableStateOf(false) }

    // The manager restores the last session's track (paused) at startup. Only
    // surface the mini player once something has actually played this session.
    var musicSessionActive by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(musicPlayerState.isPlaying) {
        if (musicPlayerState.isPlaying) musicSessionActive = true
    }

    // Playback is edge-to-edge black: the system bars hide while a video plays, so no
    // theme-coloured strip can show above or below the picture on TVs that inset the
    // window for them. Browsing gets the bars back.
    LaunchedEffect(activeVideo != null) {
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (activeVideo != null) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun play(video: Video) {
        EnhancedMusicPlayerManager.pause()
        GlobalPlayerState.setCurrentVideo(video)
        playerViewModel.playVideo(video)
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
    val mediaNavigator =
        remember(navController) {
            TvMediaNavigator(
                navController = navController,
                beforeNavigate = {
                    musicExpanded = false
                    if (GlobalPlayerState.currentVideo.value != null) closePlayer()
                },
                playVideo = { playById(it) },
                navigateWhenReady = { pendingRoute = it },
            )
        }

    LaunchedEffect(deeplinkVideoId) {
        val videoId = deeplinkVideoId ?: return@LaunchedEffect
        playById(videoId, isShort)
        onDeeplinkConsumed()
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
        ) {
            ProvideMusicPlaybackState(surfacesVisible = !musicExpanded && activeVideo == null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    // Pure black behind the player: letterbox and pillarbox areas must
                    // never show the theme colour around the video.
                    color = if (activeVideo != null) Color.Black else MaterialTheme.colorScheme.background,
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
                    if (activeVideo == null) {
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
                    if (video == null && musicExpanded && visibleMusicTrack != null) {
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
                        )
                    }
                    YouGlideTubeLaunchIntro()
                }
            }
            MusicMenuSheets(musicMenus)
        }
    }
}
