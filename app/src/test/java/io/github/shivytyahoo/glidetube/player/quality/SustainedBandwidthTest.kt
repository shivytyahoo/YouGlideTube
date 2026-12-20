package io.github.shivytyahoo.glidetube.player.quality

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SustainedBandwidthTest {
    private val tracker = SustainedBandwidth()

    private fun sample(
        mbps: Long,
        elapsedMs: Long = 1_000L,
    ) {
        tracker.recordSample(mbps * 1_000_000L / 8L * elapsedMs / 1_000L, elapsedMs)
    }

    @Test
    fun `no sustained value until enough samples exist`() {
        sample(2)
        sample(2)

        assertThat(tracker.sustainedBps).isNull()
    }

    @Test
    fun `a burst sample cannot move the median`() {
        sample(172)
        sample(2)
        sample(2)
        sample(2)

        assertThat(tracker.sustainedBps).isEqualTo(2_000_000L)
    }

    @Test
    fun `the window only keeps recent samples`() {
        sample(2)
        sample(2)
        sample(2)
        sample(20)
        sample(20)
        sample(20)
        sample(20)
        sample(20)

        assertThat(tracker.sustainedBps).isEqualTo(20_000_000L)
    }

    @Test
    fun `degenerate samples are ignored`() {
        tracker.recordSample(0, 1_000L)
        tracker.recordSample(1_000L, 0L)
        sample(2)
        sample(2)
        sample(2)

        assertThat(tracker.sustainedBps).isEqualTo(2_000_000L)
    }

    @Test
    fun `tiny and instant samples are ignored`() {
        // A 100 KB segment and a 10 ms burst both read as huge throughput; neither
        // may enter the estimate.
        tracker.recordSample(100 * 1024L, 10L)
        tracker.recordSample(10 * 1024 * 1024L, 10L)
        tracker.recordSample(100 * 1024L, 1_000L)
        assertThat(tracker.sampleCount).isEqualTo(0)

        sample(2)
        sample(2)
        sample(2)
        assertThat(tracker.sustainedBps).isEqualTo(2_000_000L)
    }

    @Test
    fun `the estimate is capped at 60 Mbps`() {
        sample(200)
        sample(200)
        sample(200)

        assertThat(tracker.sustainedBps).isEqualTo(60_000_000L)
    }

    @Test
    fun `a TV tracker needs five samples before the median is trusted`() {
        val tvTracker = SustainedBandwidth(minSamples = 5)
        // One second at 2 Mbps is 250,000 bytes; the tracker turns bytes + time back into bps.
        val twoMbpsBytes = 2_000_000L / 8L

        tvTracker.recordSample(twoMbpsBytes, 1_000L)
        tvTracker.recordSample(twoMbpsBytes, 1_000L)
        tvTracker.recordSample(twoMbpsBytes, 1_000L)
        tvTracker.recordSample(twoMbpsBytes, 1_000L)
        assertThat(tvTracker.sampleCount).isEqualTo(4)
        assertThat(tvTracker.sustainedBps).isNull()

        tvTracker.recordSample(twoMbpsBytes, 1_000L)
        assertThat(tvTracker.sampleCount).isEqualTo(5)
        assertThat(tvTracker.sustainedBps).isEqualTo(2_000_000L)
    }
}
