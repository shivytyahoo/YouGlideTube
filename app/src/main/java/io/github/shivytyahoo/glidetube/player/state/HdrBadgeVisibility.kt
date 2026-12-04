package io.github.shivytyahoo.glidetube.player.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * How long the HDR badge stays on screen once it appears. It is a brief announcement that the
 * video is HDR, not a persistent label, so it hides on its own after a few seconds.
 */
const val HDR_BADGE_VISIBLE_MS = 4_000L

/**
 * Decides which HDR badge, if any, is on screen right now, and hides it again after
 * [HDR_BADGE_VISIBLE_MS]. The watch player and the Shorts pool share this: both feed it the badge
 * state of the track actually being decoded and it owns the hide timer, so no composable has to.
 *
 * Showing starts only while the video is playing — a track change that lands before playback
 * starts is picked up when playback does — and any of these hides it at once: the track stops
 * being HDR, playback pauses, the video changes, or the user turns the badge off. Turning it
 * back on while an HDR video is playing shows it again for the same few seconds.
 */
class HdrBadgeVisibility(
    private val scope: CoroutineScope,
    private val autoHideDelayMs: Long = HDR_BADGE_VISIBLE_MS,
) {
    private val _shownBadge = MutableStateFlow(HdrBadgeState.NONE)

    /** The badge to render: [HdrBadgeState.NONE] while hidden, the HDR state while showing. */
    val shownBadge: StateFlow<HdrBadgeState> = _shownBadge.asStateFlow()

    private var currentState = HdrBadgeState.NONE
    private var isPlaying = false
    private var isEnabled = true
    private var hideJob: Job? = null

    /** A track (re-)selection: a new HDR state re-shows the badge, an SDR one hides it. */
    fun onBadgeStateChanged(
        state: HdrBadgeState,
        playing: Boolean,
    ) {
        currentState = state
        isPlaying = playing
        if (state == HdrBadgeState.NONE || !isEnabled || !playing) {
            hide()
        } else {
            show()
        }
    }

    /** Playback starting re-shows an HDR badge that hid, pausing hides it until playback resumes. */
    fun onPlayingChanged(playing: Boolean) {
        isPlaying = playing
        if (!playing) {
            hide()
        } else if (currentState != HdrBadgeState.NONE && isEnabled && _shownBadge.value == HdrBadgeState.NONE) {
            show()
        }
    }

    /** A new video starts with no badge until its own HDR track is known and playing. */
    fun onVideoChanged() {
        currentState = HdrBadgeState.NONE
        hide()
    }

    /** Off hides the badge at once and blocks it; on re-shows it briefly for a playing HDR video. */
    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        if (!enabled) {
            hide()
        } else if (currentState != HdrBadgeState.NONE && isPlaying && _shownBadge.value == HdrBadgeState.NONE) {
            show()
        }
    }

    private fun show() {
        _shownBadge.value = currentState
        hideJob?.cancel()
        hideJob =
            scope.launch {
                delay(autoHideDelayMs)
                _shownBadge.value = HdrBadgeState.NONE
            }
    }

    private fun hide() {
        hideJob?.cancel()
        hideJob = null
        _shownBadge.value = HdrBadgeState.NONE
    }
}
