package io.github.shivytyahoo.glidetube.ui.screens.car

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.theme.GlideTheme
import kotlinx.coroutines.delay

/**
 * Video on the car screen, sideloaded test build: the activity is listed by Android Auto
 * through the car-launcher declaration in the manifest, and plays video with the app's own
 * player stack. The safety notice shows once, on the first launch, before any video can play.
 */
@AndroidEntryPoint
class CarVideoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GlideTheme {
                val carViewModel: CarVideoViewModel = hiltViewModel()
                val playerViewModel: VideoPlayerViewModel = hiltViewModel()
                val noticeAcknowledged by carViewModel.noticeAcknowledged.collectAsStateWithLifecycle()
                val query by carViewModel.query.collectAsStateWithLifecycle()
                val searchState by carViewModel.searchState.collectAsStateWithLifecycle()
                val currentVideo by carViewModel.currentVideo.collectAsStateWithLifecycle()
                val playerState by carViewModel.playerState.collectAsStateWithLifecycle()
                val isPlaying = playerState.isPlaying
                val hasVideo = currentVideo != null

                // Whole-second position cadence, matching the app's player contract:
                // the loop only runs while a video is on screen and playing, and a
                // single read happens when playback pauses or the video closes.
                var positionMs by remember { mutableLongStateOf(0L) }
                var durationMs by remember { mutableLongStateOf(0L) }
                LaunchedEffect(hasVideo, isPlaying) {
                    positionMs = carViewModel.currentPositionMs()
                    durationMs = carViewModel.durationMs()
                    if (!hasVideo || !isPlaying) return@LaunchedEffect
                    while (true) {
                        delay(1000)
                        positionMs = carViewModel.currentPositionMs()
                        durationMs = carViewModel.durationMs()
                    }
                }

                CarVideoScreen(
                    noticeAcknowledged = noticeAcknowledged,
                    query = query,
                    searchState = searchState,
                    currentVideo = currentVideo,
                    playerState = playerState,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onAcknowledgeNotice = { carViewModel.acknowledgeNotice() },
                    onQueryChange = { carViewModel.onQueryChange(it) },
                    onSearch = { carViewModel.search() },
                    onSelectVideo = { video ->
                        carViewModel.selectVideo(video)
                        playerViewModel.playVideo(video)
                    },
                    onBackToSearch = { carViewModel.backToSearch() },
                    onPlayPause = { carViewModel.togglePlayPause() },
                    onSeek = { carViewModel.seekTo(it) },
                )
            }
        }
    }
}
