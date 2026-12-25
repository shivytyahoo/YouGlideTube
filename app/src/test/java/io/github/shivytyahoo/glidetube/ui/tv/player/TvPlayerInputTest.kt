package io.github.shivytyahoo.glidetube.ui.tv.player

import android.view.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.ui.tv.input.TvPlayerAction
import io.github.shivytyahoo.glidetube.ui.tv.player.state.TvOverlayMode
import org.junit.Test

class TvPlayerInputTest {
    private var mode = TvOverlayMode.HIDDEN
    private var blocking = false
    private var seekFocused = false
    private var titleFocused = false
    private var interactions = 0
    private val performed = mutableListOf<TvPlayerAction>()
    private var downRequests = 0
    private val input =
        TvPlayerInput(
            overlayMode = { mode },
            seekBarFocused = { seekFocused },
            isScrubbing = { false },
            perform = { action, _ -> performed += action },
            onInteraction = { interactions++ },
            onDownFromControls = {
                downRequests++
                true
            },
            titleRowFocused = { titleFocused },
            blockingOverlay = { blocking },
        )

    private fun down(keyCode: Int): Boolean = input.onKey(KeyEventType.KeyDown, keyCode, 0)

    @Test
    fun `center toggles playback while controls are hidden and nothing blocks`() {
        assertThat(down(KeyEvent.KEYCODE_DPAD_CENTER)).isTrue()
        assertThat(performed).containsExactly(TvPlayerAction.TOGGLE_PLAYBACK)
    }

    @Test
    fun `center reaches the error reminder or skip button instead of toggling`() {
        blocking = true
        assertThat(down(KeyEvent.KEYCODE_DPAD_CENTER)).isFalse()
        assertThat(down(KeyEvent.KEYCODE_ENTER)).isFalse()
        assertThat(down(KeyEvent.KEYCODE_SPACE)).isFalse()
        assertThat(down(KeyEvent.KEYCODE_DPAD_DOWN)).isFalse()
        assertThat(performed).isEmpty()
        // Dedicated media keys still work over the blocking surface.
        assertThat(down(KeyEvent.KEYCODE_MEDIA_PAUSE)).isTrue()
        assertThat(performed).containsExactly(TvPlayerAction.PAUSE)
    }

    @Test
    fun `media and space never act inside a panel`() {
        mode = TvOverlayMode.PANEL
        assertThat(down(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)).isFalse()
        assertThat(down(KeyEvent.KEYCODE_SPACE)).isFalse()
        assertThat(down(KeyEvent.KEYCODE_DPAD_CENTER)).isFalse()
        assertThat(performed).isEmpty()
    }

    @Test
    fun `down from transport asks for up next`() {
        mode = TvOverlayMode.TRANSPORT
        assertThat(down(KeyEvent.KEYCODE_DPAD_DOWN)).isTrue()
        assertThat(downRequests).isEqualTo(1)
    }

    @Test
    fun `down from the seek bar asks for up next`() {
        mode = TvOverlayMode.TRANSPORT
        seekFocused = true
        assertThat(down(KeyEvent.KEYCODE_DPAD_DOWN)).isTrue()
        assertThat(downRequests).isEqualTo(1)
    }

    @Test
    fun `down from the title row walks to the seek bar instead`() {
        mode = TvOverlayMode.TRANSPORT
        titleFocused = true
        assertThat(down(KeyEvent.KEYCODE_DPAD_DOWN)).isFalse()
        assertThat(downRequests).isEqualTo(0)
    }

    @Test
    fun `unhandled keys do not count as interaction`() {
        mode = TvOverlayMode.TRANSPORT
        assertThat(down(KeyEvent.KEYCODE_VOLUME_UP)).isFalse()
        assertThat(down(KeyEvent.KEYCODE_BACK)).isFalse()
        assertThat(interactions).isEqualTo(0)
        // A ring key the focused button handles still resets the auto-hide.
        assertThat(down(KeyEvent.KEYCODE_DPAD_LEFT)).isFalse()
        assertThat(interactions).isEqualTo(1)
    }
}
