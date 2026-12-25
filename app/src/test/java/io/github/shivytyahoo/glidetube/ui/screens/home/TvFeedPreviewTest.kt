package io.github.shivytyahoo.glidetube.ui.screens.home

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.model.Video
import org.junit.Test

class TvFeedPreviewTest {
    @Test
    fun `a plain video is previewable by id`() {
        assertThat(tvPreviewVideoId(video("abc"))).isEqualTo("abc")
    }

    @Test
    fun `a live video never previews`() {
        assertThat(tvPreviewVideoId(video("abc", isLive = true))).isNull()
    }

    @Test
    fun `an upcoming video never previews`() {
        assertThat(tvPreviewVideoId(video("abc", isUpcoming = true))).isNull()
    }

    @Test
    fun `a blank id never previews`() {
        assertThat(tvPreviewVideoId(video(""))).isNull()
    }

    @Test
    fun `no preview starts before focus has settled`() {
        val tracker = TvFeedPreviewSettleTracker()

        tracker.onFocusChanged("a", nowMs = 0L)

        assertThat(tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS - 1)).isNull()
    }

    @Test
    fun `the preview is due once focus has rested for the full settle delay`() {
        val tracker = TvFeedPreviewSettleTracker()

        tracker.onFocusChanged("a", nowMs = 100L)

        assertThat(tracker.settledVideoId(nowMs = 100L + TV_PREVIEW_SETTLE_MS)).isEqualTo("a")
    }

    @Test
    fun `the settle delay is 500 milliseconds`() {
        assertThat(TV_PREVIEW_SETTLE_MS).isEqualTo(500L)
    }

    @Test
    fun `the same stop never starts its preview twice`() {
        val tracker = TvFeedPreviewSettleTracker()
        tracker.onFocusChanged("a", nowMs = 0L)

        assertThat(tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS)).isEqualTo("a")
        assertThat(tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS + 10_000L)).isNull()
    }

    @Test
    fun `moving focus cancels the old preview and restarts the settle timer`() {
        val tracker = TvFeedPreviewSettleTracker()
        tracker.onFocusChanged("a", nowMs = 0L)

        assertThat(tracker.onFocusChanged("b", nowMs = TV_PREVIEW_SETTLE_MS))
            .isEqualTo(TvFeedPreviewDecision.Cancel)
        assertThat(tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS)).isNull()
        assertThat(tracker.settledVideoId(nowMs = 2 * TV_PREVIEW_SETTLE_MS)).isEqualTo("b")
    }

    @Test
    fun `moving focus cancels a preview that already started`() {
        val tracker = TvFeedPreviewSettleTracker()
        tracker.onFocusChanged("a", nowMs = 0L)
        tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS)

        assertThat(tracker.onFocusChanged("b", nowMs = TV_PREVIEW_SETTLE_MS + 1))
            .isEqualTo(TvFeedPreviewDecision.Cancel)
    }

    @Test
    fun `focus leaving the feed cancels the preview`() {
        val tracker = TvFeedPreviewSettleTracker()
        tracker.onFocusChanged("a", nowMs = 0L)
        tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS)

        assertThat(tracker.onFocusChanged(null, nowMs = TV_PREVIEW_SETTLE_MS + 1))
            .isEqualTo(TvFeedPreviewDecision.Cancel)
        assertThat(tracker.settledVideoId(nowMs = 10 * TV_PREVIEW_SETTLE_MS)).isNull()
    }

    @Test
    fun `focusing a card that cannot preview cancels the running preview`() {
        val tracker = TvFeedPreviewSettleTracker()
        tracker.onFocusChanged("a", nowMs = 0L)
        tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS)

        // A live card reports null as its preview id, like focus leaving the feed.
        assertThat(tracker.onFocusChanged(null, nowMs = TV_PREVIEW_SETTLE_MS + 1))
            .isEqualTo(TvFeedPreviewDecision.Cancel)
    }

    @Test
    fun `the first focus stop has nothing to cancel`() {
        val tracker = TvFeedPreviewSettleTracker()

        assertThat(tracker.onFocusChanged("a", nowMs = 0L)).isEqualTo(TvFeedPreviewDecision.Wait)
    }

    @Test
    fun `re-reporting the same focused card cancels nothing and keeps its timer`() {
        val tracker = TvFeedPreviewSettleTracker()
        tracker.onFocusChanged("a", nowMs = 0L)

        assertThat(tracker.onFocusChanged("a", nowMs = 100L)).isEqualTo(TvFeedPreviewDecision.Wait)
        assertThat(tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS)).isEqualTo("a")
    }

    @Test
    fun `an externally stopped preview may start again on the next settle`() {
        val tracker = TvFeedPreviewSettleTracker()
        tracker.onFocusChanged("a", nowMs = 0L)
        tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS)

        tracker.onPreviewStopped()

        assertThat(tracker.settledVideoId(nowMs = TV_PREVIEW_SETTLE_MS + 1)).isEqualTo("a")
    }

    @Test
    fun `a custom settle delay is honoured`() {
        val tracker = TvFeedPreviewSettleTracker(settleMs = 100L)
        tracker.onFocusChanged("a", nowMs = 0L)

        assertThat(tracker.settledVideoId(nowMs = 99L)).isNull()
        assertThat(tracker.settledVideoId(nowMs = 100L)).isEqualTo("a")
    }

    @Test
    fun `preview is allowed only on a capable tv on an unmetered network`() {
        assertThat(tvPreviewAllowed(isLowRamTv = false, isMeteredNetwork = false, batterySaver = false)).isTrue()
        assertThat(tvPreviewAllowed(isLowRamTv = true, isMeteredNetwork = false, batterySaver = false)).isFalse()
        assertThat(tvPreviewAllowed(isLowRamTv = false, isMeteredNetwork = true, batterySaver = false)).isFalse()
        assertThat(tvPreviewAllowed(isLowRamTv = false, isMeteredNetwork = false, batterySaver = true)).isFalse()
    }

    private fun video(
        id: String,
        isLive: Boolean = false,
        isUpcoming: Boolean = false,
    ): Video =
        Video(
            id = id,
            title = id,
            channelName = "Channel",
            channelId = "channel",
            thumbnailUrl = "thumbnail",
            duration = 60,
            viewCount = 1,
            uploadDate = "today",
            isLive = isLive,
            isUpcoming = isUpcoming,
        )
}
