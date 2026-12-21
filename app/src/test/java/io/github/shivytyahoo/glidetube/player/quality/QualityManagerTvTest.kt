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
    fun `TV Auto ceiling is the display cap, anchor kept like Lite`() {
        val manager = manager()

        manager.setCurrentStream(av1(2160, 16_000_000))
        manager.applyStartLowConstraint(av1(2160, 16_000_000))

        // No app-side start-low ceiling on TV either: Media3's ABR picks the
        // start rung from the capped meter and climbs on its buffer gate.
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(2160)
    }

    @Test
    fun `phone start-low keeps the 2160p anchor`() {
        val manager = manager(isTelevision = false)

        manager.setCurrentStream(av1(2160, 16_000_000))
        manager.applyStartLowConstraint(av1(2160, 16_000_000))

        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(2160)
    }

    @Test
    fun `ladder climb is Media3 ABR only, app check moves nothing`() {
        val meter = FakeMeter(sustainedSampleCount = 5, sustainedBps = 50_000_000L)
        val manager = manager(meter)
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.isAdaptiveLadderActive = true

        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 65_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)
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

        // The ladder itself carries the top rung; the ABR climbs inside it.
        assertThat(ladder.map(VideoCodecUtils::qualityHeightFromStream)).contains(1440)
    }

    @Test
    fun `phone ladder climb is Media3 ABR only too`() {
        val manager = manager(isTelevision = false)
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.isAdaptiveLadderActive = true

        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 65_000L)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)
    }

    @Test
    fun `stall downgrade check never switches, ABR steps down inside ladder`() {
        val switches = mutableListOf<Int>()
        val manager =
            manager(
                onQualitySwitch = { stream, _ ->
                    switches += VideoCodecUtils.qualityHeightFromStream(stream)
                },
            )
        manager.setCurrentStream(vp9(1080, 4_500_000))

        manager.checkAdaptiveQualityDowngrade(forceCheck = true, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)
        manager.checkAdaptiveQualityDowngrade(forceCheck = false, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)

        assertThat(switches).isEmpty()
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(1080)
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
    fun `TV Auto anchor is not capped below the display`() {
        val manager = manager()
        manager.setCurrentStream(vp9(720, 2_500_000))
        manager.applyStartLowConstraint(vp9(720, 2_500_000))
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::qualityHeightFromStream)).isEqualTo(720)
    }

    @Test
    fun `repeated stall reports never switch quality`() {
        val switches = mutableListOf<Int>()
        val manager =
            manager(
                onQualitySwitch = { stream, _ ->
                    switches += VideoCodecUtils.qualityHeightFromStream(stream)
                },
            )
        manager.setCurrentStream(vp9(1080, 4_500_000))

        manager.checkAdaptiveQualityDowngrade(forceCheck = true, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)
        manager.checkAdaptiveQualityDowngrade(forceCheck = true, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)

        assertThat(switches).isEmpty()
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
