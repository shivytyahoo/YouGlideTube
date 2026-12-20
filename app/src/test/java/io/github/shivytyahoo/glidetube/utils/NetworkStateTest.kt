package io.github.shivytyahoo.glidetube.utils

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NetworkStateTest {
    @Test
    fun `ethernet is the unmetered class, not mobile data`() {
        assertThat(isUnmeteredClass(hasWifi = false, hasEthernet = true, notMetered = true)).isTrue()
        assertThat(isUnmeteredClass(hasWifi = true, hasEthernet = false, notMetered = true)).isTrue()
    }

    @Test
    fun `metered wifi and cellular are not the unmetered class`() {
        assertThat(isUnmeteredClass(hasWifi = true, hasEthernet = false, notMetered = false)).isFalse()
        assertThat(isUnmeteredClass(hasWifi = false, hasEthernet = true, notMetered = false)).isFalse()
        assertThat(isUnmeteredClass(hasWifi = false, hasEthernet = false, notMetered = true)).isFalse()
    }
}
