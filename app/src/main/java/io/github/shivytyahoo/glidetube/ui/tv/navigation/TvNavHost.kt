package io.github.shivytyahoo.glidetube.ui.tv.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.localmedia.toMusicTrack
import io.github.shivytyahoo.glidetube.data.localmedia.toVideo
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.music.DownloadedTrack
import io.github.shivytyahoo.glidetube.data.music.model.toMusicTrack
import io.github.shivytyahoo.glidetube.data.music.model.toVideo
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.data.shorts.queue.openAtVideoId
import io.github.shivytyahoo.glidetube.data.video.DownloadedVideo
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.GlideTab
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaKind
import io.github.shivytyahoo.glidetube.ui.screens.categories.CategoriesScreen
import io.github.shivytyahoo.glidetube.ui.screens.channel.ChannelScreen
import io.github.shivytyahoo.glidetube.ui.screens.equalizer.EqualizerScreen
import io.github.shivytyahoo.glidetube.ui.screens.history.HistoryScreen
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeViewModel
import io.github.shivytyahoo.glidetube.ui.screens.library.DownloadsScreen
import io.github.shivytyahoo.glidetube.ui.screens.library.LocalMediaScreen
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicViewModel
import io.github.shivytyahoo.glidetube.ui.screens.notifications.NotificationsScreen
import io.github.shivytyahoo.glidetube.ui.screens.onboarding.OnboardingScreen
import io.github.shivytyahoo.glidetube.ui.screens.playlists.PlaylistDetailScreen
import io.github.shivytyahoo.glidetube.ui.screens.playlists.PlaylistsScreen
import io.github.shivytyahoo.glidetube.ui.screens.search.SearchViewModel
import io.github.shivytyahoo.glidetube.ui.screens.shorts.ShortsScreen
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsViewModel
import io.github.shivytyahoo.glidetube.ui.tv.components.TvScreenFrame
import io.github.shivytyahoo.glidetube.ui.tv.screens.TvHomeScreen
import io.github.shivytyahoo.glidetube.ui.tv.screens.TvLibraryScreen
import io.github.shivytyahoo.glidetube.ui.tv.screens.TvSearchScreen
import io.github.shivytyahoo.glidetube.ui.tv.screens.TvSubscriptionsScreen
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens

/** Top-level TV navigation graph plus detail routes (channel, …). */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TvNavHost(
    navController: NavHostController,
    startRoute: String,
    onboardingTargetRoute: String = startRoute,
    homeViewModel: HomeViewModel,
    musicViewModel: MusicViewModel,
    musicPlayerViewModel: MusicPlayerViewModel,
    subscriptionsViewModel: SubscriptionsViewModel,
    searchViewModel: SearchViewModel,
    onPlayVideo: (Video) -> Unit,
    onPlayPlaylist: (videos: List<Video>, startIndex: Int, title: String, shuffle: Boolean) -> Unit,
    onPlayVideoId: (String) -> Unit,
    shortsContentEnabled: Boolean = true,
    disableShortsPlayer: Boolean = false,
    onSelectRoot: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val openChannel: (String) -> Unit = { channelRef ->
        navController.navigate(TvRoutes.channel(channelRef))
    }
    // One decision for every tapped reel, mirroring the phone: with the Shorts player
    // disabled the tapped short plays in the normal player; otherwise its queue opens.
    val openShorts: (ShortsQueueSource) -> Unit = { source ->
        val tappedId = source.openAtVideoId
        if (disableShortsPlayer && tappedId != null) {
            onPlayVideoId(tappedId)
        } else {
            navController.navigate(TvRoutes.shorts(source))
        }
    }
    val openVideo: (Video) -> Unit = { video ->
        if (video.isShort && shortsContentEnabled) {
            openShorts(ShortsQueueSource.SeededFeed(video.id))
        } else {
            onPlayVideo(video)
        }
    }
    val downloadsTitle = stringResource(R.string.library_downloads_label)
    val localTitle = stringResource(R.string.local_media_title)
    val playDownloadedVideos: (List<DownloadedVideo>, Int) -> Unit = { videos, index ->
        onPlayPlaylist(videos.map { it.video }, index, downloadsTitle, false)
    }
    val playDownloadedMusic: (List<DownloadedTrack>, Int) -> Unit = { tracks, index ->
        val queue = tracks.map { it.track }
        queue.getOrNull(index)?.let { start ->
            musicPlayerViewModel.loadAndPlayTrack(start, queue, downloadsTitle)
        }
    }
    NavHost(
        navController = navController,
        startDestination = startRoute,
        modifier = modifier,
    ) {
        composable("onboarding") {
            // TvScreenFrame covers the top and end edges only: the rail owns the start
            // edge on other pages, but it is hidden during onboarding, and nothing
            // reserves the bottom edge — so the frame is closed here, or the title and
            // the button sit in the cropped overscan zone on every TV.
            val dimens = LocalTvDimens.current
            TvScreenFrame {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(start = dimens.overscanHorizontal, bottom = dimens.overscanVertical),
                ) {
                    OnboardingScreen(
                        onComplete = {
                            navController.graph.setStartDestination(onboardingTargetRoute)
                            navController.navigate(onboardingTargetRoute) {
                                popUpTo("onboarding") { inclusive = true }
                            }
                        },
                    )
                }
            }
        }
        composable(GlideTab.Home.route) {
            TvHomeScreen(
                viewModel = homeViewModel,
                onVideoClick = openVideo,
                onShortClick = openShorts,
                onOpenShortsFeed = { openShorts(ShortsQueueSource.Feed) },
                onOpenSearch = { query -> navController.navigate(TvRoutes.search(query = query)) },
                onOpenLibrary = { onSelectRoot(GlideTab.Library.route) },
                showShorts = shortsContentEnabled,
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(GlideTab.Subscriptions.route) {
            TvSubscriptionsScreen(
                viewModel = subscriptionsViewModel,
                onVideoClick = openVideo,
                onShortClick = openShorts,
                showShorts = shortsContentEnabled,
                onChannelClick = { channel -> openChannel(channel.url.ifBlank { channel.id }) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(GlideTab.Shorts.route) {
            ShortsScreen(
                source = ShortsQueueSource.Feed,
                enableDpadPaging = true,
                onBack = { navController.popBackStack() },
                onChannelClick = { channelId -> openChannel(channelId) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(
            route = TvRoutes.SHORTS_DETAIL,
            arguments = listOf(navArgument(TvRoutes.SHORTS_SOURCE_ARG) { type = NavType.StringType }),
        ) { entry ->
            val source =
                ShortsQueueSource.decode(
                    entry.arguments?.getString(TvRoutes.SHORTS_SOURCE_ARG)?.let { raw ->
                        runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                    },
                )
            ShortsScreen(
                source = source,
                enableDpadPaging = true,
                onBack = { navController.popBackStack() },
                onChannelClick = { channelId -> openChannel(channelId) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(
            route = TvRoutes.SEARCH,
            arguments =
                listOf(
                    navArgument(TvRoutes.SEARCH_KIND_ARG) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(TvRoutes.SEARCH_QUERY_ARG) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
        ) { entry ->
            val initialKind =
                entry.arguments?.getString(TvRoutes.SEARCH_KIND_ARG)?.let { name ->
                    MediaKind.entries.firstOrNull { it.name == name }
                } ?: MediaKind.Videos
            TvSearchScreen(
                initialKind = initialKind,
                initialQuery = entry.arguments?.getString(TvRoutes.SEARCH_QUERY_ARG).orEmpty(),
                viewModel = searchViewModel,
                onVideoClick = openVideo,
                onShortsQueue = openShorts,
                shortsEnabled = shortsContentEnabled,
                onChannelClick = { channel -> openChannel(channel.url.ifBlank { channel.id }) },
                onPlaylistClick = { playlist -> navController.navigate(TvRoutes.playlist(playlist.id)) },
                onPlayTrack = musicPlayerViewModel::loadAndPlayTrack,
                onOpenAlbum = { navController.navigate(TvRoutes.musicCollection(it)) },
                onOpenArtist = { navController.navigate(TvRoutes.musicArtist(it)) },
                onOpenChannel = { openChannel(it) },
                onOpenMusicPlaylist = { navController.navigate(TvRoutes.musicCollection(it)) },
                onOpenMood = { navController.navigate(TvRoutes.musicBrowse(it)) },
                onOpenMoods = { navController.navigate(TvRoutes.MOODS) },
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(GlideTab.Explore.route) {
            TvScreenFrame {
                CategoriesScreen(
                    onVideoClick = openVideo,
                    onShortClick = { videoId -> openShorts(ShortsQueueSource.SeededFeed(videoId)) },
                    onPlaylistClick = { playlistId -> navController.navigate(TvRoutes.playlist(playlistId)) },
                )
            }
        }
        composable(GlideTab.Library.route) {
            TvLibraryScreen(
                onVideoClick = onPlayVideo,
                onMusicClick = musicPlayerViewModel::loadAndPlayTrack,
                onOpenHistory = { navController.navigate(TvRoutes.HISTORY) },
                onOpenPlaylists = { kind -> navController.navigate(TvRoutes.playlists(kind)) },
                onOpenPlaylist = { navController.navigate(TvRoutes.playlist(it)) },
                onOpenMusicPlaylist = { navController.navigate(TvRoutes.musicCollection(it)) },
                onOpenDownloads = { navController.navigate(TvRoutes.DOWNLOADS) },
                onOpenLocalMedia = { navController.navigate(TvRoutes.LOCAL_MEDIA) },
                onOpenSettings = { onSelectRoot(TV_SETTINGS_ROUTE) },
                onDownloadedVideoClick = playDownloadedVideos,
                onDownloadedMusicClick = playDownloadedMusic,
                modifier = Modifier.fillMaxSize(),
            )
        }
        composable(TvRoutes.LOCAL_MEDIA) {
            TvScreenFrame {
                LocalMediaScreen(
                    onBackClick = { navController.popBackStack() },
                    onPlayVideos = { items, index, shuffle ->
                        onPlayPlaylist(items.map { it.toVideo() }, index, localTitle, shuffle)
                    },
                    onPlayMusic = { items, index, shuffle ->
                        val tracks = items.map { it.toMusicTrack() }.let { if (shuffle) it.shuffled() else it }
                        val start = (if (shuffle) tracks.firstOrNull() else tracks.getOrNull(index)) ?: return@LocalMediaScreen
                        musicPlayerViewModel.loadAndPlayTrack(start, tracks, localTitle)
                    },
                    // The gear deep-links to the Local media settings page, and Back
                    // returns here, instead of dropping the viewer on the settings list.
                    onOpenSettings = {
                        navController.navigate(
                            "$TV_SETTINGS_ROUTE?target=local_media&nonce=${System.currentTimeMillis()}",
                        )
                    },
                )
            }
        }
        composable(TvRoutes.DOWNLOADS) {
            TvScreenFrame {
                DownloadsScreen(
                    onBackClick = { navController.popBackStack() },
                    onVideoClick = playDownloadedVideos,
                    onMusicClick = playDownloadedMusic,
                    onOpenCollection = { summary ->
                        val id = summary.collection.id
                        navController.navigate(if (summary.collection.kind.isMusic) TvRoutes.musicCollection(id) else TvRoutes.playlist(id))
                    },
                    onHomeClick = { onSelectRoot(startRoute) },
                )
            }
        }
        composable(TvRoutes.HISTORY) {
            TvScreenFrame {
                HistoryScreen(
                    onVideoClick = { track -> openVideo(track.toVideo()) },
                    onBackClick = { navController.popBackStack() },
                    onShortsQueue = openShorts,
                    onMusicClick = { track, queue -> musicPlayerViewModel.loadAndPlayTrack(track, queue) },
                )
            }
        }
        composable(
            route = TvRoutes.PLAYLISTS,
            arguments =
                listOf(
                    navArgument(TvRoutes.PLAYLISTS_KIND_ARG) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
        ) { entry ->
            val kind =
                entry.arguments?.getString(TvRoutes.PLAYLISTS_KIND_ARG)?.let { name ->
                    MediaKind.entries.firstOrNull {
                        it.name ==
                            name
                    }
                }
            TvScreenFrame {
                PlaylistsScreen(
                    fixedKind = kind,
                    onBackClick = { navController.popBackStack() },
                    onVideoPlaylistClick = { navController.navigate(TvRoutes.playlist(it.id)) },
                    onMusicPlaylistClick = { navController.navigate(TvRoutes.musicCollection(it.id)) },
                )
            }
        }
        composable(
            route = TvRoutes.CHANNEL,
            arguments =
                listOf(
                    navArgument(TvRoutes.CHANNEL_ARG) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument(TvRoutes.CHANNEL_OPEN_POST_ARG) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(TvRoutes.CHANNEL_COMMENT_ARG) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
        ) { entry ->
            val channelRef =
                entry.arguments
                    ?.getString(TvRoutes.CHANNEL_ARG)
                    ?.let { raw -> runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) }
                    .orEmpty()
            TvScreenFrame {
                ChannelScreen(
                    channelUrl = channelRef,
                    openPostId = entry.arguments?.getString(TvRoutes.CHANNEL_OPEN_POST_ARG),
                    highlightCommentId = entry.arguments?.getString(TvRoutes.CHANNEL_COMMENT_ARG),
                    onVideoClick = openVideo,
                    onChannelClick = openChannel,
                    onShortClick = { videoId, sortIndex ->
                        openShorts(ShortsQueueSource.Channel(channelRef, videoId, sortIndex))
                    },
                    onPlaylistClick = { navController.navigate(TvRoutes.playlist(it)) },
                    onBackClick = { navController.popBackStack() },
                    showShorts = shortsContentEnabled,
                )
            }
        }
        composable(
            route = TvRoutes.PLAYLIST,
            arguments = listOf(navArgument(TvRoutes.PLAYLIST_ARG) { type = NavType.StringType }),
        ) {
            TvScreenFrame {
                PlaylistDetailScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onPlayPlaylist = { videos, index, shuffle, title ->
                        val start = videos.getOrNull(index) ?: return@PlaylistDetailScreen
                        if (start.isMusic) {
                            val tracks = videos.filter { it.isMusic }.map { it.toMusicTrack() }
                            musicPlayerViewModel.loadAndPlayTrack(start.toMusicTrack(), tracks, title)
                        } else {
                            onPlayPlaylist(videos, index, title, shuffle)
                        }
                    },
                )
            }
        }
        tvMusicRoutes(
            navController = navController,
            musicViewModel = musicViewModel,
            musicPlayerViewModel = musicPlayerViewModel,
            onPlayVideo = onPlayVideo,
            onSelectRoot = onSelectRoot,
        )
        composable(TV_NOTIFICATIONS_ROUTE) {
            TvScreenFrame {
                NotificationsScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { videoId -> onPlayVideoId(videoId) },
                    onCommentVideoClick = { videoId, commentId ->
                        GlobalPlayerState.requestOpenComments(videoId, commentId)
                        onPlayVideoId(videoId)
                    },
                    onOpenPostComments = { channelId, postId, commentId ->
                        navController.navigate(TvRoutes.channelWithPost(channelId, postId, commentId))
                    },
                    onOpenSettings = { onSelectRoot(TV_SETTINGS_ROUTE) },
                )
            }
        }
        composable(TvRoutes.EQUALIZER) {
            TvScreenFrame {
                EqualizerScreen(
                    onBack = { navController.popBackStack() },
                )
            }
        }
        tvSettingsRoutes(navController = navController)
    }
}
