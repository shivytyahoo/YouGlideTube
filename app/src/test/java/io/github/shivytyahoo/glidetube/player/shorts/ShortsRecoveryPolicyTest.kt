package io.github.shivytyahoo.glidetube.player.shorts

import androidx.media3.common.PlaybackException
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
    fun `a decoder failure does not burn the recovery budget`() {
        assertFalse(
            ShortsRecoveryPolicy.shouldRecover(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                attemptsUsed = 0,
            ),
        )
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
