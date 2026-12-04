package io.github.shivytyahoo.glidetube.player.state

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

class HdrBadgeVisibilityTest {
    // The holder gets a plain scope on the test scheduler (same pattern as
    // EqualizerRepositoryTest). Advancing time resumes the hide coroutine, but the resumed
    // work is only dispatched onto the test dispatcher, so every advanceTimeBy is followed
    // by runCurrent() to run it (same call order as AutoplayCountdownControllerTest) —
    // without that the badge never hides under virtual time.
    private fun TestScope.visibility() = HdrBadgeVisibility(CoroutineScope(StandardTestDispatcher(testScheduler)))

    @Test
    fun `HDR shows while playing and hides after four seconds`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS - 1)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
            advanceTimeBy(1)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }

    @Test
    fun `HDR 60fps badge shows and hides after four seconds`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR_60, playing = true)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR_60)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }

    @Test
    fun `SDR never shows a badge`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.NONE, playing = true)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }

    @Test
    fun `track change to HDR before playback starts shows nothing until playing`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = false)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
            visibility.onPlayingChanged(true)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
        }

    @Test
    fun `quality switch from SDR to HDR re-shows the badge`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.NONE, playing = true)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS)
            runCurrent()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }

    @Test
    fun `quality switch from HDR to SDR hides the badge at once`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
            visibility.onBadgeStateChanged(HdrBadgeState.NONE, playing = true)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }

    @Test
    fun `HDR to HDR 60fps switch updates the badge and restarts the timer`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            runCurrent()
            advanceTimeBy(HDR_BADGE_VISIBLE_MS - 1)
            runCurrent()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR_60, playing = true)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR_60)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS - 1)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR_60)
            advanceTimeBy(1)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }

    @Test
    fun `pause hides the badge and resume re-shows it briefly`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            visibility.onPlayingChanged(false)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
            visibility.onPlayingChanged(true)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }

    @Test
    fun `video change hides the badge and the next HDR video shows it again`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            visibility.onVideoChanged()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
        }

    @Test
    fun `toggle off hides the badge and blocks it until toggled back on`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
            visibility.setEnabled(false)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
            visibility.setEnabled(true)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.HDR)
            advanceTimeBy(HDR_BADGE_VISIBLE_MS)
            runCurrent()
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }

    @Test
    fun `toggle off while paused keeps the badge hidden on resume`() =
        runTest {
            val visibility = visibility()
            visibility.onBadgeStateChanged(HdrBadgeState.HDR, playing = true)
            visibility.onPlayingChanged(false)
            visibility.setEnabled(false)
            visibility.onPlayingChanged(true)
            assertThat(visibility.shownBadge.value).isEqualTo(HdrBadgeState.NONE)
        }
}
