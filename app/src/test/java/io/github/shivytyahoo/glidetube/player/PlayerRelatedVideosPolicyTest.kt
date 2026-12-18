package io.github.shivytyahoo.glidetube.player

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import org.junit.Test

class PlayerRelatedVideosPolicyTest {
    private fun video(
        id: String,
        isAiDisclosed: Boolean = false,
        isShort: Boolean = false,
    ) = Video(
        id = id,
        title = "t-$id",
        channelName = "c",
        channelId = "ch",
        thumbnailUrl = "",
        duration = 60,
        viewCount = 1,
        uploadDate = "today",
        isShort = isShort,
        isAiDisclosed = isAiDisclosed,
    )

    @Test
    fun `off, an AI-disclosed video stays in Up Next`() {
        val candidates = listOf(video("plain"), video("ai", isAiDisclosed = true))
        assertThat(PlayerRelatedVideosPolicy.sanitize("now", candidates).map { it.id })
            .containsExactly("plain", "ai")
    }

    @Test
    fun `on, an AI-disclosed video is dropped from Up Next`() {
        val candidates = listOf(video("plain"), video("ai", isAiDisclosed = true))
        assertThat(PlayerRelatedVideosPolicy.sanitize("now", candidates, aiFilterEnabled = true).map { it.id })
            .containsExactly("plain")
    }

    @Test
    fun `on, an unknown video keeps showing`() {
        val candidates = listOf(video("unknown"))
        assertThat(PlayerRelatedVideosPolicy.sanitize("now", candidates, aiFilterEnabled = true).map { it.id })
            .containsExactly("unknown")
    }

    @Test
    fun `appendMore appends fresh videos after the current list`() {
        val combined =
            PlayerRelatedVideosPolicy.appendMore(
                videoId = "now",
                current = listOf(video("a"), video("b")),
                fresh = listOf(video("c"), video("d")),
            )

        assertThat(combined.map { it.id }).containsExactly("a", "b", "c", "d").inOrder()
    }

    @Test
    fun `appendMore drops repeats of the current list and the playing video`() {
        val combined =
            PlayerRelatedVideosPolicy.appendMore(
                videoId = "now",
                current = listOf(video("a"), video("b")),
                fresh = listOf(video("b"), video("now"), video("c")),
            )

        assertThat(combined.map { it.id }).containsExactly("a", "b", "c").inOrder()
    }

    @Test
    fun `appendMore sanitizes the fresh page like the first one`() {
        val combined =
            PlayerRelatedVideosPolicy.appendMore(
                videoId = "now",
                current = listOf(video("a")),
                fresh = listOf(video("ai", isAiDisclosed = true), video("short", isShort = true), video("b")),
                shortsEnabled = false,
                aiFilterEnabled = true,
            )

        assertThat(combined.map { it.id }).containsExactly("a", "b").inOrder()
    }

    @Test
    fun `on, select falls back to the next list when the first is all AI`() {
        val primary = listOf(video("ai", isAiDisclosed = true))
        val fallback = listOf(video("fb"))
        val selected =
            PlayerRelatedVideosPolicy.select(
                videoId = "now",
                primary = primary,
                fallback = fallback,
                current = emptyList(),
                aiFilterEnabled = true,
            )
        assertThat(selected.map { it.id }).containsExactly("fb")
    }

    @Test
    fun `on, the AI filter composes with the shorts filter`() {
        val candidates = listOf(video("ai-short", isAiDisclosed = true, isShort = true), video("plain"))
        assertThat(
            PlayerRelatedVideosPolicy
                .sanitize("now", candidates, shortsEnabled = false, aiFilterEnabled = true)
                .map { it.id },
        ).containsExactly("plain")
    }

    @Test
    fun `appendMore slides inside its retained window and keeps the fresh tail`() {
        val current = (0 until 100).map { video("v$it") }
        val combined =
            PlayerRelatedVideosPolicy.appendMore(
                videoId = "now",
                current = current,
                fresh = (100 until 120).map { video("v$it") },
                maxRetained = 100,
            )
        assertThat(combined.map { it.id }).containsExactlyElementsIn((20 until 120).map { "v$it" }).inOrder()
    }

    @Test
    fun `appendMore keeps appending past the window while the head is being browsed`() {
        val current = (0 until 100).map { video("v$it") }
        val combined =
            PlayerRelatedVideosPolicy.appendMore(
                videoId = "now",
                current = current,
                fresh = (100 until 120).map { video("v$it") },
                maxRetained = 100,
                protectedHeadCount = 0,
            )
        // Focus on the first card: the page still lands in the same row and nothing
        // the viewer is looking at leaves the head.
        assertThat(combined.map { it.id }).containsExactlyElementsIn((0 until 120).map { "v$it" }).inOrder()
    }

    @Test
    fun `appendMore trims only up to the browsing anchor`() {
        val current = (0 until 100).map { video("v$it") }
        val combined =
            PlayerRelatedVideosPolicy.appendMore(
                videoId = "now",
                current = current,
                fresh = (100 until 120).map { video("v$it") },
                maxRetained = 100,
                protectedHeadCount = 5,
            )
        assertThat(combined.map { it.id }).containsExactlyElementsIn((5 until 120).map { "v$it" }).inOrder()
    }

    @Test
    fun `appendMore never re-adds an id the window already dropped`() {
        val combined =
            PlayerRelatedVideosPolicy.appendMore(
                videoId = "now",
                current = listOf(video("b"), video("c")),
                fresh = listOf(video("a"), video("d")),
                maxRetained = 3,
                alreadySeen = setOf("a", "b", "c"),
            )
        assertThat(combined.map { it.id }).containsExactly("b", "c", "d").inOrder()
    }
}
