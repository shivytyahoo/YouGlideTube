package io.github.shivytyahoo.glidetube.player.tracker

import androidx.media3.common.Player

/**
 * Playback states that produce no error and no progress, and so used to sit stopped until the
 * app was restarted. The tracker measures how long each state has held; this policy decides
 * when it has held long enough to be a wedge rather than a slow load, a pause, or a genuine
 * end of the video.
 */
internal object WedgedPlaybackPolicy {
    enum class Wedge {
        NONE,

        /** IDLE with a video selected and playback wanted: nothing is loaded or prepared. */
        IDLE_WITH_VIDEO,

        /** READY and meant to be playing, but the position has not moved. */
        READY_FROZEN,

        /** ENDED far from the end of the video, with playback still wanted. */
        FALSE_ENDED,

        /** BUFFERING at a stuck position after playWhenReady was lost. */
        BUFFERING_WITHOUT_INTENT,
    }

    data class Snapshot(
        val playbackState: Int,
        val hasCurrentVideo: Boolean,
        val playWhenReady: Boolean,
        val intentPlaying: Boolean,
        val isLive: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val suppressionReason: Int,
        val idleForMs: Long,
        val readyFrozenForMs: Long,
        val endedForMs: Long,
        val bufferingWithoutIntentForMs: Long,
    )

    // A load, an extraction, or a surface swap all pass through IDLE briefly; only a video
    // still IDLE well past that, with playback wanted, has nothing coming to rescue it.
    const val IDLE_WEDGE_MS = 6_000L

    // A playing position moves every tick, even at the slowest playback speed. Eight seconds
    // of READY without movement is a frozen renderer or clock, not a slow device.
    const val READY_FROZEN_WEDGE_MS = 8_000L

    // A genuine end is handled at once by looping or advancing; an ENDED state still sitting
    // far from the end seconds later was never acted on.
    const val FALSE_ENDED_WEDGE_MS = 3_000L
    const val FALSE_ENDED_MARGIN_MS = 15_000L

    // Buffering without play intent only wedges when the position is also stuck; the tracker
    // accumulates this timer only while both hold.
    const val BUFFERING_WITHOUT_INTENT_WEDGE_MS = 10_000L

    fun decide(snapshot: Snapshot): Wedge =
        when {
            !snapshot.hasCurrentVideo -> Wedge.NONE

            snapshot.playbackState == Player.STATE_IDLE &&
                snapshot.intentPlaying &&
                snapshot.idleForMs >= IDLE_WEDGE_MS -> Wedge.IDLE_WITH_VIDEO

            snapshot.playbackState == Player.STATE_READY &&
                snapshot.playWhenReady &&
                !snapshot.isLive &&
                snapshot.suppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
                (snapshot.durationMs <= 0L || snapshot.positionMs < snapshot.durationMs - READY_FROZEN_END_MARGIN_MS) &&
                snapshot.readyFrozenForMs >= READY_FROZEN_WEDGE_MS -> Wedge.READY_FROZEN

            snapshot.playbackState == Player.STATE_ENDED &&
                snapshot.intentPlaying &&
                !snapshot.isLive &&
                snapshot.durationMs > 0L &&
                snapshot.positionMs < snapshot.durationMs - FALSE_ENDED_MARGIN_MS &&
                snapshot.endedForMs >= FALSE_ENDED_WEDGE_MS -> Wedge.FALSE_ENDED

            snapshot.playbackState == Player.STATE_BUFFERING &&
                !snapshot.playWhenReady &&
                snapshot.bufferingWithoutIntentForMs >= BUFFERING_WITHOUT_INTENT_WEDGE_MS -> Wedge.BUFFERING_WITHOUT_INTENT

            else -> Wedge.NONE
        }

    // The last moments of a video can sit READY at a still position while the end is being
    // handled; that is not a freeze.
    private const val READY_FROZEN_END_MARGIN_MS = 2_000L
}
