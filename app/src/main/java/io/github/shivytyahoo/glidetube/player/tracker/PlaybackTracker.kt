package io.github.shivytyahoo.glidetube.player.tracker

import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@UnstableApi
class PlaybackTracker(
    private val scope: CoroutineScope,
    private val stateFlow: MutableStateFlow<EnhancedPlayerState>,
    private val onSponsorBlockTick: (Long) -> Unit,
    private val onBufferingDetected: () -> Unit,
    private val onProlongedStall: () -> Unit = {},
    private val onSmoothPlayback: () -> Unit,
    private val onBandwidthCheckNeeded: () -> Unit,
    private val onLivePlaybackTick: (ExoPlayer) -> Unit = {},
    private val onNearEndTick: (Long, Long) -> Unit = { _, _ -> },
    // On TV a stall is reported after one stuck second instead of two: the stall net is
    // the only thing that steps a 4K rung down while the buffer stays full, so it must
    // fire before the buffer drains. Phones keep the two-tick threshold.
    private val isTelevision: Boolean = false,
) {
    companion object {
        private const val TAG = "PlaybackTracker"
    }

    private var positionTrackerJob: Job? = null
    private var lastCheckedPosition = 0L
    private var stuckCount = 0
    private var lastSaveTime = 0L

    /**
     * Start position tracking.
     */
    fun start(player: ExoPlayer) {
        Log.d(TAG, "start() called")
        stop()
        positionTrackerJob =
            scope.launch {
                Log.d(TAG, "Position tracker coroutine started")
                lastCheckedPosition = 0L
                stuckCount = 0
                lastSaveTime = 0L

                while (true) {
                    trackPosition(player)
                    when {
                        player.isPlaying || player.playbackState == Player.STATE_BUFFERING -> {
                            delay(PlayerConfig.POSITION_TRACKER_INTERVAL_MS)
                        }

                        stateFlow.value.isPlaying || stateFlow.value.isBuffering -> {
                            delay(PlayerConfig.POSITION_TRACKER_INTERVAL_MS)
                        }

                        else -> {
                            withTimeoutOrNull(5000) { stateFlow.first { it.isPlaying || it.isBuffering } }
                        }
                    }
                }
            }
    }

    /**
     * Stop position tracking.
     */
    fun stop() {
        positionTrackerJob?.cancel()
        positionTrackerJob = null
        stuckCount = 0
    }

    private suspend fun trackPosition(player: ExoPlayer) {
        if (player.isPlaying || player.playbackState == Player.STATE_BUFFERING) {
            val bufferedPos = player.bufferedPosition
            val currentPos = player.currentPosition

            // Debug log every 5 seconds (approx 10 ticks)
            if (System.currentTimeMillis() % 5000 < PlayerConfig.POSITION_TRACKER_INTERVAL_MS * 2) {
                Log.d(TAG, "Tracking position: $currentPos ms")
            }

            val duration = player.duration.coerceAtLeast(1)
            val bufferedPct =
                (
                    (bufferedPos.toFloat() / duration.toFloat())
                        .coerceIn(0f, 1f) * 100f
                ).toInt() / 100f

            if (stateFlow.value.bufferedPercentage != bufferedPct) {
                stateFlow.value =
                    stateFlow.value.copy(
                        bufferedPercentage = bufferedPct,
                    )
            }
            onLivePlaybackTick(player)

            // Periodic auto-save signal (every 30 seconds)
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastSaveTime >= PlayerConfig.AUTO_SAVE_INTERVAL_MS && player.isPlaying) {
                Log.d(TAG, "Auto-save trigger: at ${currentPos}ms")
                lastSaveTime = currentTime
            }

            onSponsorBlockTick(currentPos)

            // The next video is resolved once, 20 s from the end, so advancing needs no
            // network round trip. Live streams report an unset duration and never reach this.
            if (player.isPlaying) {
                onNearEndTick(currentPos, player.duration)
            }

            // Smart stall detection
            if (player.playbackState == Player.STATE_BUFFERING) {
                if (currentPos == lastCheckedPosition && player.playWhenReady) {
                    stuckCount++
                    // Only log if actually stuck for more than 1 second
                    if (stuckCount >= if (isTelevision) 1 else PlayerConfig.STUCK_DETECTION_THRESHOLD) {
                        val bufferAhead = bufferedPos - currentPos
                        Log.d(
                            TAG,
                            "STALL: Pos=${currentPos}ms | Buff=${bufferedPos}ms (+${bufferAhead}ms ahead) | StuckFor=${stuckCount * PlayerConfig.POSITION_TRACKER_INTERVAL_MS}ms",
                        )
                        onBufferingDetected()
                    }
                    // No error ever arrives for a plain starved buffer, so a long stall
                    // would sit stopped forever: hand it to the self-heal reload once,
                    // then re-arm for another full window before asking again.
                    if (isTelevision && stuckCount >= PlayerConfig.TV_PROLONGED_STALL_SECONDS) {
                        stuckCount = 0
                        onProlongedStall()
                    }
                } else {
                    stuckCount = 0
                }
            } else {
                stuckCount = 0
                onSmoothPlayback()

                // Periodic bandwidth check for quality upgrade
                if (player.isPlaying) {
                    onBandwidthCheckNeeded()
                }
            }

            lastCheckedPosition = currentPos
        }
    }

    /**
     * Reset tracking state for a new video.
     */
    fun reset() {
        lastCheckedPosition = 0L
        stuckCount = 0
        lastSaveTime = 0L
    }
}
