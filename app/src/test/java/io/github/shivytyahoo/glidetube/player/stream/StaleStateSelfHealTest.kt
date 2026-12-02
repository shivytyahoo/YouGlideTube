package io.github.shivytyahoo.glidetube.player.stream

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StaleStateSelfHealTest {
    @Test
    fun `a first install has nothing stale to heal`() {
        assertThat(shouldHealOnUpdate(seenVersionCode = null, healedVersionCode = null, currentVersionCode = 16)).isFalse()
    }

    @Test
    fun `an ordinary launch on the same version never heals`() {
        assertThat(shouldHealOnUpdate(seenVersionCode = 16, healedVersionCode = null, currentVersionCode = 16)).isFalse()
    }

    @Test
    fun `the first launch after an update heals`() {
        assertThat(shouldHealOnUpdate(seenVersionCode = 15, healedVersionCode = null, currentVersionCode = 16)).isTrue()
    }

    @Test
    fun `a version already healed for does not heal again`() {
        assertThat(shouldHealOnUpdate(seenVersionCode = 15, healedVersionCode = 16, currentVersionCode = 16)).isFalse()
    }

    @Test
    fun `a heal recorded for an older version does not cover a newer update`() {
        assertThat(shouldHealOnUpdate(seenVersionCode = 14, healedVersionCode = 15, currentVersionCode = 16)).isTrue()
    }

    @Test
    fun `a downgrade is not an update and never heals`() {
        assertThat(shouldHealOnUpdate(seenVersionCode = 17, healedVersionCode = null, currentVersionCode = 16)).isFalse()
    }
}
