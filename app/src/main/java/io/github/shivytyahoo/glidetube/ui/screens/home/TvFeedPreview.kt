package io.github.shivytyahoo.glidetube.ui.screens.home

import io.github.shivytyahoo.glidetube.data.model.Video

/**
 * Focus must rest this long on one TV card before its preview starts. A remote browse moves
 * focus every ~150-250 ms per key press, so 500 ms means a fast browse across several cards
 * never starts a preview at all — each start costs a stream extraction plus a decode on a
 * 2 GB TV, which is exactly the lag the 2026-12-01 fix removed previews to escape. It is
 * deliberately just above the phone feed's 400 ms scroll dwell, so TV is strictly more
 * conservative than the phone, and well under a second, so a deliberate stop still feels
 * near-instant, like YouTube TV.
 */
internal const val TV_PREVIEW_SETTLE_MS = 500L

/**
 * The video id to preview for a focused TV card, or null when the card must never preview:
 * live and upcoming videos have no previewable stream, and a blank id has nothing to play.
 * A focused live or upcoming card therefore cancels whatever preview was playing.
 */
internal fun tvPreviewVideoId(video: Video): String? = video.id.takeIf { it.isNotBlank() && !video.isLive && !video.isUpcoming }

/**
 * Whether a TV feed preview may start at all: never on a low-RAM TV (the extra decode
 * and extraction are exactly what its browse cannot spare), never on a metered network,
 * and never under battery saver. There is no previews setting to honour beyond these.
 */
internal fun tvPreviewAllowed(
    isLowRamTv: Boolean,
    isMeteredNetwork: Boolean,
    batterySaver: Boolean,
): Boolean = !isLowRamTv && !isMeteredNetwork && !batterySaver

/** What the settle tracker decides when focus moves or time passes. */
internal sealed interface TvFeedPreviewDecision {
    /** A running or pending preview must stop right now: focus moved or left the feed. */
    data object Cancel : TvFeedPreviewDecision

    /** Nothing to do: focus did not change, or it has not settled yet. */
    data object Wait : TvFeedPreviewDecision

    /** Focus has rested on this video for [TV_PREVIEW_SETTLE_MS]: start its preview. */
    data class Start(
        val videoId: String,
    ) : TvFeedPreviewDecision
}

/**
 * The TV feed-preview focus policy, kept free of Compose and Android so unit tests can drive
 * it with a fake clock. One instance lives with the TV shelf grid; the grid reports focus
 * moves through [onFocusChanged] and asks [settledVideoId] after the settle delay.
 *
 * The rule is: focus moving — to another card, to a card that cannot preview, or out of the
 * feed — cancels any running or pending preview immediately, and the settle timer restarts
 * from the new card. A preview starts only once per focus stop, after the full settle delay
 * with no further move.
 */
internal class TvFeedPreviewSettleTracker(
    private val settleMs: Long = TV_PREVIEW_SETTLE_MS,
) {
    private var focusedId: String? = null
    private var focusedSinceMs: Long = 0L
    private var startedId: String? = null

    /**
     * Focus moved to [videoId] (null when it left the feed or landed on a card that cannot
     * preview). Returns [TvFeedPreviewDecision.Cancel] when a running or pending preview
     * must stop now, [TvFeedPreviewDecision.Wait] when there was nothing to cancel.
     */
    fun onFocusChanged(
        videoId: String?,
        nowMs: Long,
    ): TvFeedPreviewDecision {
        if (videoId == focusedId) return TvFeedPreviewDecision.Wait
        val mustCancel = focusedId != null || startedId != null
        focusedId = videoId
        focusedSinceMs = nowMs
        startedId = null
        return if (mustCancel) TvFeedPreviewDecision.Cancel else TvFeedPreviewDecision.Wait
    }

    /**
     * The preview was stopped from outside the tracker — battery saver turning on, while
     * focus stays where it is. The stop itself does not move focus, so the next settle may
     * start the same card's preview again; without this the tracker would think this stop
     * already started and never re-fire.
     */
    fun onPreviewStopped() {
        startedId = null
    }

    /**
     * The focused video whose preview is due now, or null when focus has not settled yet,
     * focus is gone, or this stop's preview already started. Calling it after the settle
     * delay is what fires the preview; it returns the id at most once per focus stop.
     */
    fun settledVideoId(nowMs: Long): String? {
        val id = focusedId ?: return null
        if (startedId == id) return null
        if (nowMs - focusedSinceMs < settleMs) return null
        startedId = id
        return id
    }
}
