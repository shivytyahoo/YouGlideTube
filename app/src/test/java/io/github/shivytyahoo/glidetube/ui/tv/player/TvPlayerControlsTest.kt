package io.github.shivytyahoo.glidetube.ui.tv.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TvPlayerControlsTest {
    @Test
    fun `focusing a button names it`() {
        assertThat(nextFocusedUtilityLabel(null, "Resize: Zoom to fill", true))
            .isEqualTo("Resize: Zoom to fill")
    }

    @Test
    fun `moving focus renames the readout to the new button`() {
        assertThat(nextFocusedUtilityLabel("Like", "Resize: Zoom to fill", true))
            .isEqualTo("Resize: Zoom to fill")
    }

    @Test
    fun `losing focus clears only its own label`() {
        assertThat(nextFocusedUtilityLabel("Resize: Zoom to fill", "Resize: Zoom to fill", false))
            .isNull()
    }

    @Test
    fun `a stale blur after a move keeps the new label`() {
        assertThat(nextFocusedUtilityLabel("Resize: Zoom to fill", "Like", false))
            .isEqualTo("Resize: Zoom to fill")
    }
}
