package io.github.shivytyahoo.glidetube.player.tracker

import androidx.media3.common.Player
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WedgedPlaybackPolicyTest {
    private fun snapshot(
        playbackState: Int = Player.STATE_READY,
        hasCurrentVideo: Boolean = true,
        playWhenReady: Boolean = true,
        intentPlaying: Boolean = true,
        isLive: Boolean = false,
        positionMs: Long = 60_000L,
        durationMs: Long = 600_000L,
        suppressionReason: Int = Player.PLAYBACK_SUPPRESSION_REASON_NONE,
        idleForMs: Long = 0L,
        readyFrozenForMs: Long = 0L,
        endedForMs: Long = 0L,
        bufferingWithoutIntentForMs: Long = 0L,
    ) = WedgedPlaybackPolicy.Snapshot(
        playbackState = playbackState,
        hasCurrentVideo = hasCurrentVideo,
        playWhenReady = playWhenReady,
        intentPlaying = intentPlaying,
        isLive = isLive,
        positionMs = positionMs,
        durationMs = durationMs,
        suppressionReason = suppressionReason,
        idleForMs = idleForMs,
        readyFrozenForMs = readyFrozenForMs,
        endedForMs = endedForMs,
        bufferingWithoutIntentForMs = bufferingWithoutIntentForMs,
    )

    @Test
    fun `idle with a selected video and playback wanted is a wedge past the threshold`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(playbackState = Player.STATE_IDLE, idleForMs = WedgedPlaybackPolicy.IDLE_WEDGE_MS),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.IDLE_WITH_VIDEO)
    }

    @Test
    fun `a brief idle during a load is not a wedge`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(playbackState = Player.STATE_IDLE, idleForMs = WedgedPlaybackPolicy.IDLE_WEDGE_MS - 1),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.NONE)
    }

    @Test
    fun `idle with no video selected or no playback wanted is left alone`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(
                    playbackState = Player.STATE_IDLE,
                    hasCurrentVideo = false,
                    idleForMs = WedgedPlaybackPolicy.IDLE_WEDGE_MS * 2,
                ),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.NONE)
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(
                    playbackState = Player.STATE_IDLE,
                    intentPlaying = false,
                    idleForMs = WedgedPlaybackPolicy.IDLE_WEDGE_MS * 2,
                ),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.NONE)
    }

    @Test
    fun `ready and meant to play but frozen is a wedge`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(readyFrozenForMs = WedgedPlaybackPolicy.READY_FROZEN_WEDGE_MS),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.READY_FROZEN)
    }

    @Test
    fun `a paused or suppressed ready player is not frozen`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(
                    playWhenReady = false,
                    readyFrozenForMs = WedgedPlaybackPolicy.READY_FROZEN_WEDGE_MS * 2,
                ),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.NONE)
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(
                    suppressionReason = Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS,
                    readyFrozenForMs = WedgedPlaybackPolicy.READY_FROZEN_WEDGE_MS * 2,
                ),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.NONE)
    }

    @Test
    fun `ended far from the end with playback wanted is a false end`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(
                    playbackState = Player.STATE_ENDED,
                    endedForMs = WedgedPlaybackPolicy.FALSE_ENDED_WEDGE_MS,
                ),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.FALSE_ENDED)
    }

    @Test
    fun `a genuine end is never a wedge`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(
                    playbackState = Player.STATE_ENDED,
                    positionMs = 599_000L,
                    endedForMs = WedgedPlaybackPolicy.FALSE_ENDED_WEDGE_MS * 10,
                ),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.NONE)
    }

    @Test
    fun `buffering stuck after play intent was lost is a wedge`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(
                    playbackState = Player.STATE_BUFFERING,
                    playWhenReady = false,
                    bufferingWithoutIntentForMs = WedgedPlaybackPolicy.BUFFERING_WITHOUT_INTENT_WEDGE_MS,
                ),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.BUFFERING_WITHOUT_INTENT)
    }

    @Test
    fun `ordinary buffering with play intent is handled by the stall net, not the watchdog`() {
        assertThat(
            WedgedPlaybackPolicy.decide(
                snapshot(
                    playbackState = Player.STATE_BUFFERING,
                    playWhenReady = true,
                    bufferingWithoutIntentForMs = WedgedPlaybackPolicy.BUFFERING_WITHOUT_INTENT_WEDGE_MS * 2,
                ),
            ),
        ).isEqualTo(WedgedPlaybackPolicy.Wedge.NONE)
    }
}
