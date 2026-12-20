package io.github.shivytyahoo.glidetube.player.quality

import android.os.Handler
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.upstream.BandwidthMeter
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.player.config.VideoSizeCap
import io.github.shivytyahoo.glidetube.player.quality.LadderTestStreams.av1
import io.github.shivytyahoo.glidetube.player.quality.LadderTestStreams.h264
import io.github.shivytyahoo.glidetube.player.quality.LadderTestStreams.vp9
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import io.github.shivytyahoo.glidetube.player.stream.VideoCodecUtils
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import org.schabi.newpipe.extractor.stream.VideoStream

/**
 * The TV-only policy in [QualityManager]: the initial pick is capped at 1080p, climbs
 * to 1440p/2160p need the top-rung buffer plus five sustained samples, a decoder overload
 * lands on a known-good 1080p VP9/H.264 rung, and one stall episode is enough to step
 * down. Every test has its phone twin, which must keep the old behaviour.
 */
@UnstableApi
class QualityManagerTvTest {
    private class FakeMeter(
        var estimateBps: Long = 50_000_000L,
        override var sustainedSampleCount: Int = 0,
        override var sustainedBps: Long? = null,
    ) : BandwidthMeter,
        SustainedEvidenceSource {
        override fun getBitrateEstimate(): Long = estimateBps

        override fun getTimeToFirstByteEstimateUs(): Long = 0L

        override fun getTransferListener(): TransferListener? = null

        override fun addEventListener(
            handler: Handler,
            eventListener: BandwidthMeter.EventListener,
        ) {
        }

        override fun removeEventListener(eventListener: BandwidthMeter.EventListener) {}
    }

    private val streams =
        listOf(
            av1(2160, 16_000_000),
            vp9(2160, 14_000_000),
            vp9(1440, 8_000_000),
            av1(1440, 9_000_000),
            vp9(1080, 4_500_000),
            h264(1080, 5_000_000),
            av1(1080, 4_000_000),
            vp9(720, 2_500_000),
            h264(720, 2_800_000),
            vp9(480, 900_000),
        )

    private fun manager(
        meter: FakeMeter = FakeMeter(),
        isTelevision: Boolean = true,
        weakDevice: Boolean = false,
        onQualitySwitch: (VideoStream, Long) -> Unit = { _, _ -> },
    ): QualityManager {
        val manager =
            QualityManager(
                bandwidthMeter = meter,
                trackSelector = null,
                videoSizeCap = VideoSizeCap.UHD,
                stateFlow = MutableStateFlow(EnhancedPlayerState()),
                onQualitySwitch = onQualitySwitch,
                weakDevice = weakDevice,
                familyOrder = listOf("vp9", "h264", "av1"),
                tvMimeTypes = null,
                isTelevision = isTelevision,
            )
        manager.setAvailableStreams(streams)
        return manager
    }

    @Test
    fun `TV start-low caps a 2160p anchor at 1080p VP9`() {
        val manager = manager()

        manager.setCurrentStream(av1(2160, 16_000_000))
        manager.applyStartLowConstraint(av1(2160, 16_000_000))

        val current = manager.getCurrentStream()
        assertThat(current?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)
        assertThat(current?.let(VideoCodecUtils::codecKeyFromStream)).isEqualTo("vp9")
    }

    @Test
    fun `phone start-low keeps the 2160p anchor`() {
        val manager = manager(isTelevision = false)

        manager.setCurrentStream(av1(2160, 16_000_000))
        manager.applyStartLowConstraint(av1(2160, 16_000_000))

        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(2160)
    }

    @Test
    fun `TV climb to 1440p needs the top-rung buffer and five sustained samples`() {
        val meter = FakeMeter()
        val manager = manager(meter)
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.isAdaptiveLadderActive = true

        // The top-rung buffer banked, but no sustained evidence yet: stays at 1080p.
        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 30_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)

        // Five samples, but less than the top-rung buffer banked: still stays. The gate
        // must be reachable inside the low-RAM TV window, unlike the old sixty seconds.
        meter.sustainedSampleCount = 5
        meter.sustainedBps = 50_000_000L
        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 20_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)

        // Both: climbs to 1440p.
        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 30_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1440)
    }

    @Test
    fun `a small-heap TV is not trapped in the weak-device H264 ladder`() {
        // A 2 GB TV reports a small heap and counted as weak: Auto anchored in H.264
        // and topped out at 1080p. On TV the probed family order governs instead.
        val meter = FakeMeter(sustainedSampleCount = 5, sustainedBps = 50_000_000L)
        val manager = manager(meter, weakDevice = true)
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.isAdaptiveLadderActive = true

        val ladder = manager.adaptiveLadder(vp9(1080, 4_500_000))
        assertThat(ladder.map(VideoCodecUtils::qualityHeightFromStream)).contains(2160)

        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 30_000L)
        val current = manager.getCurrentStream()
        assertThat(current?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1440)
        assertThat(current?.let(VideoCodecUtils::codecKeyFromStream)).isEqualTo("vp9")
    }

    @Test
    fun `TV climb to 1440p needs sustained throughput covering the rung`() {
        val meter =
            FakeMeter(
                sustainedSampleCount = 5,
                // Below 1.5x the 1440p VP9 bitrate (8 Mbps): not enough for the rung.
                sustainedBps = 10_000_000L,
            )
        val manager = manager(meter)
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.isAdaptiveLadderActive = true

        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 65_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)
    }

    @Test
    fun `phone climb to 1440p needs only the thirty-second buffer gate`() {
        val manager = manager(isTelevision = false)
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.isAdaptiveLadderActive = true

        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 30_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1440)
    }

    @Test
    fun `TV decoder overload lands on 1080p VP9 instead of one rung down`() {
        var switchedTo: VideoStream? = null
        val manager = manager(onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(av1(2160, 16_000_000))

        assertThat(manager.onDecoderOverload(0L, "video", 60_000L)).isTrue()
        assertThat(switchedTo?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)
        assertThat(switchedTo?.let(VideoCodecUtils::codecKeyFromStream)).isEqualTo("vp9")
        assertThat(manager.decoderLimitedMaxHeight).isEqualTo(1080)
    }

    @Test
    fun `phone decoder overload steps down one rung to the lightest variant`() {
        var switchedTo: VideoStream? = null
        val manager = manager(isTelevision = false, onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(av1(2160, 16_000_000))

        assertThat(manager.onDecoderOverload(0L, "video", 60_000L)).isTrue()
        assertThat(switchedTo?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1440)
        assertThat(switchedTo?.let(VideoCodecUtils::codecKeyFromStream)).isEqualTo("vp9")
    }

    @Test
    fun `TV climb to 1080p needs sustained throughput covering the rung`() {
        val meter = FakeMeter(sustainedBps = 3_000_000L)
        val manager = manager(meter)
        manager.setCurrentStream(vp9(720, 2_500_000))
        manager.isAdaptiveLadderActive = true

        // Sustained throughput below 1.5x the 1080p VP9 bitrate: a burst must not climb.
        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 20_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(720)

        meter.sustainedBps = 20_000_000L
        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 20_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)
    }

    @Test
    fun `one TV stall episode switches once, not on every tracker tick`() {
        val switches = mutableListOf<Int>()
        val manager =
            manager(
                onQualitySwitch = { stream, _ ->
                    switches += VideoCodecUtils.qualityHeightFromStream(stream)
                },
            )
        manager.setCurrentStream(vp9(1080, 4_500_000))

        manager.checkAdaptiveQualityDowngrade(forceCheck = true, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)
        // The tracker re-reports the same stall a second later: the cooldown holds it.
        manager.checkAdaptiveQualityDowngrade(forceCheck = true, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)

        assertThat(switches).hasSize(1)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isLessThan(1080)
    }

    @Test
    fun `TV steps down after one buffering episode, phones after three`() {
        val tv = manager()
        tv.incrementBufferingCount()
        assertThat(tv.hasReachedBufferingThreshold()).isTrue()

        val phone = manager(isTelevision = false)
        phone.incrementBufferingCount()
        assertThat(phone.hasReachedBufferingThreshold()).isFalse()
        phone.incrementBufferingCount()
        assertThat(phone.hasReachedBufferingThreshold()).isFalse()
        phone.incrementBufferingCount()
        assertThat(phone.hasReachedBufferingThreshold()).isTrue()
    }
}
