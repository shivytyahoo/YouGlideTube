package io.github.shivytyahoo.glidetube.player.config

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.player.config.DeviceCapabilities.CodecFamilyProbe
import org.junit.Test

/**
 * The TV codec order is a pure ranking over hardware probes: families a hardware decoder
 * sustains at 2160p60 lead, VP9 leads H.264 leads AV1 among them, and a family that
 * decodes nothing is left out. The probes themselves need a codec list, so they are
 * injected here and the ranking is tested without Android.
 */
class TvCodecOrderTest {
    private fun probe(
        decodes2160p60: Boolean = true,
        decodes2160p30: Boolean = true,
        maxHeight: Int = 2160,
    ) = CodecFamilyProbe(decodes2160p60, decodes2160p30, maxHeight)

    @Test
    fun `when every family manages 2160p60 VP9 leads H264 leads AV1`() {
        val order =
            DeviceCapabilities.orderCodecFamilies(
                mapOf(
                    "av1" to probe(),
                    "vp9" to probe(),
                    "h264" to probe(),
                    "hevc" to probe(),
                    "vp8" to probe(maxHeight = 1080),
                ),
            )

        assertThat(order).containsExactly("vp9", "h264", "av1", "hevc", "vp8").inOrder()
    }

    @Test
    fun `a family that only manages 2160p30 ranks below every 2160p60 family`() {
        val order =
            DeviceCapabilities.orderCodecFamilies(
                mapOf(
                    "av1" to probe(decodes2160p60 = false),
                    "vp9" to probe(),
                    "h264" to probe(),
                ),
            )

        assertThat(order).containsExactly("vp9", "h264", "av1").inOrder()
    }

    @Test
    fun `a taller 30fps-only family still ranks below a shorter 60fps family`() {
        val order =
            DeviceCapabilities.orderCodecFamilies(
                mapOf(
                    "av1" to probe(decodes2160p60 = false, maxHeight = 2160),
                    "h264" to probe(maxHeight = 1080),
                ),
            )

        assertThat(order).containsExactly("h264", "av1").inOrder()
    }

    @Test
    fun `a family that decodes nothing is left out`() {
        val order =
            DeviceCapabilities.orderCodecFamilies(
                mapOf(
                    "av1" to probe(decodes2160p60 = false, decodes2160p30 = false, maxHeight = 0),
                    "vp9" to probe(),
                    "h264" to probe(),
                ),
            )

        assertThat(order).containsExactly("vp9", "h264").inOrder()
    }

    @Test
    fun `no probes means no order`() {
        assertThat(DeviceCapabilities.orderCodecFamilies(emptyMap())).isEmpty()
    }
}
