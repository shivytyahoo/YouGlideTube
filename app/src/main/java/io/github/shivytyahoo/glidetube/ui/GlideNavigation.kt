package io.github.shivytyahoo.glidetube.ui

import android.net.Uri
import androidx.compose.animation.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.shivytyahoo.glidetube.data.localmedia.LocalMediaIds
import io.github.shivytyahoo.glidetube.data.localmedia.toMusicTrack
import io.github.shivytyahoo.glidetube.data.localmedia.toVideo
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.music.model.toMusicTrack
import io.github.shivytyahoo.glidetube.data.music.model.toVideo
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.player.preview.FeedPreviewController
import io.github.shivytyahoo.glidetube.ui.components.layout.LocalFlowBottomInsets
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.MediaNavigator
import io.github.shivytyahoo.glidetube.ui.components.musicplayer.sheet.MusicPlayerSheetState
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsDestination
import io.github.shivytyahoo.glidetube.ui.components.settings.SettingsTarget
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.PlayerDraggableState
import io.github.shivytyahoo.glidetube.ui.screens.channel.ChannelScreen
import io.github.shivytyahoo.glidetube.ui.screens.equalizer.EqualizerScreen
import io.github.shivytyahoo.glidetube.ui.screens.history.HistoryScreen
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeScreen
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeViewModel
import io.github.shivytyahoo.glidetube.ui.screens.library.LibraryScreen
import io.github.shivytyahoo.glidetube.ui.screens.music.sharedMusicPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.notifications.NotificationsScreen
import io.github.shivytyahoo.glidetube.ui.screens.onboarding.OnboardingScreen
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.state.VideoPlayerUiState
import io.github.shivytyahoo.glidetube.ui.screens.playlists.PlaylistDetailScreen
import io.github.shivytyahoo.glidetube.ui.screens.playlists.PlaylistsScreen
import io.github.shivytyahoo.glidetube.ui.screens.search.SearchScreen
import io.github.shivytyahoo.glidetube.ui.screens.settings.SettingsHost
import io.github.shivytyahoo.glidetube.ui.screens.shorts.ShortsScreen
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsScreen
import io.github.shivytyahoo.glidetube.ui.screens.update.UPDATE_ROUTE
import io.github.shivytyahoo.glidetube.ui.screens.update.UpdateScreen
import kotlinx.coroutines.flow.first

@UnstableApi
fun NavGraphBuilder.flowAppGraph(
    navController: NavHostController,
    mediaNavigator: MediaNavigator,
    currentRoute: MutableState<String>,
    playerSheetState: PlayerDraggableState,
    musicPlayerSheetState: MusicPlayerSheetState,
    homeViewModel: HomeViewModel,
    playerViewModel: VideoPlayerViewModel,
    playerUiStateResult: State<VideoPlayerUiState>,
    playerVisibleState: MutableState<Boolean>,
    disableShortsPlayer: Boolean = false,
    defaultStartRoute: String = "home",
    onMusicStarted: () -> Unit = {},
) {
    // =============================================
    // ONBOARDING (First-time user experience)
    // =============================================
    composable("onboarding") {
        currentRoute.value = "onboarding"
        OnboardingScreen(
            onComplete = {
                // Navigate to the selected default tab and clear the backstack so user can't go back to onboarding
                navController.navigate(defaultStartRoute) {
                    popUpTo("onboarding") { inclusive = true }
                }
            },
        )
    }

    composable("home") {
        currentRoute.value = "home"
        HomeScreen(
            onVideoClick = { video ->
                // Read before stopping: the preview's position is needed to
                // continue from it, and stop clears it. The stop itself must
                // be explicit — the player opens as a sheet over Home, so the
                // feed never disposes and nothing else would silence a
                // preview, unmuted or not, while the player plays.
                // Sub-second positions are ignored, the same rule the link
                // path uses.
                val previewMs = FeedPreviewController.positionIfPreviewing(video.id).takeIf { it > 1000L }
                FeedPreviewController.stop()
                navController.openVideoOrShorts(video, disableShortsPlayer) {
                    playerViewModel.playVideo(it, startPositionMs = previewMs)
                    GlobalPlayerState.setCurrentVideo(it)
                }
            },
            onShortClick = { source ->
                // A previewing shelf shares the feed preview player, so it
                // must die here too, not when the Shorts player starts.
                FeedPreviewController.stop()
                navController.openShortsOrPlayer(source, disableShortsPlayer)
            },
            onSearchClick = {
                navController.navigate("search")
            },
            onOpenSearch = { query ->
                navController.navigate("search?query=${Uri.encode(query)}")
            },
            onNavigateToHistory = {
                navController.navigate("history")
            },
            onOpenShortsFeed = {
                navController.openShorts(ShortsQueueSource.Feed)
            },
            onPlayMix = { videos, title -> playerViewModel.playPlaylist(videos, 0, title, false) },
            viewModel = homeViewModel,
        )
    }

    composable(UPDATE_ROUTE) {
        currentRoute.value = UPDATE_ROUTE
        UpdateScreen(onClose = { navController.popBackStack() })
    }

    composable(
        route = SHORTS_ROUTE_PATTERN,
        arguments =
            listOf(
                navArgument(SHORTS_ROUTE_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        currentRoute.value = SHORTS_ROUTE_KEY
        val source = ShortsQueueSource.decode(backStackEntry.arguments?.getString(SHORTS_ROUTE_ARG))
        val isRootTab = source == ShortsQueueSource.Feed
        ShortsScreen(
            source = source,
            bottomNavOverlayPadding = if (isRootTab) LocalFlowBottomInsets.current.barBottom else 0.dp,
            onBack = {
                navController.popBackStack()
            },
            onChannelClick = { channelId ->
                mediaNavigator.openChannel(channelId)
            },
        )
    }

    composable("subscriptions") { backStackEntry ->
        currentRoute.value = "subscriptions"
        val openMusic by backStackEntry.savedStateHandle
            .getStateFlow(OPEN_MUSIC_SUBSCRIPTIONS, false)
            .collectAsStateWithLifecycle()
        SubscriptionsScreen(
            openMusicSubscriptions = openMusic,
            onMusicSubscriptionsOpened = { backStackEntry.savedStateHandle[OPEN_MUSIC_SUBSCRIPTIONS] = false },
            onVideoClick = { video ->
                navController.openVideoOrShorts(video, disableShortsPlayer) {
                    playerViewModel.playVideo(it)
                    GlobalPlayerState.setCurrentVideo(it)
                }
            },
            onShortClick = { source ->
                navController.openShortsOrPlayer(source, disableShortsPlayer)
            },
            onChannelClick = { channel ->
                if (channel.isMusic && channel.id.isNotBlank()) {
                    mediaNavigator.openArtist(channel.id)
                } else {
                    mediaNavigator.openChannel(channel.url.ifBlank { channel.id })
                }
            },
        )
    }

    composable("library") {
        currentRoute.value = "library"
        val musicPlayerViewModel = sharedMusicPlayerViewModel()
        val downloadsSourceName =
            androidx.compose.ui.res.stringResource(
                io.github.shivytyahoo.glidetube.R.string.library_downloads_label,
            )
        LibraryScreen(
            onNavigateToHistory = {
                navController.navigate("history")
            },
            onNavigateToPlaylists = { kind ->
                navController.navigate(if (kind == null) "playlists" else "playlists?kind=${kind.name}")
            },
            onNavigateToLikedVideos = {
                navController.navigate("playlist/${io.github.shivytyahoo.glidetube.data.account.AccountPlaylistIds.LIKED_VIDEOS}")
            },
            onNavigateToLikedMusic = {
                mediaNavigator.openMusicPlaylist(io.github.shivytyahoo.glidetube.data.account.AccountPlaylistIds.LIKED_MUSIC)
            },
            onNavigateToWatchLater = {
                navController.navigate("playlist/${io.github.shivytyahoo.glidetube.data.account.AccountPlaylistIds.WATCH_LATER}")
            },
            onNavigateToDownloads = {
                navController.navigate("downloads")
            },
            onNavigateToLocalMedia = {
                navController.navigate("localMedia")
            },
            onManageData = {
                navController.navigate("settings")
            },
            onVideoClick = { video ->
                navController.openVideoOrShorts(video, disableShortsPlayer) { playerViewModel.playVideo(it) }
            },
            onMusicClick = { track, queue, sourceName ->
                musicPlayerViewModel.loadAndPlayTrack(track, queue, sourceName)
                onMusicStarted()
            },
            onPlaylistClick = { playlistId ->
                navController.navigate("playlist/$playlistId")
            },
            onMusicPlaylistClick = { playlistId ->
                mediaNavigator.openMusicPlaylist(playlistId)
            },
            onDownloadedVideoClick = { videos, index ->
                val videoList = videos.map { it.video }
                playerViewModel.playPlaylist(videoList, index, downloadsSourceName)
                GlobalPlayerState.setCurrentVideo(videoList[index])
            },
            onDownloadedMusicClick = { tracks, index ->
                val musicTracks = tracks.map { it.track }
                val selectedTrack = musicTracks[index]
                musicPlayerViewModel.loadAndPlayTrack(selectedTrack, musicTracks, downloadsSourceName)
                onMusicStarted()
            },
        )
    }

    composable("downloads") {
        currentRoute.value = "downloads"

        val musicPlayerViewModel = sharedMusicPlayerViewModel()
        val downloadsTitle =
            androidx.compose.ui.res.stringResource(
                io.github.shivytyahoo.glidetube.R.string.library_downloads_label,
            )

        io.github.shivytyahoo.glidetube.ui.screens.library.DownloadsScreen(
            onBackClick = { navController.popBackStack() },
            onVideoClick = { videos, index ->
                val videoList = videos.map { it.video }
                playerViewModel.playPlaylist(videoList, index, downloadsTitle)
                GlobalPlayerState.setCurrentVideo(videoList[index])
            },
            onMusicClick = { tracks, index ->
                val musicTracks = tracks.map { it.track }
                val selectedTrack = musicTracks[index]

                musicPlayerViewModel.loadAndPlayTrack(selectedTrack, musicTracks, downloadsTitle)
                onMusicStarted()
            },
            onOpenCollection = { summary ->
                val collection = summary.collection
                if (collection.kind.isMusic) {
                    mediaNavigator.openMusicPlaylist(collection.id)
                } else {
                    navController.navigate("playlist/${collection.id}")
                }
            },
            onHomeClick = {
                navController.navigate("home") {
                    popUpTo("home") { inclusive = true }
                }
            },
        )
    }

    composable("notifications") {
        currentRoute.value = "notifications"
        NotificationsScreen(
            onBack = { navController.popBackStack() },
            onVideoClick = { videoId -> navController.navigateToPlayer(videoId) },
            onOpenSettings = { navController.navigate("settings") },
            onCommentVideoClick = { videoId, commentId ->
                GlobalPlayerState.requestOpenComments(videoId, commentId)
                navController.navigateToPlayer(videoId)
            },
            onOpenPostComments = { channelId, postId, commentId ->
                val channelUrl =
                    java.net.URLEncoder.encode("https://www.youtube.com/channel/$channelId", "UTF-8")
                val commentArg =
                    commentId?.let { "&commentId=${java.net.URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
                navController.navigate(
                    "channel?url=$channelUrl&openPost=${java.net.URLEncoder.encode(postId, "UTF-8")}$commentArg",
                )
            },
        )
    }

    composable(
        "search?query={query}",
        arguments =
            listOf(
                navArgument("query") {
                    type = NavType.StringType
                    defaultValue = ""
                },
            ),
    ) { backStackEntry ->
        currentRoute.value = "search"
        // Search owns the whole screen, the way YouTube's does.
        SearchScreen(
            initialQuery = backStackEntry.arguments?.getString("query").orEmpty(),
            onVideoClick = { video ->
                navController.openVideoOrShorts(video, disableShortsPlayer) { playerViewModel.playVideo(it) }
            },
            onShortsQueue = { source ->
                navController.openShortsOrPlayer(source, disableShortsPlayer)
            },
            onChannelClick = { channel ->
                mediaNavigator.openChannel(channel.url.ifBlank { channel.id })
            },
            onPlaylistClick = { playlist ->
                navController.navigate("playlist/${playlist.id}")
            },
            onBack = {
                if (!navController.popBackStack()) navController.navigate("home")
            },
        )
    }

    composable(EQUALIZER_ROUTE) {
        currentRoute.value = EQUALIZER_ROUTE
        EqualizerScreen(onBack = { navController.popBackStack() })
    }

    composable("categories") {
        currentRoute.value = "categories"
        io.github.shivytyahoo.glidetube.ui.screens.categories.CategoriesScreen(
            onVideoClick = { video ->
                navController.openVideoOrShorts(video, disableShortsPlayer) { playerViewModel.playVideo(it) }
            },
            onShortClick = { videoId ->
                navController.openShortsOrPlayer(ShortsQueueSource.SeededFeed(videoId), disableShortsPlayer)
            },
            onPlaylistClick = { playlistId ->
                navController.navigate("playlist/$playlistId")
            },
        )
    }

    composable(
        route = "settings?target={target}",
        arguments =
            listOf(
                navArgument("target") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        currentRoute.value = "settings"
        SettingsHost(
            start = SettingsTarget.decode(backStackEntry.arguments?.getString("target")),
            onExit = { navController.popBackStack() },
            onOpenUpdate = { navController.navigate(UPDATE_ROUTE) },
        )
    }

    composable(
        route = "channel?url={channelUrl}&openPost={openPost}&commentId={commentId}",
        arguments =
            listOf(
                navArgument("channelUrl") { type = NavType.StringType },
                navArgument("openPost") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("commentId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        currentRoute.value = "channel"
        val channelUrl =
            backStackEntry.arguments?.getString("channelUrl")?.let {
                java.net.URLDecoder.decode(it, "UTF-8")
            } ?: ""

        ChannelScreen(
            channelUrl = channelUrl,
            openPostId = backStackEntry.arguments?.getString("openPost"),
            highlightCommentId = backStackEntry.arguments?.getString("commentId"),
            onVideoClick = { video ->
                navController.openVideoOrShorts(video, disableShortsPlayer) { playerViewModel.playVideo(it) }
            },
            onChannelClick = { channelId ->
                mediaNavigator.openChannel(channelId)
            },
            onShortClick = { videoId, sortIndex ->
                navController.openShortsOrPlayer(
                    ShortsQueueSource.Channel(channelUrl = channelUrl, startVideoId = videoId, sortIndex = sortIndex),
                    disableShortsPlayer,
                )
            },
            onPlaylistClick = { playlistId ->
                navController.navigate("playlist/$playlistId")
            },
            onBackClick = { navController.popBackStack() },
        )
    }

    // History Screen
    composable("history") {
        currentRoute.value = "history"
        val musicPlayerViewModel = sharedMusicPlayerViewModel()
        HistoryScreen(
            onVideoClick = { track ->
                val deviceFile = LocalMediaIds.videoUri(track.videoId)
                if (deviceFile != null) {
                    val video =
                        io.github.shivytyahoo.glidetube.data.model.Video(
                            id = track.videoId,
                            title = track.title,
                            channelName = track.artist,
                            channelId = "",
                            thumbnailUrl = deviceFile.toString(),
                            duration = track.duration,
                            viewCount = 0,
                            uploadDate = "",
                        )
                    playerViewModel.playLocalVideo(video, deviceFile.toString())
                } else {
                    playerViewModel.playVideo(track.toVideo())
                }
            },
            onShortsQueue = { source ->
                navController.openShortsOrPlayer(source, disableShortsPlayer)
            },
            onMusicClick = { track, queue ->
                musicPlayerViewModel.loadAndPlayTrack(track, queue, "History")
                onMusicStarted()
            },
            onBackClick = { navController.popBackStack() },
        )
    }

    // Playlists Screen
    composable(
        route = "playlists?kind={kind}",
        arguments =
            listOf(
                navArgument("kind") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        currentRoute.value = "playlists"
        val fixedKind =
            backStackEntry.arguments?.getString("kind")?.let { name ->
                io.github.shivytyahoo.glidetube.ui.components.shared.MediaKind.entries
                    .firstOrNull { it.name == name }
            }
        PlaylistsScreen(
            fixedKind = fixedKind,
            onBackClick = { navController.popBackStack() },
            onVideoPlaylistClick = { playlist ->
                navController.navigate("playlist/${playlist.id}")
            },
            onMusicPlaylistClick = { playlist ->
                mediaNavigator.openMusicPlaylist(playlist.id)
            },
        )
    }

    // Playlist Detail Screen
    composable("playlist/{playlistId}") { _ ->
        currentRoute.value = "playlist"
        val musicPlayerViewModel = sharedMusicPlayerViewModel()
        PlaylistDetailScreen(
            onNavigateBack = { navController.popBackStack() },
            onPlayPlaylist = { videos, index, shuffle, title ->
                val start = videos[index]
                if (start.isMusic) {
                    // A YouTube Music playlist plays in the music player, like any other song list.
                    val tracks = videos.filter { it.isMusic }.map { it.toMusicTrack() }
                    musicPlayerViewModel.loadAndPlayTrack(start.toMusicTrack(), tracks, title)
                    onMusicStarted()
                } else {
                    playerViewModel.playPlaylist(videos, index, title, shuffle)
                }
            },
        )
    }

    composable("localMedia") {
        currentRoute.value = "localMedia"
        val musicPlayerViewModel = sharedMusicPlayerViewModel()
        val localTitle =
            androidx.compose.ui.res
                .stringResource(io.github.shivytyahoo.glidetube.R.string.local_media_title)
        io.github.shivytyahoo.glidetube.ui.screens.library.LocalMediaScreen(
            onBackClick = { navController.popBackStack() },
            onPlayVideos = { items, index, shuffle ->
                playerViewModel.playPlaylist(items.map { it.toVideo() }, index, localTitle, shuffle)
            },
            onPlayMusic = { items, index, shuffle ->
                val tracks = items.map { it.toMusicTrack() }.let { if (shuffle) it.shuffled() else it }
                val start = if (shuffle) tracks.first() else tracks[index]
                musicPlayerViewModel.loadAndPlayTrack(start, tracks, localTitle)
                onMusicStarted()
            },
            onOpenSettings = {
                navController.navigate("settings?target=${SettingsTarget(SettingsDestination.LOCAL_MEDIA).encode()}")
            },
        )
    }

    musicRoutes(navController, mediaNavigator, currentRoute, playerViewModel, defaultStartRoute, onMusicStarted)

    widgetPlaybackRoutes(navController, currentRoute, defaultStartRoute, playerViewModel, onMusicStarted)

    linkPlaybackRoutes(
        navController = navController,
        currentRoute = currentRoute,
        playerViewModel = playerViewModel,
        playerUiStateResult = playerUiStateResult,
        playerSheetState = playerSheetState,
        playerVisibleState = playerVisibleState,
        defaultStartRoute = defaultStartRoute,
        onMusicStarted = onMusicStarted,
    )
}
