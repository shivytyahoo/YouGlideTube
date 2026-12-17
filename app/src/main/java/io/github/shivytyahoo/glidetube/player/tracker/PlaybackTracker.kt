package io.github.shivytyahoo.glidetube.player.tracker

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The one-second heartbeat over the playing video: position, SponsorBlock, stall detection,
 * and the wedge watchdog for states that produce no error and no progress. Every callback is
 * isolated — a throwing tick consumer must never kill the loop, because this loop is the only
 * thing that notices a video that stopped without saying why.
 */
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
    private val onWedgedPlayback: (WedgedPlaybackPolicy.Wedge) -> Unit = {},
    // On TV a stall is reported after one stuck second instead of two: the stall net is
    // the only thing that steps a 4K rung down while the buffer stays full, so it must
    // fire before the buffer drains. Phones keep the two-tick threshold.
    private val isTelevision: Boolean = false,
) {
    companion object {
        private const val TAG = "PlaybackTracker"

        // Wedge thresholds are seconds long, so a paused selected video needs only a slow
        // tick to notice one; the one-second cadence is for playback itself.
        private const val PAUSED_WATCHDOG_INTERVAL_MS = 5_000L
    }

    private var positionTrackerJob: Job? = null
    private var lastCheckedPosition = 0L
    private var stuckCount = 0
    private var lastSaveTime = 0L

    // Wedge timers: when each no-progress condition was first seen, on the elapsed clock.
    // A condition that clears resets its timer; a wedge that fires re-arms its own timer, so
    // the same wedge is reported again only after another full threshold.
    private var idleSinceMs = 0L
    private var readyFrozenSinceMs = 0L
    private var endedSinceMs = 0L
    private var bufferingWithoutIntentSinceMs = 0L
    private var lastWedgePosition = Long.MIN_VALUE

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
                resetWedgeTimers()

                while (true) {
                    try {
                        trackPosition(player)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Tracker tick failed; watchdog keeps running", e)
                    }
                    when {
                        player.isPlaying || player.playbackState == Player.STATE_BUFFERING -> {
                            delay(PlayerConfig.POSITION_TRACKER_INTERVAL_MS)
                        }

                        stateFlow.value.isPlaying || stateFlow.value.isBuffering || stateFlow.value.playWhenReady -> {
                            delay(PlayerConfig.POSITION_TRACKER_INTERVAL_MS)
                        }

                        // A selected video that is neither playing nor buffering is exactly
                        // where IDLE and false-ended wedges hide; keep ticking while one is
                        // selected instead of sleeping through them, at a paused cadence.
                        stateFlow.value.currentVideoId != null -> {
                            delay(PAUSED_WATCHDOG_INTERVAL_MS)
                        }

                        else -> {
                            withTimeoutOrNull(5000) {
                                stateFlow.first { it.isPlaying || it.isBuffering || it.currentVideoId != null }
                            }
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
        resetWedgeTimers()
    }

    private fun resetWedgeTimers() {
        idleSinceMs = 0L
        readyFrozenSinceMs = 0L
        endedSinceMs = 0L
        bufferingWithoutIntentSinceMs = 0L
        lastWedgePosition = Long.MIN_VALUE
    }

    /** One callback failing must not take the stall net or the watchdog down with it. */
    private inline fun isolated(
        name: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Tracker callback $name failed; continuing", e)
        }
    }

    private fun trackPosition(player: ExoPlayer) {
        checkWedgedPlayback(player)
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
            isolated("liveTick") { onLivePlaybackTick(player) }

            // Periodic auto-save signal (every 30 seconds)
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastSaveTime >= PlayerConfig.AUTO_SAVE_INTERVAL_MS && player.isPlaying) {
                Log.d(TAG, "Auto-save trigger: at ${currentPos}ms")
                lastSaveTime = currentTime
            }

            isolated("sponsorBlockTick") { onSponsorBlockTick(currentPos) }

            // The next video is resolved once, 20 s from the end, so advancing needs no
            // network round trip. Live streams report an unset duration and never reach this.
            if (player.isPlaying) {
                isolated("nearEndTick") { onNearEndTick(currentPos, player.duration) }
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
                        isolated("bufferingDetected") { onBufferingDetected() }
                    }
                    // No error ever arrives for a plain starved buffer, so a long stall
                    // would sit stopped forever: hand it to the self-heal ladder, then
                    // re-arm for another full window before asking again.
                    if (isTelevision && stuckCount >= PlayerConfig.TV_PROLONGED_STALL_SECONDS) {
                        stuckCount = 0
                        isolated("prolongedStall") { onProlongedStall() }
                    }
                } else {
                    stuckCount = 0
                }
            } else {
                stuckCount = 0
                isolated("smoothPlayback") { onSmoothPlayback() }

                // Periodic bandwidth check for quality upgrade
                if (player.isPlaying) {
                    isolated("bandwidthCheck") { onBandwidthCheckNeeded() }
                }
            }

            lastCheckedPosition = currentPos
        }
    }

    /**
     * Measures the no-progress states and reports the one that has held past its threshold.
     * Runs on every tick whatever the player state, including the IDLE and ENDED states the
     * position tracking above never sees.
     */
    private fun checkWedgedPlayback(player: ExoPlayer) {
        val nowMs = SystemClock.elapsedRealtime()
        val state = stateFlow.value
        val positionMs = player.currentPosition
        val positionMoved = positionMs != lastWedgePosition
        lastWedgePosition = positionMs

        idleSinceMs =
            when {
                player.playbackState != Player.STATE_IDLE -> 0L
                idleSinceMs == 0L -> nowMs
                else -> idleSinceMs
            }
        readyFrozenSinceMs =
            when {
                player.playbackState != Player.STATE_READY || !player.playWhenReady || positionMoved -> 0L
                readyFrozenSinceMs == 0L -> nowMs
                else -> readyFrozenSinceMs
            }
        endedSinceMs =
            when {
                player.playbackState != Player.STATE_ENDED -> 0L
                endedSinceMs == 0L -> nowMs
                else -> endedSinceMs
            }
        bufferingWithoutIntentSinceMs =
            when {
                player.playbackState != Player.STATE_BUFFERING || player.playWhenReady || positionMoved -> 0L
                bufferingWithoutIntentSinceMs == 0L -> nowMs
                else -> bufferingWithoutIntentSinceMs
            }

        val wedge =
            WedgedPlaybackPolicy.decide(
                WedgedPlaybackPolicy.Snapshot(
                    playbackState = player.playbackState,
                    hasCurrentVideo = state.currentVideoId != null,
                    playWhenReady = player.playWhenReady,
                    intentPlaying = state.playWhenReady || state.isPlaying || state.isBuffering,
                    isLive = state.isLive || player.isCurrentMediaItemLive,
                    positionMs = positionMs,
                    durationMs = player.duration,
                    suppressionReason = player.playbackSuppressionReason,
                    idleForMs = if (idleSinceMs == 0L) 0L else nowMs - idleSinceMs,
                    readyFrozenForMs = if (readyFrozenSinceMs == 0L) 0L else nowMs - readyFrozenSinceMs,
                    endedForMs = if (endedSinceMs == 0L) 0L else nowMs - endedSinceMs,
                    bufferingWithoutIntentForMs =
                        if (bufferingWithoutIntentSinceMs == 0L) 0L else nowMs - bufferingWithoutIntentSinceMs,
                ),
            )
        if (wedge == WedgedPlaybackPolicy.Wedge.NONE) return

        Log.w(
            TAG,
            "Wedged playback: $wedge state=${player.playbackState} pos=${positionMs}ms " +
                "pwr=${player.playWhenReady} video=${state.currentVideoId}",
        )
        // Re-arm the fired timer so a wedge the manager cannot act on yet is reported again
        // after another full threshold, not on every tick.
        when (wedge) {
            WedgedPlaybackPolicy.Wedge.IDLE_WITH_VIDEO -> idleSinceMs = nowMs
            WedgedPlaybackPolicy.Wedge.READY_FROZEN -> readyFrozenSinceMs = nowMs
            WedgedPlaybackPolicy.Wedge.FALSE_ENDED -> endedSinceMs = nowMs
            WedgedPlaybackPolicy.Wedge.BUFFERING_WITHOUT_INTENT -> bufferingWithoutIntentSinceMs = nowMs
            WedgedPlaybackPolicy.Wedge.NONE -> Unit
        }
        isolated("wedgedPlayback") { onWedgedPlayback(wedge) }
    }

    /**
     * Reset tracking state for a new video.
     */
    fun reset() {
        lastCheckedPosition = 0L
        stuckCount = 0
        lastSaveTime = 0L
        resetWedgeTimers()
    }
}
