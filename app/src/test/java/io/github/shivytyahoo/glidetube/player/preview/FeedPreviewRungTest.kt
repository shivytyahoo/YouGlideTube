package io.github.shivytyahoo.glidetube.player.preview

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FeedPreviewRungTest {
    @Test
    fun `a rung at or below 480 is preferred`() {
        val heights = listOf(1080, 720, 480, 360)
        assertThat(FeedPreviewController.tvPreviewRungIndex(heights)).isEqualTo(2)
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
