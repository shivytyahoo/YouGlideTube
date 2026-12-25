package io.github.shivytyahoo.glidetube.ui.tv.player

import android.view.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import io.github.shivytyahoo.glidetube.ui.tv.input.TvPlayerAction
import io.github.shivytyahoo.glidetube.ui.tv.input.TvPlayerKeyMapper
import io.github.shivytyahoo.glidetube.ui.tv.player.state.TvOverlayMode

/**
 * Routes the remote's keys for the TV player: media keys always, the D-pad to playback while the
 * controls are hidden, and left and right to the scrub while the seek bar has focus. Anything it
 * leaves alone moves Compose focus as usual.
 */
internal class TvPlayerInput(
    private val overlayMode: () -> TvOverlayMode,
    private val seekBarFocused: () -> Boolean,
    private val isScrubbing: () -> Boolean,
    private val perform: (TvPlayerAction, repeatCount: Int) -> Unit,
    private val onInteraction: () -> Unit,
    private val onDownFromControls: () -> Boolean,
    /**
     * The title block's channel/subscribe row holds focus: Down from there must walk to
     * the seek bar below it, not skip the whole transport into Up Next.
     */
    private val titleRowFocused: () -> Boolean = { false },
    /**
     * A centred action surface (load error, premiere reminder, sponsor skip, a dialog) owns
     * Center and the D-pad while it shows: the root preview must not toggle playback under
     * its focused button. Dedicated media keys still work.
     */
    private val blockingOverlay: () -> Boolean = { false },
) {
    fun onKey(
        type: KeyEventType,
        keyCode: Int,
        repeatCount: Int,
    ): Boolean =
        when (type) {
            KeyEventType.KeyUp -> onKeyUp(keyCode)
            KeyEventType.KeyDown -> onKeyDown(keyCode, repeatCount)
            else -> false
        }

    private fun onKeyUp(keyCode: Int): Boolean {
        val endsScrub = keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
        if (!isScrubbing() || !endsScrub) return false
        perform(TvPlayerAction.COMMIT_SCRUB, 0)
        return true
    }

    private fun onKeyDown(
        keyCode: Int,
        repeatCount: Int,
    ): Boolean {
        // A panel (settings, comments and its composer, the autoplay countdown) owns every
        // key, media and Space included: Space types or activates the focused panel control,
        // it never toggles playback behind the panel.
        if (overlayMode() == TvOverlayMode.PANEL) return false
        if (blockingOverlay() && keyCode in BLOCKING_OVERLAY_KEYS) return false
        TvPlayerKeyMapper.map(keyCode)?.let {
            // A held Space or play key would flicker between play and pause.
            if (it != TvPlayerAction.TOGGLE_PLAYBACK || repeatCount == 0) perform(it, repeatCount)
            return true
        }
        val mode = overlayMode()
        val action =
            when {
                mode == TvOverlayMode.PANEL -> null
                mode == TvOverlayMode.HIDDEN || mode == TvOverlayMode.SEEK -> TvPlayerKeyMapper.mapDpadWhenControlsHidden(keyCode)
                seekBarFocused() -> TvPlayerKeyMapper.mapDpadWhenSeekBarFocused(keyCode)
                else -> null
            }
        if (action == null) {
            // Only keys the transport ring actually handles count as interaction:
            // Back, volume and the like must not keep the controls alive.
            if (keyCode !in RING_KEYS) return false
            onInteraction()
            // Down opens Up Next from anywhere in the bottom ring, the seek bar
            // included; only the title row above it walks down geometrically.
            val opensUpNext =
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN && overlayMode() == TvOverlayMode.TRANSPORT && !titleRowFocused()
            return opensUpNext && onDownFromControls()
        }
        perform(action, repeatCount)
        return true
    }

    private companion object {
        /** Keys that move or activate focus inside the transport ring. */
        val RING_KEYS =
            setOf(
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
            )

        val BLOCKING_OVERLAY_KEYS =
            setOf(
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_SPACE,
            )
    }
}
