package io.github.shivytyahoo.glidetube.player

import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.data.local.ThumbnailQuality
import org.junit.Test

class TvMemoryPolicyTest {
    @Test
    fun `shorts pool is two players on TV and three on mobile`() {
        assertThat(TvMemoryPolicy.shortsPoolSize(isTv = true)).isEqualTo(2)
        assertThat(TvMemoryPolicy.shortsPoolSize(isTv = false)).isEqualTo(3)
    }

    @Test
    fun `shorts prefetch is four ahead on TV and twelve on mobile`() {
        assertThat(TvMemoryPolicy.shortsPrefetchAhead(isTv = true)).isEqualTo(4)
        assertThat(TvMemoryPolicy.shortsPrefetchTrigger(isTv = true)).isEqualTo(2)
        assertThat(TvMemoryPolicy.shortsPrefetchAhead(isTv = false)).isEqualTo(12)
        assertThat(TvMemoryPolicy.shortsPrefetchTrigger(isTv = false)).isEqualTo(6)
    }

    @Test
    fun `disk read-ahead is off by default on TV and on on mobile`() {
        assertThat(TvMemoryPolicy.readAheadEnabledByDefault(isTv = true)).isFalse()
        assertThat(TvMemoryPolicy.readAheadEnabledByDefault(isTv = false)).isFalse()
    }

    @Test
    fun `long buffer never engages on a 2GB TV but is untouched elsewhere`() {
        assertThat(TvMemoryPolicy.longBufferAllowed(isTv = true, memoryClassMb = 256)).isFalse()
        assertThat(TvMemoryPolicy.longBufferAllowed(isTv = true, memoryClassMb = 512)).isFalse()
        assertThat(TvMemoryPolicy.longBufferAllowed(isTv = true, memoryClassMb = 1024)).isTrue()
        assertThat(TvMemoryPolicy.longBufferAllowed(isTv = false, memoryClassMb = 256)).isTrue()
    }

    @Test
    fun `sabr prewarm is skipped only on a low-RAM TV`() {
        assertThat(TvMemoryPolicy.skipSabrPrewarm(isTv = true, memoryClassMb = 256)).isTrue()
        assertThat(TvMemoryPolicy.skipSabrPrewarm(isTv = true, memoryClassMb = 512)).isTrue()
        assertThat(TvMemoryPolicy.skipSabrPrewarm(isTv = true, memoryClassMb = 1024)).isFalse()
        assertThat(TvMemoryPolicy.skipSabrPrewarm(isTv = false, memoryClassMb = 256)).isFalse()
    }

    @Test
    fun `background sabr upgrade is gated on a low-RAM TV only`() {
        assertThat(TvMemoryPolicy.backgroundSabrUpgradeAllowed(isTv = true, memoryClassMb = 256)).isFalse()
        assertThat(TvMemoryPolicy.backgroundSabrUpgradeAllowed(isTv = true, memoryClassMb = 1024)).isTrue()
        assertThat(TvMemoryPolicy.backgroundSabrUpgradeAllowed(isTv = false, memoryClassMb = 256)).isTrue()
    }

    @Test
    fun `no background checks are scheduled on TV`() {
        assertThat(TvMemoryPolicy.scheduleBackgroundChecks(isTv = true)).isFalse()
        assertThat(TvMemoryPolicy.scheduleBackgroundChecks(isTv = false)).isTrue()
    }

    @Test
    fun `TV thumbnails drop HIGH to MEDIUM and leave the rest alone`() {
        assertThat(TvMemoryPolicy.thumbnailQualityForTv(ThumbnailQuality.HIGH)).isEqualTo(ThumbnailQuality.MEDIUM)
        assertThat(TvMemoryPolicy.thumbnailQualityForTv(ThumbnailQuality.MEDIUM)).isEqualTo(ThumbnailQuality.MEDIUM)
        assertThat(TvMemoryPolicy.thumbnailQualityForTv(ThumbnailQuality.LOW)).isEqualTo(ThumbnailQuality.LOW)
        assertThat(TvMemoryPolicy.thumbnailQualityForTv(ThumbnailQuality.OFF)).isEqualTo(ThumbnailQuality.OFF)
    }

    @Test
    fun `guest fan-out is cut on TV`() {
        assertThat(TvMemoryPolicy.guestHistorySeeds(isTv = true)).isEqualTo(6)
        assertThat(TvMemoryPolicy.guestHistorySeeds(isTv = false)).isEqualTo(20)
        assertThat(TvMemoryPolicy.guestLikedChannels(isTv = true)).isEqualTo(2)
        assertThat(TvMemoryPolicy.guestLikedChannels(isTv = false)).isEqualTo(4)
        assertThat(TvMemoryPolicy.guestKeywords(isTv = true)).isEqualTo(2)
        assertThat(TvMemoryPolicy.guestKeywords(isTv = false)).isEqualTo(5)
        assertThat(TvMemoryPolicy.guestTimeKeywords(isTv = true)).isEqualTo(1)
        assertThat(TvMemoryPolicy.guestStarterSeeds(isTv = true)).isEqualTo(2)
        assertThat(TvMemoryPolicy.guestStarterSeeds(isTv = false)).isEqualTo(4)
    }

    @Test
    fun `haze is on unless the TV is low-RAM, whatever battery saver says`() {
        assertThat(TvMemoryPolicy.hazeEnabled(isLowRamTv = false)).isTrue()
        assertThat(TvMemoryPolicy.hazeEnabled(isLowRamTv = true)).isFalse()
    }

    @Test
    fun `battery saver applies on mobile only, never on TV`() {
        assertThat(TvMemoryPolicy.batterySaverApplies(isTv = false)).isTrue()
        assertThat(TvMemoryPolicy.batterySaverApplies(isTv = true)).isFalse()
    }

    @Test
    fun `feed trim keeps the look-back rows above the viewport and caps the rest`() {
        val videos = (0 until 150).map { it }
        val trimmed = TvMemoryPolicy.trimFeedForTv(videos, lastVisibleIndex = 130)
        assertThat(trimmed).containsExactlyElementsIn((110 until 150).toList()).inOrder()
        assertThat(trimmed).hasSize(40)
    }

    @Test
    fun `feed trim drops rows far above the viewport once the feed passes the cap`() {
        val videos = (0 until 150).map { it }
        val trimmed = TvMemoryPolicy.trimFeedForTv(videos, lastVisibleIndex = 50)
        assertThat(trimmed).containsExactlyElementsIn((30 until 150).toList()).inOrder()
        assertThat(trimmed).hasSize(120)
    }

    @Test
    fun `feed trim does nothing when nothing is far above the viewport`() {
        val videos = (0 until 150).map { it }
        assertThat(TvMemoryPolicy.trimFeedForTv(videos, lastVisibleIndex = 10)).isSameInstanceAs(videos)
        assertThat(TvMemoryPolicy.trimFeedForTv(videos, lastVisibleIndex = -1)).isSameInstanceAs(videos)
        val short = (0 until 100).map { it }
        assertThat(TvMemoryPolicy.trimFeedForTv(short, lastVisibleIndex = 90)).isSameInstanceAs(short)
    }

    @Test
    fun `feed trim returns a copy, not a view of the dropped rows`() {
        val videos = (0 until 150).map { it }.toMutableList()
        val trimmed = TvMemoryPolicy.trimFeedForTv(videos, lastVisibleIndex = 130)
        videos[0] = -1
        assertThat(trimmed.first()).isEqualTo(110)
    }

    @Test
    fun `feed cap drops the tail past 120 videos`() {
        val videos = (0 until 150).map { it }
        assertThat(TvMemoryPolicy.capFeedForTv(videos)).containsExactlyElementsIn((0 until 120).toList()).inOrder()
        val short = (0 until 100).map { it }
        assertThat(TvMemoryPolicy.capFeedForTv(short)).isSameInstanceAs(short)
    }

    @Test
    fun `image memory cache is a fifth of the heap on a low-RAM TV and a tenth elsewhere`() {
        assertThat(TvMemoryPolicy.imageMemoryCacheShare(isTv = true, memoryClassMb = 256)).isEqualTo(0.20)
        assertThat(TvMemoryPolicy.imageMemoryCacheShare(isTv = true, memoryClassMb = 512)).isEqualTo(0.20)
        assertThat(TvMemoryPolicy.imageMemoryCacheShare(isTv = true, memoryClassMb = 1024)).isEqualTo(0.10)
        assertThat(TvMemoryPolicy.imageMemoryCacheShare(isTv = false, memoryClassMb = 256)).isEqualTo(0.10)
    }

    @Test
    fun `thumbnail crossfade is off on any TV and on weak phones only`() {
        assertThat(TvMemoryPolicy.thumbnailCrossfadeEnabled(isTv = true, isWeakDevice = false)).isFalse()
        assertThat(TvMemoryPolicy.thumbnailCrossfadeEnabled(isTv = true, isWeakDevice = true)).isFalse()
        assertThat(TvMemoryPolicy.thumbnailCrossfadeEnabled(isTv = false, isWeakDevice = true)).isFalse()
        assertThat(TvMemoryPolicy.thumbnailCrossfadeEnabled(isTv = false, isWeakDevice = false)).isTrue()
    }

    @Test
    fun `appending to a full TV feed slides the window and keeps the new tail`() {
        val current = (0 until 120).toList()
        val appended = (120 until 140).toList()
        val updated = TvMemoryPolicy.appendFeedForTv(current, appended)
        assertThat(updated).containsExactlyElementsIn((20 until 140).toList()).inOrder()
        // The next page lands too: the window never stops accepting load-more.
        val again = TvMemoryPolicy.appendFeedForTv(updated, (140 until 160).toList())
        assertThat(again).containsExactlyElementsIn((40 until 160).toList()).inOrder()
    }

    @Test
    fun `appending below the TV cap keeps the whole feed`() {
        assertThat(TvMemoryPolicy.appendFeedForTv(listOf(1, 2), listOf(3))).containsExactly(1, 2, 3).inOrder()
        assertThat(TvMemoryPolicy.appendFeedForTv(listOf(1, 2), emptyList())).containsExactly(1, 2).inOrder()
    }

    @Test
    fun `the Home Shorts shelf slides inside its cap, tighter on TV`() {
        val shorts = (0 until 200).toList()
        assertThat(TvMemoryPolicy.capShorts(shorts, isTv = true)).containsExactlyElementsIn((140 until 200).toList()).inOrder()
        assertThat(TvMemoryPolicy.capShorts(shorts, isTv = false)).containsExactlyElementsIn((80 until 200).toList()).inOrder()
        assertThat(TvMemoryPolicy.capShorts(listOf(1, 2), isTv = true)).containsExactly(1, 2).inOrder()
    }

    @Test
    fun `paging retention is finite on TV and generous but finite on mobile`() {
        assertThat(TvMemoryPolicy.pagingMaxSize(isTv = true)).isEqualTo(120)
        assertThat(TvMemoryPolicy.pagingMaxSize(isTv = false)).isEqualTo(600)
    }

    @Test
    fun `comments prefetch and retention shrink on a low-RAM TV only`() {
        assertThat(TvMemoryPolicy.commentsPrefetchPages(isTv = true, memoryClassMb = 256)).isEqualTo(1)
        assertThat(TvMemoryPolicy.commentsMaxRetained(isTv = true, memoryClassMb = 256)).isEqualTo(120)
        assertThat(TvMemoryPolicy.commentsPrefetchPages(isTv = true, memoryClassMb = 1024)).isEqualTo(2)
        assertThat(TvMemoryPolicy.commentsMaxRetained(isTv = true, memoryClassMb = 1024)).isEqualTo(120)
        assertThat(TvMemoryPolicy.commentsPrefetchPages(isTv = false, memoryClassMb = 256)).isEqualTo(3)
        assertThat(TvMemoryPolicy.commentsMaxRetained(isTv = false, memoryClassMb = 256)).isEqualTo(400)
    }

    @Test
    fun `chip and shorts bounds are tighter on TV`() {
        assertThat(TvMemoryPolicy.chipMaxVideosPerFeed(isTv = true)).isEqualTo(120)
        assertThat(TvMemoryPolicy.chipCacheEntries(isTv = true)).isEqualTo(6)
        assertThat(TvMemoryPolicy.chipCacheMaxVideos(isTv = true)).isEqualTo(360)
        assertThat(TvMemoryPolicy.shortsQueueMax(isTv = true)).isEqualTo(60)
        assertThat(TvMemoryPolicy.shortsSeenMax(isTv = true)).isEqualTo(600)
        assertThat(TvMemoryPolicy.shortsQueueMax(isTv = false)).isEqualTo(300)
    }

    @Test
    fun `retained window slides instead of stopping at the cap`() {
        assertThat(TvMemoryPolicy.retainedWindow(isTv = true)).isEqualTo(120)
        assertThat(TvMemoryPolicy.retainedWindow(isTv = false)).isEqualTo(400)
        val page = (1..150).toList()
        assertThat(TvMemoryPolicy.slideWindow(page, max = 120)).isEqualTo((31..150).toList())
        // A later page still lands whole at the tail: paging is endless, memory is not.
        val next = TvMemoryPolicy.slideWindow(TvMemoryPolicy.slideWindow(page, 120) + (151..180), max = 120)
        assertThat(next).hasSize(120)
        assertThat(next.last()).isEqualTo(180)
        assertThat(TvMemoryPolicy.slideWindow(listOf(1, 2), max = 120)).containsExactly(1, 2)
    }
}
