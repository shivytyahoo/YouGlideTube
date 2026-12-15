package io.github.shivytyahoo.glidetube.ui.tv.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Pins the TV resize frame: every mode, for 16:9, 4:3, vertical and ultrawide video on a
 * 1920x1080 screen. Fit and zoom to fill are identical for a 16:9 video on a 16:9 screen by
 * definition — that is why the 2x step is the only one that can ever show a difference there.
 */
class TvResizeFrameTest {
    @Test
    fun `fit frames the video inside the screen`() {
        assertThat(tvResizeFrame(TV_RESIZE_FIT, 16f / 9f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1080))
        assertThat(tvResizeFrame(TV_RESIZE_FIT, 4f / 3f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1440, 1080))
        assertThat(tvResizeFrame(TV_RESIZE_FIT, 9f / 16f, 1920, 1080))
            .isEqualTo(TvResizeFrame(608, 1080))
        assertThat(tvResizeFrame(TV_RESIZE_FIT, 21f / 9f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 823))
    }

    @Test
    fun `zoom to fill covers the screen and crops the rest`() {
        assertThat(tvResizeFrame(TV_RESIZE_ZOOM_FILL, 16f / 9f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1080))
        assertThat(tvResizeFrame(TV_RESIZE_ZOOM_FILL, 4f / 3f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1440))
        assertThat(tvResizeFrame(TV_RESIZE_ZOOM_FILL, 9f / 16f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 3413))
        assertThat(tvResizeFrame(TV_RESIZE_ZOOM_FILL, 21f / 9f, 1920, 1080))
            .isEqualTo(TvResizeFrame(2520, 1080))
    }

    @Test
    fun `two x is exactly twice the fit frame`() {
        assertThat(tvResizeFrame(TV_RESIZE_2X, 16f / 9f, 1920, 1080))
            .isEqualTo(TvResizeFrame(3840, 2160))
        assertThat(tvResizeFrame(TV_RESIZE_2X, 4f / 3f, 1920, 1080))
            .isEqualTo(TvResizeFrame(2880, 2160))
        assertThat(tvResizeFrame(TV_RESIZE_2X, 9f / 16f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1216, 2160))
        assertThat(tvResizeFrame(TV_RESIZE_2X, 21f / 9f, 1920, 1080))
            .isEqualTo(TvResizeFrame(3840, 1646))
    }

    @Test
    fun `stretch fills the screen whatever the video aspect`() {
        assertThat(tvResizeFrame(TV_RESIZE_STRETCH, 16f / 9f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1080))
        assertThat(tvResizeFrame(TV_RESIZE_STRETCH, 4f / 3f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1080))
        assertThat(tvResizeFrame(TV_RESIZE_STRETCH, 9f / 16f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1080))
        assertThat(tvResizeFrame(TV_RESIZE_STRETCH, 21f / 9f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1080))
    }

    @Test
    fun `the frame follows the container, not just 1080p`() {
        assertThat(tvResizeFrame(TV_RESIZE_FIT, 4f / 3f, 1280, 720))
            .isEqualTo(TvResizeFrame(960, 720))
        assertThat(tvResizeFrame(TV_RESIZE_ZOOM_FILL, 4f / 3f, 1280, 720))
            .isEqualTo(TvResizeFrame(1280, 960))
        assertThat(tvResizeFrame(TV_RESIZE_2X, 4f / 3f, 1280, 720))
            .isEqualTo(TvResizeFrame(1920, 1440))
    }

    @Test
    fun `zoom to fill is a cover scale from the real screen and video size`() {
        // Square and 4:3 on a 4K screen, ultrawide on 720p: the frame keeps the video's
        // aspect exactly (never stretched), covers both screen axes, and touches the
        // screen exactly on one axis — the smallest crop that fills.
        val cases =
            listOf(
                Triple(1f, 3840, 2160),
                Triple(4f / 3f, 3840, 2160),
                Triple(9f / 16f, 3840, 2160),
                Triple(21f / 9f, 1280, 720),
                Triple(16f / 9f, 1280, 720),
                Triple(1f, 1920, 1080),
            )
        for ((aspect, screenWidth, screenHeight) in cases) {
            val frame = tvResizeFrame(TV_RESIZE_ZOOM_FILL, aspect, screenWidth, screenHeight)
            assertThat(frame.width).isAtLeast(screenWidth)
            assertThat(frame.height).isAtLeast(screenHeight)
            assertThat(frame.width == screenWidth || frame.height == screenHeight).isTrue()
            assertThat(frame.width.toFloat() / frame.height).isWithin(0.01f).of(aspect)
        }
        assertThat(tvResizeFrame(TV_RESIZE_ZOOM_FILL, 1f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1920))
        assertThat(tvResizeFrame(TV_RESIZE_FIT, 1f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1080, 1080))
    }

    @Test
    fun `an unknown aspect or mode falls back to fit`() {
        assertThat(tvResizeFrame(TV_RESIZE_FIT, 0f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1080))
        assertThat(tvResizeFrame(TV_RESIZE_FIT, -2f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1920, 1080))
        assertThat(tvResizeFrame(7, 4f / 3f, 1920, 1080))
            .isEqualTo(TvResizeFrame(1440, 1080))
    }

    @Test
    fun `an empty container yields an empty frame`() {
        assertThat(tvResizeFrame(TV_RESIZE_FIT, 16f / 9f, 0, 0))
            .isEqualTo(TvResizeFrame(0, 0))
        assertThat(tvResizeFrame(TV_RESIZE_2X, 16f / 9f, 0, 1080))
            .isEqualTo(TvResizeFrame(0, 1080))
    }
}
