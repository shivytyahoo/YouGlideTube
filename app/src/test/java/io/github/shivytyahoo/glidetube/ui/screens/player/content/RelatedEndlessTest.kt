package io.github.shivytyahoo.glidetube.ui.screens.player.content

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RelatedEndlessTest {
    @Test
    fun `the next page is asked for only near the tail`() {
        assertThat(shouldLoadMoreRelated(lastVisibleIndex = 3, totalItems = 21)).isFalse()
        assertThat(shouldLoadMoreRelated(lastVisibleIndex = 15, totalItems = 21)).isTrue()
        assertThat(shouldLoadMoreRelated(lastVisibleIndex = 20, totalItems = 21)).isTrue()
    }

    @Test
    fun `an empty or unlaid-out list never triggers`() {
        assertThat(shouldLoadMoreRelated(lastVisibleIndex = -1, totalItems = 0)).isFalse()
        assertThat(shouldLoadMoreRelated(lastVisibleIndex = -1, totalItems = 21)).isFalse()
    }
}
