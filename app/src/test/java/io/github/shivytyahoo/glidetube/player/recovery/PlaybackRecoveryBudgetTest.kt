package io.github.shivytyahoo.glidetube.player.recovery

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackRecoveryBudgetTest {
    @Test
    fun `a stall climbs from same-url reloads to re-extraction to player rebuild`() {
        val budget = PlaybackRecoveryBudget()

        val steps = List(8) { budget.nextStep() }

        assertThat(steps)
            .containsExactly(
                RecoveryStep.SAME_URL_RELOAD,
                RecoveryStep.SAME_URL_RELOAD,
                RecoveryStep.SAME_URL_RELOAD,
                RecoveryStep.REEXTRACT,
                RecoveryStep.REBUILD_PLAYER,
                RecoveryStep.REEXTRACT,
                RecoveryStep.REBUILD_PLAYER,
                RecoveryStep.EXHAUSTED,
            ).inOrder()
    }

    @Test
    fun `an exhausted budget stays exhausted until it is reset`() {
        val budget = PlaybackRecoveryBudget(sameUrlReloadLimit = 1)
        repeat(6) { budget.nextStep() }

        assertThat(budget.nextStep()).isEqualTo(RecoveryStep.EXHAUSTED)
        assertThat(budget.nextStep()).isEqualTo(RecoveryStep.EXHAUSTED)

        budget.reset()

        assertThat(budget.nextStep()).isEqualTo(RecoveryStep.SAME_URL_RELOAD)
        assertThat(budget.spentSteps).isEqualTo(1)
    }

    @Test
    fun `isExhausted only once every rung is spent`() {
        val budget = PlaybackRecoveryBudget(sameUrlReloadLimit = 1)
        assertThat(budget.isExhausted).isFalse()
        repeat(5) { budget.nextStep() }
        assertThat(budget.isExhausted).isTrue()
        budget.reset()
        assertThat(budget.isExhausted).isFalse()
    }

    @Test
    fun `reset starts the ladder over for the next video or an explicit play`() {
        val budget = PlaybackRecoveryBudget()
        repeat(4) { budget.nextStep() }

        budget.reset()

        assertThat(budget.spentSteps).isEqualTo(0)
        assertThat(budget.nextStep()).isEqualTo(RecoveryStep.SAME_URL_RELOAD)
    }

    @Test
    fun `a superseded reload generation is no longer current`() {
        val generation = ReloadGeneration()
        val first = generation.next()
        val second = generation.next()

        assertThat(generation.isCurrent(first)).isFalse()
        assertThat(generation.isCurrent(second)).isTrue()

        generation.invalidate()

        assertThat(generation.isCurrent(second)).isFalse()
    }
}
