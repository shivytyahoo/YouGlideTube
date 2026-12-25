package io.github.shivytyahoo.glidetube.ui.screens.playlists

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.playlist.playlistMove
import org.junit.Test

class PlaylistMoveTest {
    @Test
    fun `a drag down names the moved video and its new successor`() {
        assertThat(playlistMove(listOf("a", "b", "c", "d"), listOf("b", "c", "a", "d")))
            .isEqualTo("a" to "d")
    }

    @Test
    fun `a drag to the end has no successor`() {
        assertThat(playlistMove(listOf("a", "b", "c"), listOf("b", "c", "a")))
            .isEqualTo("a" to null)
    }

    @Test
    fun `a drag to the front names the old first video as successor`() {
        assertThat(playlistMove(listOf("a", "b", "c"), listOf("c", "a", "b")))
            .isEqualTo("c" to "a")
    }

    @Test
    fun `unchanged, mismatched and duplicate orders make no move`() {
        assertThat(playlistMove(listOf("a", "b"), listOf("a", "b"))).isNull()
        assertThat(playlistMove(listOf("a", "b"), listOf("a", "c"))).isNull()
        assertThat(playlistMove(listOf("a", "a", "b"), listOf("a", "b", "a"))).isNull()
    }

    @Test
    fun `the same video twice reorders by its distinct playlist entry keys`() {
        // Video ids would be [a, a, b] and unmovable; setVideoIds are distinct.
        assertThat(playlistMove(listOf("set1", "set2", "set3"), listOf("set2", "set3", "set1")))
            .isEqualTo("set1" to null)
    }
}
