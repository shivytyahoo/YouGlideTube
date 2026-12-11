package io.github.shivytyahoo.glidetube.ui.screens.home

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import org.junit.Test

class TvHomeShelfGroupingTest {
    @Test
    fun `video runs chunk into shelves of four with the first titled`() {
        val items = tvHomeShelfItems(rows(videos(10)), cardsPerShelf = 4)

        assertThat(items).hasSize(3)
        val shelves = items.filterIsInstance<TvHomeShelfItem.Videos>()
        assertThat(shelves.map { it.videos.map { video -> video.id } })
            .containsExactly(listOf("0", "1", "2", "3"), listOf("4", "5", "6", "7"), listOf("8", "9"))
            .inOrder()
        assertThat(shelves.map { it.showTitle }).containsExactly(true, false, false).inOrder()
    }

    @Test
    fun `a shelf key is its last video id, so the viewport prefetch still sees it`() {
        val items = tvHomeShelfItems(rows(videos(5)), cardsPerShelf = 4)

        assertThat(items.map { it.key }).containsExactly("3", "4").inOrder()
    }

    @Test
    fun `full-width rows split the run and keep their own shelves`() {
        val rows =
            rows(videos(3)) +
                listOf(HomeFeedRow.ContinueWatching) +
                rows(videos(3).map { it.copy(id = "x${it.id}") })

        val items = tvHomeShelfItems(rows, cardsPerShelf = 4)

        assertThat(items.map { it.key }).containsExactly("2", "continue_watching_shelf", "x2").inOrder()
        assertThat(items.filterIsInstance<TvHomeShelfItem.Videos>().map { it.showTitle })
            .containsExactly(true, false)
            .inOrder()
    }

    @Test
    fun `no rows means no shelves`() {
        assertThat(tvHomeShelfItems(emptyList(), cardsPerShelf = 4)).isEmpty()
    }

    private fun rows(videos: List<Video>): List<HomeFeedRow> = videos.map(HomeFeedRow::VideoCard)

    private fun videos(count: Int) =
        List(count) { index ->
            Video(
                id = "$index",
                title = "$index",
                channelName = "Channel",
                channelId = "channel",
                thumbnailUrl = "thumbnail",
                duration = 60,
                viewCount = 1,
                uploadDate = "today",
            )
        }
}
