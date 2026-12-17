package io.github.shivytyahoo.glidetube.data.local

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LibraryLocalStoreTest {
    @Test
    fun `muted channels drop out and the rest keep their order`() {
        val uploads = listOf("chan-a" to "v1", "chan-b" to "v2", "chan-a" to "v3")
        assertThat(uploads.withoutMutedChannels(setOf("chan-a")) { it.first })
            .containsExactly("chan-b" to "v2")
        assertThat(uploads.withoutMutedChannels(emptySet()) { it.first }).isEqualTo(uploads)
    }

    @Test
    fun `stored custom order decodes without blanks or repeats`() {
        assertThat(decodePlaylistOrder("pl-2\n\npl-1\npl-2")).containsExactly("pl-2", "pl-1").inOrder()
        assertThat(decodePlaylistOrder(null)).isEmpty()
        assertThat(decodePlaylistOrder("")).isEmpty()
    }
}
