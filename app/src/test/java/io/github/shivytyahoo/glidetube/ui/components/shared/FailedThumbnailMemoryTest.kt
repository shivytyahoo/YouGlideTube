package io.github.shivytyahoo.glidetube.ui.components.shared

import coil3.network.HttpException
import coil3.network.NetworkResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class FailedThumbnailMemoryTest {
    @Test
    fun onlyDefinitiveMissingAnswersAreRemembered() {
        assertTrue(shouldRememberThumbnailFailure(HttpException(NetworkResponse(code = 404))))
        assertTrue(shouldRememberThumbnailFailure(HttpException(NetworkResponse(code = 410))))
        assertFalse(shouldRememberThumbnailFailure(HttpException(NetworkResponse(code = 403))))
        assertFalse(shouldRememberThumbnailFailure(HttpException(NetworkResponse(code = 500))))
        assertFalse(shouldRememberThumbnailFailure(IOException("network down")))
        assertFalse(shouldRememberThumbnailFailure(null))
    }

    @Test
    fun overflowEvictsLeastRecentlyUsedNotEverything() {
        val memory = FailedThumbnailMemory(maxRemembered = 3)
        memory.add("a")
        memory.add("b")
        memory.add("c")
        // Touching "a" makes "b" the least recently used.
        assertTrue(memory.contains("a"))
        memory.add("d")
        assertEquals(setOf("a", "c", "d"), memory.snapshot())
    }

    @Test
    fun reAddingReportsNotNew() {
        val memory = FailedThumbnailMemory(maxRemembered = 3)
        assertTrue(memory.add("a"))
        assertFalse(memory.add("a"))
    }
}
