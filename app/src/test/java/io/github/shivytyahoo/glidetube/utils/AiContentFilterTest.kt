package io.github.shivytyahoo.glidetube.utils

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityPost
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItem
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedShelf
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.PollChoice
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.PostAttachment
import org.junit.Test

class AiContentFilterTest {
    private fun video(
        id: String,
        isAiDisclosed: Boolean = false,
    ) = Video(
        id = id,
        title = "t-$id",
        channelName = "c",
        channelId = "ch",
        thumbnailUrl = "",
        duration = 60,
        viewCount = 1,
        uploadDate = "today",
        isAiDisclosed = isAiDisclosed,
    )

    @Test
    fun `on, an AI-disclosed video is hidden`() {
        val videos = listOf(video("plain"), video("ai", isAiDisclosed = true))
        assertThat(videos.withoutAiDisclosed(true).map { it.id }).containsExactly("plain")
    }

    @Test
    fun `on, a video with unknown AI status keeps showing`() {
        val videos = listOf(video("plain"), video("unknown"))
        assertThat(videos.withoutAiDisclosed(true).map { it.id }).containsExactly("plain", "unknown")
    }

    @Test
    fun `off, everything shows including AI-disclosed videos`() {
        val videos = listOf(video("plain"), video("ai", isAiDisclosed = true))
        assertThat(videos.withoutAiDisclosed(false)).isSameInstanceAs(videos)
    }

    private fun post(
        id: String,
        attachment: PostAttachment? = null,
    ) = FeedItem.PostItem(
        CommunityPost(
            id = id,
            authorName = "c",
            authorAvatarUrl = "",
            text = "t-$id",
            attachment = attachment,
            likeCountText = "",
            commentCountText = "",
            commentEndpointParams = null,
            publishedTimeText = "today",
        ),
    )

    @Test
    fun `on, a post sharing an AI-disclosed video is hidden`() {
        val items =
            listOf(
                post("plain"),
                post("ai", PostAttachment.SharedVideo(video("ai", isAiDisclosed = true))),
            )
        assertThat(items.withoutAiDisclosed(true)).containsExactly(post("plain"))
    }

    @Test
    fun `on, a text post with no attachment keeps showing`() {
        val items = listOf(post("text"))
        assertThat(items.withoutAiDisclosed(true)).containsExactly(post("text"))
    }

    @Test
    fun `on, an image post keeps showing`() {
        val items = listOf(post("image", PostAttachment.Images(listOf("https://example.invalid/i.jpg"))))
        assertThat(items.withoutAiDisclosed(true)).containsExactly(items.single())
    }

    @Test
    fun `on, a poll post keeps showing`() {
        val poll = PostAttachment.Poll(choices = listOf(PollChoice("a"), PollChoice("b")), totalVotesText = "2 votes")
        val items = listOf(post("poll", poll))
        assertThat(items.withoutAiDisclosed(true)).containsExactly(items.single())
    }

    @Test
    fun `on, a post sharing a non-AI video keeps showing`() {
        val items = listOf(post("shared", PostAttachment.SharedVideo(video("v"))))
        assertThat(items.withoutAiDisclosed(true)).containsExactly(items.single())
    }

    @Test
    fun `off, a post sharing an AI-disclosed video shows`() {
        val items = listOf(post("ai", PostAttachment.SharedVideo(video("ai", isAiDisclosed = true))))
        assertThat(items.withoutAiDisclosed(false)).isSameInstanceAs(items)
    }

    @Test
    fun `on, a shelf left with only an AI post is dropped`() {
        val shelves =
            listOf(
                FeedShelf(
                    id = "ai-posts",
                    items = listOf(post("ai", PostAttachment.SharedVideo(video("ai", isAiDisclosed = true)))),
                ),
                FeedShelf(id = "kept", items = listOf(post("text"))),
            )
        val kept = shelves.withoutAiDisclosed(true)
        assertThat(kept.map { it.id }).containsExactly("kept")
    }

    @Test
    fun `on, a feed drops AI videos and Shorts but keeps playlists`() {
        val items =
            listOf(
                FeedItem.VideoItem(video("v")),
                FeedItem.VideoItem(video("ai", isAiDisclosed = true)),
                FeedItem.ShortItem(video("s", isAiDisclosed = true)),
            )
        val kept = items.withoutAiDisclosed(true)
        assertThat(kept).hasSize(1)
        assertThat((kept.single() as FeedItem.VideoItem).video.id).isEqualTo("v")
    }

    @Test
    fun `on, a shelf left with nothing in it is dropped`() {
        val shelves =
            listOf(
                FeedShelf(id = "empty", items = listOf(FeedItem.VideoItem(video("ai", isAiDisclosed = true)))),
                FeedShelf(
                    id = "kept",
                    items = listOf(FeedItem.VideoItem(video("v")), FeedItem.VideoItem(video("ai2", isAiDisclosed = true))),
                ),
            )
        val kept = shelves.withoutAiDisclosed(true)
        assertThat(kept.map { it.id }).containsExactly("kept")
        assertThat(kept.single().items).hasSize(1)
    }

    @Test
    fun `off, shelves are returned untouched`() {
        val shelves = listOf(FeedShelf(id = "s", items = listOf(FeedItem.VideoItem(video("ai", isAiDisclosed = true)))))
        assertThat(shelves.withoutAiDisclosed(false)).isSameInstanceAs(shelves)
    }
}
