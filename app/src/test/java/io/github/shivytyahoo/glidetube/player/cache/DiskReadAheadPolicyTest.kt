package io.github.shivytyahoo.glidetube.player.cache

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DiskReadAheadPolicyTest {
    @Test
    fun `TV reads five minutes ahead, mobile ten`() {
        assertThat(DiskReadAheadPolicy.defaultMinutes(isTv = true)).isEqualTo(5)
        assertThat(DiskReadAheadPolicy.defaultMinutes(isTv = false)).isEqualTo(10)
        assertThat(DiskReadAheadPolicy.DEFAULT_MINUTES_TV).isEqualTo(5)
        assertThat(DiskReadAheadPolicy.DEFAULT_MINUTES).isEqualTo(10)
    }

    @Test
    fun `the TV window still plans a top-up range`() {
        val minutes = DiskReadAheadPolicy.defaultMinutes(isTv = true)
        val window = DiskReadAheadPolicy.plan(minutes, positionMs = 0L, bufferedPositionMs = 0L, durationMs = 3_600_000L)
        assertThat(window).isNotNull()
        assertThat(window!!.last - window.first).isAtLeast(4 * 60_000L)
    }

    @Test
    fun `off still means nothing to write at either window`() {
        assertThat(DiskReadAheadPolicy.plan(DiskReadAheadPolicy.OFF, 0L, 0L, 3_600_000L)).isNull()
        assertThat(DiskReadAheadPolicy.needsTopUp(DiskReadAheadPolicy.OFF, 0L, 0L, 3_600_000L)).isFalse()
    }
}
