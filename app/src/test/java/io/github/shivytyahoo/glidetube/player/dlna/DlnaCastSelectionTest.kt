package io.github.shivytyahoo.glidetube.player.dlna

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.shorts.reelAudioFormat
import io.github.shivytyahoo.glidetube.data.shorts.reelVideoFormat
import org.junit.Test

class DlnaCastSelectionTest {
    private val avc1080 =
        reelVideoFormat(
            itag = 137,
            mimeType = "video/mp4; codecs=\"avc1.640028\"",
            width = 1920,
            height = 1080,
            bitrate = 4_500_000,
        )
    private val avc1080Heavy = avc1080.copy(itag = 299, bitrate = 8_000_000, averageBitrate = 8_000_000)
    private val avc2160 =
        reelVideoFormat(
            itag = 401,
            mimeType = "video/mp4; codecs=\"avc1.640033\"",
            width = 3840,
            height = 2160,
            bitrate = 18_000_000,
        )
    private val avc360 =
        reelVideoFormat(
            itag = 134,
            mimeType = "video/mp4; codecs=\"avc1.4d401e\"",
            width = 640,
            height = 360,
            bitrate = 500_000,
        )
    private val vp9At1080 =
        reelVideoFormat(
            itag = 248,
            mimeType = "video/webm; codecs=\"vp9\"",
            width = 1920,
            height = 1080,
            bitrate = 2_500_000,
        )

    @Test
    fun `cast variants are AVC only, capped at 1080p, lightest copy per height`() {
        val variants = DlnaCastManager.selectCastVariants(listOf(avc2160, vp9At1080, avc1080Heavy, avc360, avc1080))

        assertThat(variants.map { it.height }).containsExactly(1080, 360).inOrder()
        assertThat(variants.first().bitrate).isEqualTo(4_500_000)
        assertThat(variants.first().codec).isEqualTo("avc1.640028")
    }

    @Test
    fun `a ladder above the cap keeps its smallest rung`() {
        val variants = DlnaCastManager.selectCastVariants(listOf(avc2160))

        assertThat(variants.map { it.height }).containsExactly(2160)
    }

    @Test
    fun `cast audio is the original AAC, never Opus or a dub`() {
        val opus =
            reelAudioFormat(
                itag = 251,
                mimeType = "audio/webm; codecs=\"opus\"",
                bitrate = 160_000,
                trackId = "en.4",
                audioIsDefault = true,
            )
        val aac =
            reelAudioFormat(itag = 140, bitrate = 128_000, trackId = "en.4", audioIsDefault = true)
        val dubAac =
            reelAudioFormat(itag = 141, bitrate = 256_000, trackId = "fr.3", audioIsDefault = false)

        assertThat(DlnaCastManager.selectCastAudioFormat(listOf(opus, dubAac, aac))).isEqualTo(aac)
        assertThat(DlnaCastManager.selectCastAudioFormat(listOf(opus))).isNull()
    }

    @Test
    fun `only muxed or HLS urls may cast alone, never a video-only rung`() {
        assertThat(DlnaCastManager.isCastableFallbackUrl("https://example.invalid/live.m3u8")).isTrue()
        assertThat(
            DlnaCastManager.isCastableFallbackUrl("https://rr1.googlevideo.com/videoplayback?itag=22&mime=video/mp4"),
        ).isTrue()
        assertThat(
            DlnaCastManager.isCastableFallbackUrl("https://rr1.googlevideo.com/videoplayback?itag=137&mime=video/mp4"),
        ).isFalse()
        assertThat(DlnaCastManager.isCastableFallbackUrl("https://rr1.googlevideo.com/videoplayback?expire=1")).isFalse()
        assertThat(DlnaCastManager.isCastableFallbackUrl("local://video/1")).isFalse()
        assertThat(DlnaCastManager.isCastableFallbackUrl("")).isFalse()
    }
}
