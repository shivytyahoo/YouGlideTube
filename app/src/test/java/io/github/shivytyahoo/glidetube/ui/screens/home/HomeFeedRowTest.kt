package io.github.shivytyahoo.glidetube.ui.screens.home

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import org.junit.Test

class HomeFeedRowTest {
    @Test
    fun `the shelves follow exactly one full first row`() {
        val rows = homeFeedRows(videos(7), columns = 3, showContinueWatching = true, showShorts = true)

        assertThat(rows.map { it.key })
            .containsExactly("0", "1", "2", "continue_watching_shelf", "shorts_shelf", "3", "4", "5", "6")
            .inOrder()
        assertThat(rows.map { it.spansRow }.count { it }).isEqualTo(2)
    }

    @Test
    fun `a phone puts the shelves after the first card`() {
        val rows = homeFeedRows(videos(3), columns = 1, showContinueWatching = false, showShorts = true)

        assertThat(rows.map { it.key }).containsExactly("0", "shorts_shelf", "1", "2").inOrder()
    }

    @Test
    fun `fewer videos than a row still place the shelves after them`() {
        val rows = homeFeedRows(videos(2), columns = 3, showContinueWatching = true, showShorts = false)

        assertThat(rows.map { it.key }).containsExactly("0", "1", "continue_watching_shelf").inOrder()
    }

    @Test
    fun `an unbounded column count keeps one endless run before the shelves`() {
        // TV passes Int.MAX_VALUE: the Recommended shelf holds the whole feed and keeps
        // growing as pages append, instead of stopping at one grid row of cards.
        val rows =
            homeFeedRows(videos(20), columns = Int.MAX_VALUE, showContinueWatching = true, showShorts = true)

        assertThat(rows.map { it.key })
            .containsExactlyElementsIn((0 until 20).map { "$it" } + listOf("continue_watching_shelf", "shorts_shelf"))
            .inOrder()
    }

    @Test
    fun `no videos means no shelves`() {
        assertThat(homeFeedRows(emptyList(), columns = 3, showContinueWatching = true, showShorts = true)).isEmpty()
    }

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
