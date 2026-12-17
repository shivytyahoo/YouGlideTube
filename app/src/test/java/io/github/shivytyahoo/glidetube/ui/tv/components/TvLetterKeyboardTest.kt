package io.github.shivytyahoo.glidetube.ui.tv.components

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TvLetterKeyboardTest {
    @Test
    fun `a tall panel keeps the full key height`() {
        assertThat(tvLetterKeyHeight(availableHeight = 540.dp, rowCount = 8)).isEqualTo(46.dp)
        assertThat(tvLetterKeySpacing(availableHeight = 540.dp, rowCount = 8)).isEqualTo(8.dp)
    }

    @Test
    fun `480dp and 360dp panels scale the keys so every row fits`() {
        for (panel in listOf(480.dp, 360.dp)) {
            // The search bar and frame padding leave less than the panel height.
            val available = panel - 120.dp
            val rows = 8
            val total =
                tvLetterKeyHeight(available, rows) * rows +
                    tvLetterKeySpacing(available, rows) * (rows - 1)
            assertThat(total.value).isAtMost(available.value + 0.01f)
        }
    }

    @Test
    fun `the comment keyboard's ninth row also fits a 360dp panel`() {
        val available = 360.dp - 140.dp
        val rows = 9
        val total =
            tvLetterKeyHeight(available, rows) * rows +
                tvLetterKeySpacing(available, rows) * (rows - 1)
        assertThat(total.value).isAtMost(available.value + 0.01f)
    }

    @Test
    fun `keys never shrink below the remote minimum`() {
        assertThat(tvLetterKeyHeight(availableHeight = 100.dp, rowCount = 9)).isEqualTo(24.dp)
    }
}
