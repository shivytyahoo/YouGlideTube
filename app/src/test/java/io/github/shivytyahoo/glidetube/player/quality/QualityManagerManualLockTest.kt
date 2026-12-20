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
 * The manual quality lock in [QualityManager]: while a manual quality is set, no
 * automatic path — stall step-down, periodic bandwidth check, decoder overload, or
 * codec fallback — moves the rung down, and the player keeps buffering and retrying
 * at the picked rung instead. The same paths still step down in Auto mode, and a
 * manual pick pins the rung it resolves to.
 */
@UnstableApi
class QualityManagerManualLockTest {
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

    /** A ladder with no 1440p rung, for the manual-pick fallback tests. */
    private val sparseStreams =
        listOf(
            av1(2160, 16_000_000),
            vp9(1080, 4_500_000),
            vp9(720, 2_500_000),
            vp9(480, 900_000),
        )

    private fun manager(
        meter: FakeMeter = FakeMeter(),
        isTelevision: Boolean = false,
        streams: List<VideoStream> = this.streams,
        onQualitySwitch: (VideoStream, Long) -> Unit = { _, _ -> },
    ): QualityManager {
        val manager =
            QualityManager(
                bandwidthMeter = meter,
                trackSelector = null,
                videoSizeCap = VideoSizeCap.UHD,
                stateFlow = MutableStateFlow(EnhancedPlayerState()),
                onQualitySwitch = onQualitySwitch,
                weakDevice = false,
                familyOrder = listOf("vp9", "h264", "av1"),
                tvMimeTypes = null,
                isTelevision = isTelevision,
            )
        manager.setAvailableStreams(streams)
        return manager
    }

    private fun height(stream: VideoStream?): Int? = stream?.let(VideoCodecUtils::qualityHeightFromStream)

    @Test
    fun `manual stall step-down is a no-op on phones`() {
        var switchedTo: VideoStream? = null
        val manager = manager(FakeMeter(estimateBps = 1_000_000L), onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.setManualMode(1080)
        repeat(3) { manager.incrementBufferingCount() }
        assertThat(manager.hasReachedBufferingThreshold()).isTrue()

        manager.checkAdaptiveQualityDowngrade(forceCheck = true, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)

        assertThat(switchedTo).isNull()
        assertThat(height(manager.getCurrentStream())).isEqualTo(1080)
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
        assertThat(manager.isAdaptiveQualityEnabled).isFalse()
    }

    @Test
    fun `manual stall step-down is a no-op on TV after one episode`() {
        var switchedTo: VideoStream? = null
        val manager =
            manager(
                FakeMeter(estimateBps = 1_000_000L),
                isTelevision = true,
                onQualitySwitch = { stream, _ -> switchedTo = stream },
            )
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.setManualMode(1080)
        manager.incrementBufferingCount()
        assertThat(manager.hasReachedBufferingThreshold()).isTrue()

        manager.checkAdaptiveQualityDowngrade(forceCheck = true, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)

        assertThat(switchedTo).isNull()
        assertThat(height(manager.getCurrentStream())).isEqualTo(1080)
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
    }

    @Test
    fun `manual periodic bandwidth check never steps down`() {
        var switchedTo: VideoStream? = null
        val manager = manager(FakeMeter(estimateBps = 1_000_000L), onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.setManualMode(1080)

        manager.checkAdaptiveQualityDowngrade(forceCheck = false, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)

        assertThat(switchedTo).isNull()
        assertThat(height(manager.getCurrentStream())).isEqualTo(1080)
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
    }

    @Test
    fun `manual upgrade check never raises the pin`() {
        var switchedTo: VideoStream? = null
        val manager = manager(onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.setManualMode(1080)
        manager.isAdaptiveLadderActive = true

        manager.checkAdaptiveQualityUpgrade(0L, bufferedAheadMs = 65_000L)

        assertThat(switchedTo).isNull()
        assertThat(height(manager.getCurrentStream())).isEqualTo(1080)
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
    }

    @Test
    fun `auto stall still steps down on a collapsed link`() {
        var switchedTo: VideoStream? = null
        val manager = manager(FakeMeter(estimateBps = 1_000_000L), onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(vp9(1080, 4_500_000))

        manager.checkAdaptiveQualityDowngrade(forceCheck = true, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)

        assertThat(height(switchedTo)).isEqualTo(480)
        assertThat(height(manager.getCurrentStream())).isEqualTo(480)
    }

    @Test
    fun `auto periodic bandwidth check still steps down on a collapsed link`() {
        var switchedTo: VideoStream? = null
        val manager = manager(FakeMeter(estimateBps = 1_000_000L), onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(vp9(1080, 4_500_000))

        manager.checkAdaptiveQualityDowngrade(forceCheck = false, currentPosition = 0L, videoId = "video", bufferedAheadMs = 0L)

        assertThat(height(switchedTo)).isEqualTo(480)
        assertThat(height(manager.getCurrentStream())).isEqualTo(480)
    }

    @Test
    fun `manual decoder overload is a no-op on TV`() {
        var switchedTo: VideoStream? = null
        val manager = manager(isTelevision = true, onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(av1(2160, 16_000_000))
        manager.setManualMode(2160)

        assertThat(manager.onDecoderOverload(0L, "video", 60_000L)).isFalse()
        assertThat(switchedTo).isNull()
        assertThat(height(manager.getCurrentStream())).isEqualTo(2160)
        assertThat(manager.manualQualityHeight).isEqualTo(2160)
        assertThat(manager.decoderLimitedMaxHeight).isNull()
    }

    @Test
    fun `manual decoder overload is a no-op on phones`() {
        var switchedTo: VideoStream? = null
        val manager = manager(onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(av1(2160, 16_000_000))
        manager.setManualMode(2160)

        assertThat(manager.onDecoderOverload(0L, "video", 60_000L)).isFalse()
        assertThat(switchedTo).isNull()
        assertThat(height(manager.getCurrentStream())).isEqualTo(2160)
        assertThat(manager.decoderLimitedMaxHeight).isNull()
    }

    @Test
    fun `manual pick pins the rung`() {
        var switchedTo: VideoStream? = null
        val manager = manager(onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(vp9(720, 2_500_000))

        assertThat(manager.switchQualityByHeight(1080, 0L)).isTrue()
        assertThat(manager.isAdaptiveQualityEnabled).isFalse()
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
        assertThat(height(manager.getCurrentStream())).isEqualTo(1080)
        assertThat(height(switchedTo)).isEqualTo(1080)
    }

    @Test
    fun `manual pick falls back to the tallest rung at or below the request`() {
        val manager = manager(streams = sparseStreams)
        manager.setCurrentStream(vp9(720, 2_500_000))

        assertThat(manager.switchQualityByHeight(1440, 0L)).isTrue()
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
        assertThat(height(manager.getCurrentStream())).isEqualTo(1080)
    }

    @Test
    fun `manual pick below every rung falls back to the lowest rung`() {
        val manager = manager(streams = sparseStreams)
        manager.setCurrentStream(vp9(720, 2_500_000))

        assertThat(manager.switchQualityByHeight(144, 0L)).isTrue()
        assertThat(manager.manualQualityHeight).isEqualTo(480)
        assertThat(height(manager.getCurrentStream())).isEqualTo(480)
    }

    @Test
    fun `manual pick with no working stream leaves the mode untouched`() {
        val manager = manager(streams = emptyList())

        assertThat(manager.switchQualityByHeight(1080, 0L)).isFalse()
        assertThat(manager.isAdaptiveQualityEnabled).isTrue()
        assertThat(manager.manualQualityHeight).isNull()
    }

    @Test
    fun `the requested height survives the effective clamp and the next video`() {
        val manager = manager(streams = sparseStreams)
        manager.setCurrentStream(vp9(720, 2_500_000))

        // 4320p requested on a video that tops out at 2160p: 2160p plays, 4320p stays asked.
        assertThat(manager.switchQualityByHeight(4320, 0L)).isTrue()
        assertThat(manager.manualQualityHeight).isEqualTo(2160)
        assertThat(manager.requestedManualHeight).isEqualTo(4320)

        manager.resetForNewVideo()
        assertThat(manager.manualQualityHeight).isNull()
        assertThat(manager.requestedManualHeight).isEqualTo(4320)
        assertThat(height(manager.resolveRequestedManualStream())).isEqualTo(2160)

        // Choosing Auto is the only thing that clears the request.
        manager.switchQualityByHeight(0, 0L)
        assertThat(manager.requestedManualHeight).isNull()
        assertThat(manager.resolveRequestedManualStream()).isNull()
    }

    @Test
    fun `switching from manual to Auto re-enables adaptation`() {
        val manager = manager()
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.setManualMode(1080)

        assertThat(manager.switchQualityByHeight(0, 0L)).isTrue()
        assertThat(manager.isAdaptiveQualityEnabled).isTrue()
        assertThat(manager.manualQualityHeight).isNull()
    }

    @Test
    fun `switching between manual rungs works`() {
        val manager = manager()
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.setManualMode(1080)

        assertThat(manager.switchQualityByHeight(720, 0L)).isTrue()
        assertThat(manager.manualQualityHeight).isEqualTo(720)
        assertThat(height(manager.getCurrentStream())).isEqualTo(720)
    }

    @Test
    fun `re-tapping the pinned rung is a no-op`() {
        var switchedTo: VideoStream? = null
        val manager = manager(onQualitySwitch = { stream, _ -> switchedTo = stream })
        manager.setCurrentStream(vp9(1080, 4_500_000))
        manager.setManualMode(1080)

        assertThat(manager.switchQualityByHeight(1080, 0L)).isFalse()
        assertThat(switchedTo).isNull()
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
    }

    @Test
    fun `codec fallback keeps the manual height when the same rung exists`() {
        var switchedTo: VideoStream? = null
        val manager =
            manager(
                streams = listOf(av1(1080, 4_000_000), vp9(1080, 4_500_000), vp9(720, 2_500_000)),
                onQualitySwitch = { stream, _ -> switchedTo = stream },
            )
        manager.setCurrentStream(av1(1080, 4_000_000))
        manager.setManualMode(1080)

        assertThat(manager.fallbackToAlternateCodec(0L)).isTrue()
        assertThat(height(manager.getCurrentStream())).isEqualTo(1080)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::codecKeyFromStream)).isEqualTo("vp9")
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
        assertThat(height(switchedTo)).isEqualTo(1080)
    }

    @Test
    fun `codec fallback does not drop a manual rung when no same-height codec exists`() {
        val manager =
            manager(
                streams = listOf(av1(1080, 4_000_000), vp9(720, 2_500_000)),
            )
        val current = av1(1080, 4_000_000)
        manager.setCurrentStream(current)
        manager.setManualMode(1080)

        assertThat(manager.fallbackToAlternateCodec(0L)).isFalse()
        assertThat(height(manager.getCurrentStream())).isEqualTo(1080)
        assertThat(manager.getCurrentStream()?.let(VideoCodecUtils::codecKeyFromStream)).isEqualTo("av1")
        assertThat(manager.manualQualityHeight).isEqualTo(1080)
        assertThat(manager.hasStreamFailed(current.getContent())).isFalse()
    }

    @Test
    fun `codec fallback still drops a rung in Auto mode`() {
        var switchedTo: VideoStream? = null
        val manager =
            manager(
                streams = listOf(av1(1080, 4_000_000), vp9(720, 2_500_000)),
                onQualitySwitch = { stream, _ -> switchedTo = stream },
            )
        manager.setCurrentStream(av1(1080, 4_000_000))

        assertThat(manager.fallbackToAlternateCodec(0L)).isTrue()
        assertThat(height(manager.getCurrentStream())).isEqualTo(720)
        assertThat(height(switchedTo)).isEqualTo(720)
    }
}
