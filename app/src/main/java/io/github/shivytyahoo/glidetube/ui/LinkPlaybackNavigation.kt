package io.github.shivytyahoo.glidetube.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.PlayerDraggableState
import io.github.shivytyahoo.glidetube.ui.screens.music.sharedMusicPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.state.VideoPlayerUiState
import io.github.shivytyahoo.glidetube.ui.screens.player.state.shouldExpandInsteadOfPlaying
import io.github.shivytyahoo.glidetube.ui.screens.playlists.LinkedPlaylistViewModel

/** Routes a link from another app opens to start playback; each plays, then leaves at once. */
internal fun NavGraphBuilder.linkPlaybackRoutes(
    navController: NavHostController,
    currentRoute: MutableState<String>,
    playerViewModel: VideoPlayerViewModel,
    playerUiStateResult: State<VideoPlayerUiState>,
    playerSheetState: PlayerDraggableState,
    playerVisibleState: MutableState<Boolean>,
    defaultStartRoute: String,
    onMusicStarted: () -> Unit,
) {
    // A YouTube Music link: the song plays in the music player, and this route leaves at once.
    composable(
        route = MUSIC_PLAYER_ROUTE_PATTERN,
        arguments =
            listOf(
                navArgument(MUSIC_PLAYER_ROUTE_ARG) { type = NavType.StringType },
                navArgument(MUSIC_PLAYER_LIST_ARG) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        currentRoute.value = "musicPlayer"
        val musicPlayerViewModel = sharedMusicPlayerViewModel()
        val links: LinkedPlaylistViewModel = hiltViewModel()
        val videoId = backStackEntry.arguments?.getString(MUSIC_PLAYER_ROUTE_ARG).orEmpty()
        val playlistId = backStackEntry.arguments?.getString(MUSIC_PLAYER_LIST_ARG)

        LaunchedEffect(videoId, playlistId) {
            // The music player stays hidden while a video is loaded, so a music link closes it first.
            if (playerViewModel.uiState.value.cachedVideo != null) GlobalPlayerState.requestDismiss()
            val queue = playlistId?.takeUnless(::isMix)?.let { links.musicQueue(videoId, it) }
            if (queue != null) {
                musicPlayerViewModel.loadAndPlayTrack(queue.items[queue.startIndex], queue.items)
            } else {
                musicPlayerViewModel.playFromLink(videoId)
            }
            onMusicStarted()
            withFrameNanos { }
            navController.popTransientRouteOrNavigateStart(defaultStartRoute)
        }
    }

    // A video linked from inside a playlist: it plays with the playlist as its queue, then this route leaves.
    composable(
        route = LINKED_PLAYLIST_ROUTE_PATTERN,
        arguments =
            listOf(
                navArgument(LINKED_PLAYLIST_ARG) { type = NavType.StringType },
                navArgument(LINKED_VIDEO_ARG) { type = NavType.StringType },
            ),
    ) { backStackEntry ->
        val playlistId = backStackEntry.arguments?.getString(LINKED_PLAYLIST_ARG).orEmpty()
        val videoId = backStackEntry.arguments?.getString(LINKED_VIDEO_ARG).orEmpty()
        val links: LinkedPlaylistViewModel = hiltViewModel()

        LaunchedEffect(playlistId, videoId) {
            val queue = links.videoQueue(playlistId, videoId)
            if (queue != null) {
                playerViewModel.playPlaylist(queue.items, queue.startIndex, queue.title)
            } else {
                playerViewModel.playVideo(linkedVideo(videoId))
            }
            withFrameNanos { }
            navController.popTransientRouteOrNavigateStart(defaultStartRoute)
        }
    }

    composable(
        route = "player/{videoId}?startMs={startMs}",
        arguments =
            listOf(
                navArgument("videoId") { type = NavType.StringType },
                navArgument("startMs") {
                    type = NavType.LongType
                    defaultValue = 0L
                },
            ),
    ) { backStackEntry ->
        val videoId = backStackEntry.arguments?.getString("videoId")
        val startMs = backStackEntry.arguments?.getLong("startMs") ?: 0L
        val effectiveVideoId = videoId.orEmpty()

        // Use passed state
        val playerUiState = playerUiStateResult.value
        LaunchedEffect(effectiveVideoId) {
            if (effectiveVideoId.isBlank()) {
                navController.popTransientRouteOrNavigateStart(defaultStartRoute)
                return@LaunchedEffect
            }
            if (!playerUiState.shouldExpandInsteadOfPlaying(effectiveVideoId)) {
                val video =
                    playerUiState.cachedVideo?.takeIf { it.id == effectiveVideoId }
                        ?: linkedVideo(effectiveVideoId)
                playerViewModel.playVideo(video, startPositionMs = startMs.takeIf { it > 0L })
                GlobalPlayerState.setCurrentVideo(video)
            } else {
                playerViewModel.showVideoPlayer()
                playerVisibleState.value = true
                playerSheetState.expand()
            }
            withFrameNanos { }
            navController.popTransientRouteOrNavigateStart(defaultStartRoute)
        }

        Box(modifier = Modifier.fillMaxSize())
    }
}

private const val LINKED_PLAYLIST_ARG = "playlistId"
private const val LINKED_VIDEO_ARG = "videoId"
private const val LINKED_PLAYLIST_ROUTE_PATTERN = "linkedPlaylist/{$LINKED_PLAYLIST_ARG}/{$LINKED_VIDEO_ARG}"

internal fun linkedPlaylistRoute(
    playlistId: String,
    videoId: String,
): String = "linkedPlaylist/${Uri.encode(playlistId)}/${Uri.encode(videoId)}"

/** A video known only by the id a link carries; the player fills in the rest as it loads. */
internal fun linkedVideo(videoId: String) =
    Video(
        id = videoId,
        title = "",
        channelName = "",
        channelId = "",
        thumbnailUrl = "",
        duration = 0,
        viewCount = 0L,
        uploadDate = "",
        description = "",
        channelThumbnailUrl = "",
    )
