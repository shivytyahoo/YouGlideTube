package io.github.shivytyahoo.glidetube.ui.screens.playlists

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.PlaylistInfo
import io.github.shivytyahoo.glidetube.data.playlist.PlaylistListOrder
import org.junit.Test

class PlaylistsOrderingTest {
    private fun playlist(
        id: String,
        createdAt: Long,
        position: Int = 0,
    ) = PlaylistInfo(id, id, "", 0, "", true, createdAt, position)

    private val playlists =
        listOf(
            playlist("old", createdAt = 1, position = 2),
            playlist("new", createdAt = 4, position = 3),
            playlist("mid", createdAt = 3, position = 1),
        )

    @Test
    fun `newest and oldest follow creation time`() {
        assertThat(orderedPlaylists(playlists, PlaylistListOrder.NEWEST).map { it.id })
            .containsExactly("new", "mid", "old")
            .inOrder()
        assertThat(orderedPlaylists(playlists, PlaylistListOrder.OLDEST).map { it.id })
            .containsExactly("old", "mid", "new")
            .inOrder()
    }

    @Test
    fun `custom order follows the arranged positions`() {
        assertThat(orderedPlaylists(playlists, PlaylistListOrder.CUSTOM).map { it.id })
            .containsExactly("mid", "old", "new")
            .inOrder()
    }

    @Test
    fun `dateless account playlists reverse for oldest`() {
        val account = listOf(playlist("a", 0), playlist("b", 0), playlist("c", 0))
        assertThat(orderedPlaylists(account, PlaylistListOrder.NEWEST).map { it.id })
            .containsExactly("a", "b", "c")
            .inOrder()
        assertThat(orderedPlaylists(account, PlaylistListOrder.OLDEST).map { it.id })
            .containsExactly("c", "b", "a")
            .inOrder()
    }
}
