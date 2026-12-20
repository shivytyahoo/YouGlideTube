package io.github.shivytyahoo.glidetube.player.preview

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FeedPreviewRungTest {
    @Test
    fun `the lightest preferred rung wins`() {
        val heights = listOf(1080, 720, 480, 360)
        assertThat(FeedPreviewController.tvPreviewRungIndex(heights)).isEqualTo(3)
    }

    @Test
    fun `720 is allowed when nothing smaller exists`() {
        assertThat(FeedPreviewController.tvPreviewRungIndex(listOf(2160, 1080, 720))).isEqualTo(2)
    }

    @Test
    fun `above the hard cap there is no preview rung`() {
        assertThat(FeedPreviewController.tvPreviewRungIndex(listOf(2160, 1080))).isNull()
        assertThat(FeedPreviewController.tvPreviewRungIndex(emptyList())).isNull()
    }
}
