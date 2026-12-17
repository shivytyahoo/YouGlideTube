package io.github.shivytyahoo.glidetube.utils

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test

class MemoryPressureShedTest {
    @After
    fun tearDown() {
        MemoryPressureShed.unregister("test-a")
        MemoryPressureShed.unregister("test-b")
    }

    @Test
    fun `shedAll runs every registered action with the critical flag`() {
        val calls = mutableListOf<Pair<String, Boolean>>()
        MemoryPressureShed.register("test-a") { critical -> calls += "a" to critical }
        MemoryPressureShed.register("test-b") { critical -> calls += "b" to critical }

        MemoryPressureShed.shedAll(critical = true)

        assertThat(calls).containsExactly("a" to true, "b" to true).inOrder()
    }

    @Test
    fun `re-registering replaces the action and unregister removes it`() {
        val calls = mutableListOf<String>()
        MemoryPressureShed.register("test-a") { calls += "old" }
        MemoryPressureShed.register("test-a") { calls += "new" }
        MemoryPressureShed.shedAll(critical = false)
        assertThat(calls).containsExactly("new")

        MemoryPressureShed.unregister("test-a")
        MemoryPressureShed.shedAll(critical = false)
        assertThat(calls).containsExactly("new")
    }

    @Test
    fun `a failing action does not stop the others`() {
        val calls = mutableListOf<String>()
        MemoryPressureShed.register("test-a") { error("boom") }
        MemoryPressureShed.register("test-b") { calls += "b" }

        MemoryPressureShed.shedAll(critical = false)

        assertThat(calls).containsExactly("b")
    }
}
