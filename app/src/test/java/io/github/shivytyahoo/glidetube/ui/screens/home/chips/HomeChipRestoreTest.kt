package io.github.shivytyahoo.glidetube.ui.screens.home.chips

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeChipRestoreTest {
    @Test
    fun `a restored topic survives the cold-start publish before server chips arrive`() {
        assertThat(
            keepRestoredChipSelection(
                selectedKey = "topic:Music",
                rowKeys = setOf("all"),
                resolvable = false,
                serverChipsArrived = false,
            ),
        ).isTrue()
    }

    @Test
    fun `a restored topic the server no longer offers falls back once chips land`() {
        assertThat(
            keepRestoredChipSelection(
                selectedKey = "topic:Music",
                rowKeys = setOf("all", "topic:Gaming"),
                resolvable = false,
                serverChipsArrived = true,
            ),
        ).isFalse()
    }

    @Test
    fun `a restored topic still offered is kept`() {
        assertThat(
            keepRestoredChipSelection(
                selectedKey = "topic:Music",
                rowKeys = setOf("all", "topic:Music"),
                resolvable = true,
                serverChipsArrived = true,
            ),
        ).isTrue()
    }

    @Test
    fun `a More-menu topic channel resolves even though it is not in the row`() {
        assertThat(
            keepRestoredChipSelection(
                selectedKey = "topic-channel:News",
                rowKeys = setOf("all", "discover"),
                resolvable = true,
                serverChipsArrived = true,
            ),
        ).isTrue()
    }

    @Test
    fun `All always survives`() {
        assertThat(
            keepRestoredChipSelection(
                selectedKey = "all",
                rowKeys = setOf("all"),
                resolvable = true,
                serverChipsArrived = true,
            ),
        ).isTrue()
    }
}
