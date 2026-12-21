package io.github.shivytyahoo.glidetube.ui.screens.home

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import org.junit.Test

class TvHomeShelfGroupingTest {
    @Test
    fun `a video run is one shelf holding the whole run, so Right can scroll it`() {
        val items = tvHomeShelfItems(rows(videos(10)))

        assertThat(items).hasSize(1)
        val shelves = items.filterIsInstance<TvHomeShelfItem.Videos>()
        assertThat(shelves.map { it.videos.map { video -> video.id } })
            .containsExactly(listOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9"))
        assertThat(shelves.map { it.isFirst }).containsExactly(true)
    }

    @Test
    fun `a shelf key is not a video id, so the grid prefetch ignores it`() {
        val items = tvHomeShelfItems(rows(videos(5)))

        assertThat(items.map { it.key }).containsExactly("tv_shelf:0")
        assertThat(items.map { it.key }).containsNoneOf("0", "1", "2", "3", "4")
    }

    @Test
    fun `a shelf key names its ordinal, so appending a page keeps it stable`() {
        val before = tvHomeShelfItems(rows(videos(5))).map { it.key }
        val after = tvHomeShelfItems(rows(videos(8))).map { it.key }

        assertThat(after).containsExactlyElementsIn(before)
    }

    @Test
    fun `a bare feed chunks into shelves the remote can move down through`() {
        val items = tvHomeShelfItems(rows(videos(60)))

        val shelves = items.filterIsInstance<TvHomeShelfItem.Videos>()
        assertThat(shelves.map { it.videos.size })
            .containsExactly(TV_SHELF_CHUNK_VIDEOS, TV_SHELF_CHUNK_VIDEOS, 60 - 2 * TV_SHELF_CHUNK_VIDEOS)
            .inOrder()
        assertThat(items.map { it.key }).containsExactly("tv_shelf:0", "tv_shelf:1", "tv_shelf:2").inOrder()
        assertThat(shelves.flatMap { it.videos.map { video -> video.id } })
            .containsExactlyElementsIn((0 until 60).map { it.toString() })
    }

    @Test
    fun `trimming the head past the retained cap keeps every shelf key`() {
        // The TV trim drops the head once the retained window passes its cap; the videos
        // in each chunk shift, but no shelf may be rebuilt around a new head video.
        val before = tvHomeShelfItems(rows(videos(140))).map { it.key }
        val after = tvHomeShelfItems(rows(videos(140).drop(30))).map { it.key }

        assertThat(after).containsExactlyElementsIn(before.take(after.size))
        assertThat(after.first()).isEqualTo("tv_shelf:0")
    }

    @Test
    fun `full-width rows split the run and keep their own shelves`() {
        val rows =
            rows(videos(3)) +
                listOf(HomeFeedRow.ContinueWatching) +
                rows(videos(3).map { it.copy(id = "x${it.id}") })

        val items = tvHomeShelfItems(rows)

        assertThat(items.map { it.key }).containsExactly("tv_shelf:0", "continue_watching_shelf", "tv_shelf:1").inOrder()
        assertThat(items.filterIsInstance<TvHomeShelfItem.Videos>().map { it.isFirst })
            .containsExactly(true, false)
            .inOrder()
    }

    @Test
    fun `the TV rows bound the first shelf, then the shelves, then a continuation`() {
        val feed = videos(20)
        val rows =
            homeFeedRows(feed, columns = TV_FIRST_RUN_VIDEOS, showContinueWatching = true, showShorts = true)
        val items = tvHomeShelfItems(rows)

        assertThat(items.map { it.key })
            .containsExactly(
                "tv_shelf:0",
                "continue_watching_shelf",
                "shorts_shelf",
                "tv_shelf:1",
            ).inOrder()
        val shelves = items.filterIsInstance<TvHomeShelfItem.Videos>()
        assertThat(shelves.map { it.isFirst }).containsExactly(true, false).inOrder()
        assertThat(shelves.map { it.videos.size })
            .containsExactly(TV_FIRST_RUN_VIDEOS, 20 - TV_FIRST_RUN_VIDEOS)
            .inOrder()

        // A prefetched page appends to the continuation under the same key, so the row
        // the remote is scrolling simply gets longer.
        val grown =
            tvHomeShelfItems(
                homeFeedRows(videos(44), columns = TV_FIRST_RUN_VIDEOS, showContinueWatching = true, showShorts = true),
            )
        assertThat(grown.first().key).isEqualTo("tv_shelf:0")
        assertThat(grown.filterIsInstance<TvHomeShelfItem.Videos>().map { it.videos.size })
            .containsExactly(TV_FIRST_RUN_VIDEOS, TV_SHELF_CHUNK_VIDEOS, 44 - TV_FIRST_RUN_VIDEOS - TV_SHELF_CHUNK_VIDEOS)
            .inOrder()
        assertThat(grown.filterIsInstance<TvHomeShelfItem.Videos>().last().key)
            .isEqualTo("tv_shelf:2")
    }

    @Test
    fun `no rows means no shelves`() {
        assertThat(tvHomeShelfItems(emptyList())).isEmpty()
    }

    @Test
    fun `three large cards and their gutters fill the row exactly`() {
        val cardWidth = tvShelfCardWidth(rowWidth = 816.dp, cardsPerRow = 3, cardSpacing = 24.dp)

        assertThat(cardWidth).isEqualTo(256.dp)
        assertThat(cardWidth * 3 + 24.dp * 2).isEqualTo(816.dp)
    }

    @Test
    fun `the shelf viewport is the furthest visible video`() {
        val indexById = mapOf("a" to 2, "b" to 5, "c" to 9)

        assertThat(tvShelfLastVisibleIndex(listOf("a", "b"), indexById)).isEqualTo(5)
        assertThat(tvShelfLastVisibleIndex(listOf("c", "missing", "a"), indexById)).isEqualTo(9)
        assertThat(tvShelfLastVisibleIndex(listOf("missing"), indexById)).isEqualTo(-1)
        assertThat(tvShelfLastVisibleIndex(emptyList(), indexById)).isEqualTo(-1)
    }

    @Test
    fun `only the focused shelf reports the viewport`() {
        assertThat(tvShelfReportsViewport(ordinal = 0, focusedOrdinal = null)).isTrue()
        assertThat(tvShelfReportsViewport(ordinal = 1, focusedOrdinal = null)).isFalse()
        assertThat(tvShelfReportsViewport(ordinal = 0, focusedOrdinal = 2)).isFalse()
        assertThat(tvShelfReportsViewport(ordinal = 2, focusedOrdinal = 2)).isTrue()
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
