package io.github.shivytyahoo.glidetube.ui.components.search

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.paging.SearchResultItem
import io.github.shivytyahoo.glidetube.data.paging.SearchShelfKind
import org.junit.Test

class SearchShortsMappingTest {
    @Test
    fun `shorts flatten out of shelves and flat results, de-duplicated`() {
        val items =
            listOf(
                SearchResultItem.VideoResult(video("a")),
                SearchResultItem.ShelfResult(
                    id = "shelf:0",
                    title = "Shorts",
                    kind = SearchShelfKind.SHORTS,
                    videos = listOf(video("b"), video("a"), video("c")),
                ),
                SearchResultItem.ShelfResult(
                    id = "shelf:1",
                    title = "Videos",
                    kind = SearchShelfKind.VIDEOS,
                    videos = listOf(video("d")),
                ),
            )

        assertThat(searchShortsVideos(items).map { it.id }).containsExactly("a", "b", "c").inOrder()
    }

    @Test
    fun `no shorts means an empty grid, not a crash`() {
        assertThat(searchShortsVideos(emptyList())).isEmpty()
    }

    private fun video(id: String) =
        Video(
            id = id,
            title = id,
            channelName = "Channel",
            channelId = "channel",
            thumbnailUrl = "thumbnail",
            duration = 60,
            viewCount = 1,
            uploadDate = "today",
        )
}
