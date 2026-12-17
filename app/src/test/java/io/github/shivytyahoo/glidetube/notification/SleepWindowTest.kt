package io.github.shivytyahoo.glidetube.notification

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SleepWindowTest {
    @Test
    fun `a window wrapping midnight covers late night and early morning`() {
        // 22:00 to 07:00.
        assertThat(ReminderManager.isInSleepWindow(23 * 60, 22 * 60, 7 * 60)).isTrue()
        assertThat(ReminderManager.isInSleepWindow(3 * 60, 22 * 60, 7 * 60)).isTrue()
        assertThat(ReminderManager.isInSleepWindow(12 * 60, 22 * 60, 7 * 60)).isFalse()
    }

    @Test
    fun `the end minute itself is awake again`() {
        assertThat(ReminderManager.isInSleepWindow(7 * 60, 22 * 60, 7 * 60)).isFalse()
        assertThat(ReminderManager.isInSleepWindow(22 * 60, 22 * 60, 7 * 60)).isTrue()
    }

    @Test
    fun `a same-day window and an empty window behave`() {
        assertThat(ReminderManager.isInSleepWindow(90, 60, 120)).isTrue()
        assertThat(ReminderManager.isInSleepWindow(120, 60, 120)).isFalse()
        assertThat(ReminderManager.isInSleepWindow(60, 60, 60)).isFalse()
    }
}
