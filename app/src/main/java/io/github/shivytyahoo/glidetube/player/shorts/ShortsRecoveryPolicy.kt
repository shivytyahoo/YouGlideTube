package io.github.shivytyahoo.glidetube.player.shorts

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player

/** A pooled Shorts player failed; [index] and [videoId] name the slot's owner, not the visible reel. */
data class ShortsPlaybackError(
    val index: Int,
    val videoId: String,
    val errorCode: Int,
    val positionMs: Long,
)

/**
 * When a failed reel earns a fresh resolve instead of staying frozen.
 *
 * An HTTP refusal recovers with new URLs from an ungated client. A decoder/renderer
 * failure or a stall timeout recovers by reloading the slot from a fresh resolve, which
 * resets the decoder and may land on a different format family than the one that wedged.
 * The budget is per settle — swiping away and back starts a new one — because the ladder's
 * demoted retry can legitimately hand back the gated client when nothing else serves the
 * reel, and recovery must not loop on it.
 */
internal object ShortsRecoveryPolicy {
    const val MAX_ATTEMPTS_PER_SETTLE = 2

    fun shouldRecover(
        errorCode: Int,
        attemptsUsed: Int,
    ): Boolean =
        attemptsUsed < MAX_ATTEMPTS_PER_SETTLE &&
            errorCode in RECOVERABLE_ERROR_CODES

    private val RECOVERABLE_ERROR_CODES =
        setOf(
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_TIMEOUT,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        )

    /** Buffering with no position progress this long is a stall, not a slow start. */
    const val STALL_BUFFERING_MS = 8_000L

    /** READY, playWhenReady, not playing, position frozen this long is a wedge. */
    const val STALL_READY_FROZEN_MS = 5_000L

    /**
     * Whether the active reel is stalled and earns its one watchdog recovery for this
     * settle. A paused reel, a swap already fetching replacement URLs, and a settle
     * that already spent its recovery are all left alone.
     */
    fun isStalled(
        playbackState: Int,
        playWhenReady: Boolean,
        isPlaying: Boolean,
        stuckForMs: Long,
        swapInFlight: Boolean,
        alreadyRecoveredThisSettle: Boolean,
    ): Boolean {
        if (!playWhenReady || isPlaying || swapInFlight || alreadyRecoveredThisSettle) return false
        return when (playbackState) {
            Player.STATE_BUFFERING -> stuckForMs >= STALL_BUFFERING_MS
            Player.STATE_READY -> stuckForMs >= STALL_READY_FROZEN_MS
            else -> false
        }
    }

    /**
     * Whether preparing the short a slot already holds must reload it rather than resume it.
     * A healthy slot resumes instantly; a failed, errored or idle one only looks prepared —
     * setting playWhenReady on it plays nothing, which is why swiping back never recovered a
     * frozen reel. Changed URLs reload too, so a fresh resolve is never ignored.
     */
    fun shouldReloadSameVideo(
        failed: Boolean,
        hasPlayerError: Boolean,
        isIdle: Boolean,
        urlsChanged: Boolean,
    ): Boolean = failed || hasPlayerError || isIdle || urlsChanged
}
