package io.github.shivytyahoo.glidetube.ui.screens.home.chips

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import org.junit.Test

class ChipResultCacheTest {
    private fun video(id: String) =
        Video(
            id = id,
            title = "Video $id",
            channelName = "Channel",
            channelId = "UC$id",
            thumbnailUrl = "",
            duration = 60,
            viewCount = 0L,
            uploadDate = "",
        )

    private fun feed(
        count: Int,
        from: Int = 0,
    ) = ChipFeed.Videos((from until from + count).map { video("v$it") })

    private fun chip(label: String) = HomeChip.Topic(label, params = "params-$label")

    @Test
    fun `a feed slides inside its per-feed window`() {
        val cache = ChipResultCache(maxEntries = 6, maxTotalVideos = 360, maxVideosPerFeed = 120)
        cache.put(chip("Music"), feed(200), now = 0L)

        val cached = cache.get(chip("Music"), now = 1L) as ChipFeed.Videos
        assertThat(cached.videos).hasSize(120)
        assertThat(cached.videos.first().id).isEqualTo("v80")
        assertThat(cached.videos.last().id).isEqualTo("v199")
    }

    @Test
    fun `the least recently used chip leaves past the entry cap`() {
        val cache = ChipResultCache(maxEntries = 2, maxTotalVideos = 1_000, maxVideosPerFeed = 300)
        cache.put(chip("A"), feed(1), now = 0L)
        cache.put(chip("B"), feed(1), now = 0L)
        cache.get(chip("A"), now = 1L)
        cache.put(chip("C"), feed(1), now = 2L)

        assertThat(cache.get(chip("A"), now = 3L)).isNotNull()
        assertThat(cache.get(chip("B"), now = 3L)).isNull()
        assertThat(cache.get(chip("C"), now = 3L)).isNotNull()
    }

    @Test
    fun `the total video cap evicts whole chips, never the one just stored`() {
        val cache = ChipResultCache(maxEntries = 6, maxTotalVideos = 150, maxVideosPerFeed = 120)
        cache.put(chip("A"), feed(100), now = 0L)
        cache.put(chip("B"), feed(100, from = 100), now = 1L)

        assertThat(cache.get(chip("A"), now = 2L)).isNull()
        assertThat(cache.get(chip("B"), now = 2L)).isNotNull()
    }

    @Test
    fun `an expired entry is evicted on read and swept on write`() {
        val cache = ChipResultCache()
        val music = chip("Music")
        cache.put(music, feed(1), now = 0L)

        assertThat(cache.get(music, now = music.ttlMs)).isNull()
        // The write sweep drops it even when nobody reads it again.
        cache.put(music, feed(1), now = 0L)
        cache.put(chip("News"), feed(1), now = music.ttlMs)
        assertThat(cache.get(music, now = music.ttlMs)).isNull()
    }

    @Test
    fun `replace bounds the feed without renewing its time to live`() {
        val cache = ChipResultCache(maxEntries = 6, maxTotalVideos = 360, maxVideosPerFeed = 10)
        val music = chip("Music")
        cache.put(music, feed(5), now = 0L)
        cache.replace(music, feed(50))

        val cached = cache.get(music, now = 1L) as ChipFeed.Videos
        assertThat(cached.videos).hasSize(10)
        assertThat(cache.get(music, now = music.ttlMs)).isNull()
    }

    @Test
    fun `shed keeps the selected chip unless critical`() {
        val cache = ChipResultCache()
        cache.put(chip("A"), feed(1), now = 0L)
        cache.put(chip("B"), feed(1), now = 0L)

        cache.shed(keepKey = chip("A").key, critical = false)
        assertThat(cache.get(chip("A"), now = 1L)).isNotNull()
        assertThat(cache.get(chip("B"), now = 1L)).isNull()

        cache.shed(keepKey = chip("A").key, critical = true)
        assertThat(cache.get(chip("A"), now = 1L)).isNull()
    }
}
