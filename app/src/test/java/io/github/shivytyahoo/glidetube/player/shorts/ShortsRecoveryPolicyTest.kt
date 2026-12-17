package io.github.shivytyahoo.glidetube.player.shorts

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsRecoveryPolicyTest {
    @Test
    fun `an HTTP refusal earns a fresh resolve`() {
        assertTrue(
            ShortsRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                attemptsUsed = 0,
            ),
        )
    }

    @Test
    fun `recovery stops after the per-settle budget`() {
        assertTrue(
            ShortsRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                attemptsUsed = ShortsRecoveryPolicy.MAX_ATTEMPTS_PER_SETTLE - 1,
            ),
        )
        assertFalse(
            ShortsRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                attemptsUsed = ShortsRecoveryPolicy.MAX_ATTEMPTS_PER_SETTLE,
            ),
        )
    }

    @Test
    fun `a decoder failure earns a bounded reload`() {
        assertTrue(
            ShortsRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                attemptsUsed = 0,
            ),
        )
        assertTrue(
            ShortsRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_TIMEOUT,
                attemptsUsed = 0,
            ),
        )
        assertFalse(
            ShortsRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                attemptsUsed = ShortsRecoveryPolicy.MAX_ATTEMPTS_PER_SETTLE,
            ),
        )
        assertFalse(
            ShortsRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
                attemptsUsed = 0,
            ),
        )
    }

    @Test
    fun `a stuck buffering or ready reel is stalled only past its threshold`() {
        fun stalled(
            state: Int,
            stuckForMs: Long,
            playWhenReady: Boolean = true,
            isPlaying: Boolean = false,
            swapInFlight: Boolean = false,
            alreadyRecovered: Boolean = false,
        ) = ShortsRecoveryPolicy.isStalled(
            playbackState = state,
            playWhenReady = playWhenReady,
            isPlaying = isPlaying,
            stuckForMs = stuckForMs,
            swapInFlight = swapInFlight,
            alreadyRecoveredThisSettle = alreadyRecovered,
        )

        assertFalse(stalled(Player.STATE_BUFFERING, ShortsRecoveryPolicy.STALL_BUFFERING_MS - 1))
        assertTrue(stalled(Player.STATE_BUFFERING, ShortsRecoveryPolicy.STALL_BUFFERING_MS))
        assertFalse(stalled(Player.STATE_READY, ShortsRecoveryPolicy.STALL_READY_FROZEN_MS - 1))
        assertTrue(stalled(Player.STATE_READY, ShortsRecoveryPolicy.STALL_READY_FROZEN_MS))
        // Paused, playing, swap in flight, and spent-per-settle are never stalls.
        assertFalse(stalled(Player.STATE_BUFFERING, 60_000, playWhenReady = false))
        assertFalse(stalled(Player.STATE_READY, 60_000, isPlaying = true))
        assertFalse(stalled(Player.STATE_BUFFERING, 60_000, swapInFlight = true))
        assertFalse(stalled(Player.STATE_BUFFERING, 60_000, alreadyRecovered = true))
        assertFalse(stalled(Player.STATE_IDLE, 60_000))
    }

    @Test
    fun `a healthy slot resumes without reloading`() {
        assertFalse(
            ShortsRecoveryPolicy.shouldReloadSameVideo(
                failed = false,
                hasPlayerError = false,
                isIdle = false,
                urlsChanged = false,
            ),
        )
    }

    @Test
    fun `a failed errored idle or re-resolved slot reloads`() {
        assertTrue(
            ShortsRecoveryPolicy.shouldReloadSameVideo(
                failed = true,
                hasPlayerError = false,
                isIdle = false,
                urlsChanged = false,
            ),
        )
        assertTrue(
            ShortsRecoveryPolicy.shouldReloadSameVideo(
                failed = false,
                hasPlayerError = true,
                isIdle = false,
                urlsChanged = false,
            ),
        )
        assertTrue(
            ShortsRecoveryPolicy.shouldReloadSameVideo(
                failed = false,
                hasPlayerError = false,
                isIdle = true,
                urlsChanged = false,
            ),
        )
        assertTrue(
            ShortsRecoveryPolicy.shouldReloadSameVideo(
                failed = false,
                hasPlayerError = false,
                isIdle = false,
                urlsChanged = true,
            ),
        )
    }
}
