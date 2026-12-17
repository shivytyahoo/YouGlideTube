package io.github.shivytyahoo.glidetube.ui.startup

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

class LaunchPromptsTest {
    @Test
    fun `the update prompt resolution waits for the check and reports when the page opened`() =
        runTest {
            val prompts = LaunchPrompts()
            val resolved = async { prompts.updatePromptResolved() }
            runCurrent()
            assertThat(resolved.isCompleted).isFalse()

            prompts.updateCheckFinished(shownUpdate = true)

            assertThat(resolved.await()).isTrue()
        }

    @Test
    fun `no update found resolves as not shown`() =
        runTest {
            val prompts = LaunchPrompts()
            prompts.updateCheckFinished(shownUpdate = false)

            assertThat(prompts.updatePromptResolved()).isFalse()
        }

    @Test
    fun `a check that never finishes does not block forever`() =
        runTest {
            val prompts = LaunchPrompts()
            val resolved = async { prompts.updatePromptResolved(waitMs = 1_000) }
            advanceTimeBy(1_001)

            assertThat(resolved.await()).isFalse()
        }
}
