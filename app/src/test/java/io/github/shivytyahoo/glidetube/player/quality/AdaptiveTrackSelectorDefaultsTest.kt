package io.github.shivytyahoo.glidetube.player.quality

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.player.config.VideoSizeCap
import io.github.shivytyahoo.glidetube.player.config.adaptiveTrackSelectorDefaults
import org.junit.Test

@UnstableApi
class AdaptiveTrackSelectorDefaultsTest {
    private fun manualLivePick(): DefaultTrackSelector.Parameters.Builder =
        DefaultTrackSelector.Parameters
            .Builder()
            .setMinVideoSize(0, 143)
            .setMaxVideoSize(Int.MAX_VALUE, 144)
            .setForceHighestSupportedBitrate(true)

    @Test
    fun `defaults keep the heap cap`() {
        val params = adaptiveTrackSelectorDefaults(manualLivePick(), VideoSizeCap(1920, 1080)).build()

        assertThat(params.maxVideoWidth).isEqualTo(1920)
        assertThat(params.maxVideoHeight).isEqualTo(1080)
    }

    @Test
    fun `defaults keep the 4K cap on a large heap`() {
        val params = adaptiveTrackSelectorDefaults(manualLivePick(), VideoSizeCap.UHD).build()

        assertThat(params.maxVideoWidth).isEqualTo(3840)
        assertThat(params.maxVideoHeight).isEqualTo(2160)
    }

    @Test
    fun `defaults lift the manual floor and forced bitrate`() {
        val params = adaptiveTrackSelectorDefaults(manualLivePick(), VideoSizeCap.UHD).build()

        assertThat(params.minVideoHeight).isEqualTo(0)
        assertThat(params.forceHighestSupportedBitrate).isFalse()
    }

    @Test
    fun `defaults put back the screen viewport a local file cleared`() {
        val afterLocalFile = manualLivePick().clearViewportSizeConstraints()

        val params = adaptiveTrackSelectorDefaults(afterLocalFile, VideoSizeCap.UHD).build()

        assertThat(params.isViewportSizeLimitedByPhysicalDisplaySize).isTrue()
    }

    @Test
    fun `a TV that hardware-decodes 2160p is not capped to 1080p`() {
        // The 2 GB TV combination: a low-RAM device cap, but a real 2160p decoder. Auto
        // must be allowed to climb to 2160p, unconstrained by a 1080p UI display mode.
        val cap =
            VideoSizeCap.resolve(
                deviceCap = VideoSizeCap(1920, 1080),
                isTv = true,
                supports2160Decode = true,
                supports8kDecode = false,
            )
        assertThat(cap.maxWidth).isEqualTo(3840)
        assertThat(cap.maxHeight).isEqualTo(2160)
        assertThat(cap.constrainToViewport).isFalse()

        val params = adaptiveTrackSelectorDefaults(manualLivePick(), cap).build()
        assertThat(params.maxVideoHeight).isEqualTo(2160)
        assertThat(params.isViewportSizeLimitedByPhysicalDisplaySize).isFalse()
    }

    @Test
    fun `a low-RAM phone and a TV without 2160p decode keep the device cap`() {
        assertThat(
            VideoSizeCap.resolve(VideoSizeCap(1920, 1080), isTv = false, supports2160Decode = true, supports8kDecode = false),
        ).isEqualTo(VideoSizeCap(1920, 1080))
        assertThat(
            VideoSizeCap.resolve(VideoSizeCap(1920, 1080), isTv = true, supports2160Decode = false, supports8kDecode = false),
        ).isEqualTo(VideoSizeCap(1920, 1080))
    }

    @Test
    fun `only the low-RAM flag caps the device, never the memory class`() {
        // A small memory class alone must not cap Auto: the display viewport bounds a
        // phone, and the decoder probe bounds a TV.
        assertThat(VideoSizeCap.forDeviceClass(isLowRamDevice = true)).isEqualTo(VideoSizeCap(1920, 1080))
        assertThat(VideoSizeCap.forDeviceClass(isLowRamDevice = false)).isEqualTo(VideoSizeCap.UHD)
    }

    @Test
    fun `defaults select one adaptive set across mixed mime types, AAC preferred`() {
        val params = adaptiveTrackSelectorDefaults(manualLivePick(), VideoSizeCap.UHD).build()

        assertThat(params.allowVideoMixedMimeTypeAdaptiveness).isTrue()
        assertThat(params.allowMultipleAdaptiveSelections).isFalse()
        assertThat(params.preferredAudioMimeTypes).containsExactly("audio/mp4a-latm")
        assertThat(params.minVideoWidth).isEqualTo(0)
        assertThat(params.minVideoHeight).isEqualTo(0)
    }
}
