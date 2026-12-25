package io.github.shivytyahoo.glidetube.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MusicQueuePlannerTest {
    @Test
    fun `next advances inside the queue and wraps only under repeat-all`() {
        assertThat(MusicQueuePlanner.nextIndex(queueSize = 3, currentIndex = 0, repeatAll = false)).isEqualTo(1)
        assertThat(MusicQueuePlanner.nextIndex(queueSize = 3, currentIndex = 2, repeatAll = false))
            .isEqualTo(MusicQueuePlanner.INDEX_UNSET)
        assertThat(MusicQueuePlanner.nextIndex(queueSize = 3, currentIndex = 2, repeatAll = true)).isEqualTo(0)
    }

    @Test
    fun `previous steps back and wraps only under repeat-all`() {
        assertThat(MusicQueuePlanner.previousIndex(queueSize = 3, currentIndex = 2, repeatAll = false)).isEqualTo(1)
        assertThat(MusicQueuePlanner.previousIndex(queueSize = 3, currentIndex = 0, repeatAll = false))
            .isEqualTo(MusicQueuePlanner.INDEX_UNSET)
        assertThat(MusicQueuePlanner.previousIndex(queueSize = 3, currentIndex = 0, repeatAll = true)).isEqualTo(2)
    }

    @Test
    fun `queue ends stay unset for an empty or unknown position`() {
        assertThat(MusicQueuePlanner.nextIndex(queueSize = 0, currentIndex = 0, repeatAll = true))
            .isEqualTo(MusicQueuePlanner.INDEX_UNSET)
        assertThat(MusicQueuePlanner.previousIndex(queueSize = 3, currentIndex = -1, repeatAll = true))
            .isEqualTo(MusicQueuePlanner.INDEX_UNSET)
    }
}
