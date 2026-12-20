package io.github.shivytyahoo.glidetube.data.repository

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import org.junit.Test

class PlaylistCompleteCacheTest {
    private fun page(
        title: String,
        videos: Int,
    ) = RemotePlaylistPage(
        title = title,
        ownerName = null,
        ownerId = null,
        description = "",
        thumbnailUrl = "",
        videos =
            (1..videos).map { index ->
                Video(
                    id = "$title-$index",
                    title = title,
                    channelName = "",
                    channelId = "",
                    thumbnailUrl = "",
                    duration = 0,
                    viewCount = 0L,
                    uploadDate = "",
                )
            },
        continuation = "next",
    )

    @Test
    fun `expired entries are evicted on read and on write`() {
        val cache = PlaylistCompleteCache(maxEntries = 4, maxTotalVideos = 100, ttlMs = 1_000)
        cache.put("a", page("a", 2), nowMs = 0)
        assertThat(cache.get("a", nowMs = 999)).isNotNull()
        assertThat(cache.get("a", nowMs = 1_000)).isNull()
        assertThat(cache.size()).isEqualTo(0)

        cache.put("b", page("b", 2), nowMs = 0)
        cache.put("c", page("c", 2), nowMs = 2_000)
        assertThat(cache.get("b", nowMs = 2_000)).isNull()
        assertThat(cache.get("c", nowMs = 2_000)).isNotNull()
    }

    @Test
    fun `least recently used entries leave until the entry cap holds`() {
        val cache = PlaylistCompleteCache(maxEntries = 2, maxTotalVideos = 100, ttlMs = 10_000)
        cache.put("a", page("a", 1), nowMs = 0)
        cache.put("b", page("b", 1), nowMs = 1)
        // Reading "a" makes "b" the least recently used.
        assertThat(cache.get("a", nowMs = 2)).isNotNull()
        cache.put("c", page("c", 1), nowMs = 3)
        assertThat(cache.get("b", nowMs = 4)).isNull()
        assertThat(cache.get("a", nowMs = 4)).isNotNull()
        assertThat(cache.get("c", nowMs = 4)).isNotNull()
    }

    @Test
    fun `total video budget evicts older playlists and refuses one oversized list`() {
        val cache = PlaylistCompleteCache(maxEntries = 10, maxTotalVideos = 10, ttlMs = 10_000)
        cache.put("a", page("a", 6), nowMs = 0)
        cache.put("b", page("b", 6), nowMs = 1)
        assertThat(cache.get("a", nowMs = 2)).isNull()
        assertThat(cache.totalVideos()).isEqualTo(6)

        cache.put("huge", page("huge", 11), nowMs = 3)
        assertThat(cache.get("huge", nowMs = 4)).isNull()
        assertThat(cache.get("b", nowMs = 4)).isNotNull()
    }

    @Test
    fun `shed keeps the freshest entry and critical shed clears all`() {
        val cache = PlaylistCompleteCache(maxEntries = 4, maxTotalVideos = 100, ttlMs = 10_000)
        cache.put("a", page("a", 30), nowMs = 0)
        cache.put("b", page("b", 30), nowMs = 1)
        cache.shed(critical = false, nowMs = 2)
        assertThat(cache.size()).isEqualTo(1)
        assertThat(cache.get("b", nowMs = 3)).isNotNull()

        cache.shed(critical = true, nowMs = 4)
        assertThat(cache.size()).isEqualTo(0)
    }
}
