package io.github.shivytyahoo.glidetube.notification

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CommentInteractionCapTest {
    private fun entry(id: String) =
        InboxNotification(
            videoId = "",
            channelName = "",
            videoTitle = "",
            receivedAt = 0L,
            kind = InboxKind.VIDEO_REPLY,
            entryId = id,
        )

    @Test
    fun `at most five notifications post per check`() {
        val entries = (1..7).map { entry("n$it") }
        val posted = selectInteractionsToPost(entries)
        assertThat(posted).hasSize(MAX_COMMENT_NOTIFICATIONS_PER_CHECK)
        assertThat(posted.map { it.entryId })
            .containsExactly("n1", "n2", "n3", "n4", "n5")
            .inOrder()
    }

    @Test
    fun `fewer entries than the cap all post`() {
        val entries = (1..2).map { entry("n$it") }
        assertThat(selectInteractionsToPost(entries)).hasSize(2)
    }
}
