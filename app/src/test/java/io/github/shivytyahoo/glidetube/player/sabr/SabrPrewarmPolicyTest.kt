package io.github.shivytyahoo.glidetube.player.sabr

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SabrPrewarmPolicyTest {
    private val allowed = SabrPrewarm.Policy(skipPrewarm = false, backgroundUpgradeAllowed = true)
    private val lowRamTv = SabrPrewarm.Policy(skipPrewarm = true, backgroundUpgradeAllowed = false)
    private val now = 10_000_000L

    @Test
    fun `an uninitialized policy fails closed`() {
        // The no-context entry points read only the initialized policy, so a caller
        // without a context cannot bypass the low-RAM TV gate.
        assertThat(SabrPrewarm.mayWarm(null, now, 0L, 0L, 0)).isFalse()
    }

    @Test
    fun `a low-RAM TV never prewarms`() {
        assertThat(SabrPrewarm.mayWarm(lowRamTv, now, 0L, 0L, 0)).isFalse()
    }

    @Test
    fun `a recent warm is not repeated`() {
        assertThat(SabrPrewarm.mayWarm(allowed, now, now - 60_000L, 0L, 0)).isFalse()
        assertThat(SabrPrewarm.mayWarm(allowed, now, 0L, 0L, 0)).isTrue()
    }

    @Test
    fun `a failed warm backs off, doubling to a cap`() {
        assertThat(SabrPrewarm.failureBackoffMs(1)).isEqualTo(5 * 60_000L)
        assertThat(SabrPrewarm.failureBackoffMs(2)).isEqualTo(10 * 60_000L)
        assertThat(SabrPrewarm.failureBackoffMs(9)).isEqualTo(30 * 60_000L)

        assertThat(SabrPrewarm.mayWarm(allowed, now, 0L, now - 60_000L, 1)).isFalse()
        assertThat(SabrPrewarm.mayWarm(allowed, now, 0L, now - 6 * 60_000L, 1)).isTrue()
    }
}
