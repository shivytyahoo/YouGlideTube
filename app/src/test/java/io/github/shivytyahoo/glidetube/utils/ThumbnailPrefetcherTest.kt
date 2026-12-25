package io.github.shivytyahoo.glidetube.utils

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import org.junit.Test

class ThumbnailPrefetcherTest {
    private fun video(id: String) =
        Video(
            id = id,
            title = "t-$id",
            channelName = "c",
            channelId = "ch",
            thumbnailUrl = "",
            duration = 60,
            viewCount = 1,
            uploadDate = "today",
        )

    @Test
    fun `first screen is never warmed and the window is capped at two screens`() {
        val videos = (0 until 100).map { video("v$it") }
        val targets = ThumbnailPrefetcher.selectPrefetchTargets(videos, alreadyWarmed = emptySet())
        assertThat(targets.map { it.id })
            .containsExactlyElementsIn((48 until 72).map { "v$it" })
            .inOrder()
    }

    @Test
    fun `a short feed warms nothing`() {
        val videos = (0 until 48).map { video("v$it") }
        assertThat(ThumbnailPrefetcher.selectPrefetchTargets(videos, alreadyWarmed = emptySet())).isEmpty()
    }

    @Test
    fun `already warmed videos are skipped, not warmed twice`() {
        val videos = (0 until 80).map { video("v$it") }
        val warmed = (48 until 56).map { "v$it" }.toSet()
        val targets = ThumbnailPrefetcher.selectPrefetchTargets(videos, alreadyWarmed = warmed)
        assertThat(targets.map { it.id })
            .containsExactlyElementsIn((56 until 80).map { "v$it" })
            .inOrder()
    }

    @Test
    fun `a feed just past the first screen warms only its tail`() {
        val videos = (0 until 56).map { video("v$it") }
        val targets = ThumbnailPrefetcher.selectPrefetchTargets(videos, alreadyWarmed = emptySet())
        assertThat(targets.map { it.id })
            .containsExactlyElementsIn((48 until 56).map { "v$it" })
            .inOrder()
    }

    @Test
    fun `the window follows the policy constants`() {
        assertThat(TvMemoryPolicy.TV_THUMBNAIL_PREFETCH_FIRST_SCREEN).isEqualTo(48)
        assertThat(TvMemoryPolicy.TV_THUMBNAIL_PREFETCH_MAX).isEqualTo(24)
    }

    @Test
    fun `warmed ids are capped with the eldest evicted`() {
        val warmed = ThumbnailPrefetcher.boundedWarmedIds(cap = 3)
        warmed.addAll(listOf("a", "b", "c", "d"))
        assertThat(warmed).containsExactly("b", "c", "d")
        assertThat(ThumbnailPrefetcher.MAX_WARMED_THUMBNAIL_IDS).isEqualTo(240)
    }
}
