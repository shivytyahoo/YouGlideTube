package io.github.shivytyahoo.glidetube.player.quality

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.player.quality.LadderTestStreams.av1
import io.github.shivytyahoo.glidetube.player.quality.LadderTestStreams.h264
import io.github.shivytyahoo.glidetube.player.quality.LadderTestStreams.vp9
import io.github.shivytyahoo.glidetube.player.stream.VideoCodecUtils
import org.junit.Test

class AdaptiveLadderTest {
    private fun heights(rungs: List<org.schabi.newpipe.extractor.stream.VideoStream>) = rungs.map(VideoCodecUtils::qualityHeightFromStream)

    @Test
    fun `a ladder holds every height across families, lightest bitrate first`() {
        val anchor = h264(720, 2_500_000)
        val streams = listOf(h264(1080, 4_500_000), anchor, h264(360, 700_000), vp9(480, 900_000))

        val rungs = AdaptiveLadder.rungs(anchor, streams)

        assertThat(heights(rungs)).containsExactly(360, 480, 720, 1080).inOrder()
        assertThat(VideoCodecUtils.codecKeyFromStream(rungs[1])).isEqualTo("vp9")
    }

    @Test
    fun `HDR and SDR never share a ladder`() {
        val anchor = vp9(720, 2_000_000)
        val streams = listOf(anchor, vp9(1080, 3_500_000), vp9(1080, 5_000_000, hdr = true), vp9(480, 900_000, hdr = true))

        val rungs = AdaptiveLadder.rungs(anchor, streams)

        assertThat(heights(rungs)).containsExactly(720, 1080).inOrder()
        assertThat(rungs.none(AdaptiveLadder::isHighBitDepth)).isTrue()
    }

    @Test
    fun `streams without byte ranges are left out`() {
        val anchor = h264(720, 2_500_000)

        val rungs = AdaptiveLadder.rungs(anchor, listOf(anchor, h264(1080, 4_500_000, ranged = false)))

        assertThat(rungs).isEmpty()
    }

    @Test
    fun `one height keeps its lightest bitrate copy`() {
        val anchor = h264(720, 2_500_000)
        val richer = h264(720, 2_900_000)

        val rungs = AdaptiveLadder.rungs(anchor, listOf(anchor, richer, h264(360, 700_000)))

        assertThat(rungs.last()).isSameInstanceAs(anchor)
    }

    @Test
    fun `one variant per rung, lightest family first`() {
        val streams = listOf(h264(720, 2_500_000), h264(360, 700_000), vp9(720, 2_000_000), vp9(360, 600_000))

        val pinned = AdaptiveLadder.forPreload(streams[0], streams, null)
        assertThat(heights(pinned)).containsExactly(360, 720).inOrder()
        assertThat(pinned.map(VideoCodecUtils::codecKeyFromStream)).containsExactly("vp9", "vp9").inOrder()
        val rungs = AdaptiveLadder.forPreload(null, streams, "vp9")
        assertThat(heights(rungs)).containsExactly(360, 720).inOrder()
    }

    @Test
    fun `the TV hardware family order picks the rung variant`() {
        val streams = listOf(av1(720, 900_000), h264(720, 2_500_000), av1(360, 400_000), h264(360, 700_000))

        val rungs =
            AdaptiveLadder.rungs(
                streams[1],
                streams,
                familyOrder = listOf("h264", "vp9", "av1"),
            )

        assertThat(rungs.map(VideoCodecUtils::codecKeyFromStream)).containsExactly("h264", "h264").inOrder()
    }

    @Test
    fun `HDR drops to the SDR sibling on a display without HDR`() {
        val anchor = vp9(720, 3_000_000, hdr = true)
        val streams = listOf(anchor, vp9(1080, 5_000_000, hdr = true), vp9(720, 2_000_000), vp9(1080, 3_500_000))

        val dropped = AdaptiveLadder.rungs(anchor, streams, displaySupportsHdr = false)
        assertThat(dropped.none(AdaptiveLadder::isHighBitDepth)).isTrue()
        assertThat(heights(dropped)).containsExactly(720, 1080).inOrder()

        val kept = AdaptiveLadder.rungs(anchor, streams, displaySupportsHdr = true)
        assertThat(kept.all(AdaptiveLadder::isHighBitDepth)).isTrue()

        // No SDR sibling: the HDR ladder stays rather than leaving nothing to play.
        val onlyHdr = AdaptiveLadder.rungs(anchor, listOf(anchor, vp9(1080, 5_000_000, hdr = true)), displaySupportsHdr = false)
        assertThat(onlyHdr.all(AdaptiveLadder::isHighBitDepth)).isTrue()
    }

    @Test
    fun `a weak device prefers H264 rungs but keeps heights only another family has`() {
        val streams = listOf(av1(1080, 1_500_000), av1(720, 900_000), h264(720, 2_500_000), h264(360, 700_000))

        val rungs = AdaptiveLadder.forPreload(null, streams, "av1", weakDevice = true)
        // Rungs sort by bitrate for the manifest; every height survives.
        assertThat(heights(rungs)).containsExactly(360, 1080, 720).inOrder()
        assertThat(VideoCodecUtils.codecKeyFromStream(rungs[1])).isEqualTo("av1")
        assertThat(VideoCodecUtils.codecKeyFromStream(rungs[2])).isEqualTo("h264")

        val preferred = AdaptiveLadder.forPreload(null, streams, "av1")
        assertThat(preferred.map(VideoCodecUtils::codecKeyFromStream)).containsExactly("h264", "av1", "av1").inOrder()
    }
}
