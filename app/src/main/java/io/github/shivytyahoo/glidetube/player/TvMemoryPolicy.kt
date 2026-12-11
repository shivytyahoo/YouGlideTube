package io.github.shivytyahoo.glidetube.player

import android.app.ActivityManager
import android.content.Context
import io.github.shivytyahoo.glidetube.data.local.ThumbnailQuality
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactor
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactorDetector
import io.github.shivytyahoo.glidetube.player.config.DeviceCapabilities

/**
 * The TV memory rules for a 2 GB television: one place for every TV-gated
 * memory decision, so the call sites stay one-liners and the numbers stay
 * unit-testable without a device. Mobile behaviour is the default in every
 * function — a TV value is only returned when [isTv] is true.
 *
 * The numbers come from the diagnosis, not from tuning: a 2 GB TV reports a
 * 256 MB memory class, so phone-sized buffers, a 10-minute disk read-ahead,
 * three Shorts players and an unbounded feed all compete for the same RAM
 * the leanback UI needs. Nothing here touches codec, rung, ABR or load
 * control sizing — that belongs to the playback work.
 */
object TvMemoryPolicy {
    /** How many feed videos a TV keeps before the tail is dropped. */
    const val TV_MAX_RETAINED_VIDEOS = 120

    /** Rows kept above the viewport when the feed is trimmed, so scrolling back still works. */
    const val TV_FEED_LOOKBACK_ROWS = 20

    /** Shorts players alive at once: the current reel plus one neighbour, not two. */
    const val TV_SHORTS_POOL_SIZE = 2
    const val MOBILE_SHORTS_POOL_SIZE = 3

    /** Shorts queue prefetch on TV: one screen ahead, not a dozen reels. */
    const val TV_SHORTS_PREFETCH_AHEAD = 4
    const val TV_SHORTS_PREFETCH_TRIGGER = 2
    const val MOBILE_SHORTS_PREFETCH_AHEAD = 12
    const val MOBILE_SHORTS_PREFETCH_TRIGGER = 6

    /** A TV at or below this memory class is a 2 GB box for every rule below. */
    const val LOW_RAM_TV_MEMORY_CLASS_MB = 512

    /** Guest-feed fan-out on TV: fewer seeds, fewer keywords, no neighbour crawl. */
    const val GUEST_TV_HISTORY_SEEDS = 6
    const val GUEST_MOBILE_HISTORY_SEEDS = 20
    const val GUEST_TV_LIKED_CHANNELS = 2
    const val GUEST_MOBILE_LIKED_CHANNELS = 4
    const val GUEST_TV_KEYWORDS = 2
    const val GUEST_MOBILE_KEYWORDS = 5
    const val GUEST_TV_TIME_KEYWORDS = 1
    const val GUEST_MOBILE_TIME_KEYWORDS = 2
    const val GUEST_TV_STARTER_SEEDS = 2
    const val GUEST_MOBILE_STARTER_SEEDS = 4

    /** TV detection, shared by every gate so they cannot drift apart. */
    fun isTv(context: Context): Boolean = DeviceFormFactorDetector.detect(context) == DeviceFormFactor.TV

    fun memoryClassMb(context: Context): Int {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return activityManager?.memoryClass ?: 256
    }

    /** A television whose heap puts it in the 2 GB class. */
    fun isLowRamTv(context: Context): Boolean = isTv(context) && memoryClassMb(context) <= LOW_RAM_TV_MEMORY_CLASS_MB

    fun isLowRamTv(
        isTv: Boolean,
        memoryClassMb: Int,
    ): Boolean = isTv && memoryClassMb <= LOW_RAM_TV_MEMORY_CLASS_MB

    fun shortsPoolSize(isTv: Boolean): Int = if (isTv) TV_SHORTS_POOL_SIZE else MOBILE_SHORTS_POOL_SIZE

    fun shortsPrefetchAhead(isTv: Boolean): Int = if (isTv) TV_SHORTS_PREFETCH_AHEAD else MOBILE_SHORTS_PREFETCH_AHEAD

    fun shortsPrefetchTrigger(isTv: Boolean): Int = if (isTv) TV_SHORTS_PREFETCH_TRIGGER else MOBILE_SHORTS_PREFETCH_TRIGGER

    /** Disk read-ahead is off by default on TV: the sustained network and disk I/O costs more than it saves there. */
    fun readAheadEnabledByDefault(isTv: Boolean): Boolean = !isTv

    /**
     * Share of the app heap Coil may hold as decoded thumbnails. The official TV app keeps its
     * shelf images decoded in a GPU-backed image cache, so scrolling never waits on a decode;
     * our 10% share holds only ~28 MEDIUM bitmaps on a 256 MB heap, and scrolling two rows
     * evicts the row just left — every scroll back re-decodes. A low-RAM TV gets 20% (~56
     * bitmaps, about five rows), which covers the visible shelves and their neighbours. The
     * pixels of a hardware bitmap live outside the Java heap, and `onTrimMemory` still clears
     * the cache under pressure, so the larger share costs GPU memory, not player headroom.
     * Anything that is not a low-RAM TV keeps the 10% share.
     */
    const val IMAGE_MEMORY_CACHE_SHARE = 0.10
    const val TV_IMAGE_MEMORY_CACHE_SHARE = 0.20

    fun imageMemoryCacheShare(
        isTv: Boolean,
        memoryClassMb: Int,
    ): Double = if (isLowRamTv(isTv, memoryClassMb)) TV_IMAGE_MEMORY_CACHE_SHARE else IMAGE_MEMORY_CACHE_SHARE

    /** Context form of [imageMemoryCacheShare], for the image-loader provider. */
    fun imageMemoryCacheShare(context: Context): Double = imageMemoryCacheShare(isTv(context), memoryClassMb(context))

    /**
     * Crossfade on a thumbnail is a short alpha animation — a recomposition per frame for every
     * card that appears while scrolling. The official TV app pops images in with no fade; on a
     * 2 GB TV the fade is per-frame work during exactly the scroll it should stay out of, so
     * TV never crossfades. Weak phones keep the existing off as well.
     */
    fun thumbnailCrossfadeEnabled(
        isTv: Boolean,
        isWeakDevice: Boolean,
    ): Boolean = !isTv && !isWeakDevice

    /** Context form of [thumbnailCrossfadeEnabled], for the image-loader provider. */
    fun thumbnailCrossfadeEnabled(context: Context): Boolean =
        thumbnailCrossfadeEnabled(isTv(context), DeviceCapabilities.isWeakDevice(context))

    /** TV home shows about three rows of four cards, so the first screen is twelve thumbnails. */
    const val TV_THUMBNAIL_PREFETCH_FIRST_SCREEN = 12

    /** Thumbnails warmed ahead of the scroll position: two further screens, no more. */
    const val TV_THUMBNAIL_PREFETCH_MAX = 24

    /**
     * The long buffer never engages on a 2 GB TV: its 150 MB TV target is a
     * quarter of the box's RAM, and the plain buffer stays below it. The user
     * can still turn the switch on — it just does nothing on such a TV.
     */
    fun longBufferAllowed(
        isTv: Boolean,
        memoryClassMb: Int,
    ): Boolean = !isLowRamTv(isTv, memoryClassMb)

    /** The startup SABR warm is skipped on a 2 GB TV; the first video that needs SABR mints on demand instead. */
    fun skipSabrPrewarm(context: Context): Boolean = isLowRamTv(context)

    fun skipSabrPrewarm(
        isTv: Boolean,
        memoryClassMb: Int,
    ): Boolean = isLowRamTv(isTv, memoryClassMb)

    /**
     * The background SABR upgrade after a direct extraction succeeds. Gating
     * it changes nothing about the wall fallback: when direct extraction
     * fails, the ladder still tries the SABR clients on its own.
     */
    fun backgroundSabrUpgradeAllowed(context: Context): Boolean = !isLowRamTv(context)

    fun backgroundSabrUpgradeAllowed(
        isTv: Boolean,
        memoryClassMb: Int,
    ): Boolean = !isLowRamTv(isTv, memoryClassMb)

    /** No subscription, update or comment-interaction checks are scheduled on TV at all. */
    fun scheduleBackgroundChecks(isTv: Boolean): Boolean = !isTv

    /**
     * TV cards are about 576 px wide, so the MEDIUM tier (sddefault, 640x360)
     * already covers them with roughly four times fewer pixels than HIGH
     * (hq720, 1280x720) — less decode per scroll frame, and more bitmaps fit
     * the same memory cache. OFF stays OFF.
     */
    fun thumbnailQualityForTv(quality: ThumbnailQuality): ThumbnailQuality =
        if (quality == ThumbnailQuality.HIGH) ThumbnailQuality.MEDIUM else quality

    fun guestHistorySeeds(isTv: Boolean): Int = if (isTv) GUEST_TV_HISTORY_SEEDS else GUEST_MOBILE_HISTORY_SEEDS

    fun guestLikedChannels(isTv: Boolean): Int = if (isTv) GUEST_TV_LIKED_CHANNELS else GUEST_MOBILE_LIKED_CHANNELS

    fun guestKeywords(isTv: Boolean): Int = if (isTv) GUEST_TV_KEYWORDS else GUEST_MOBILE_KEYWORDS

    fun guestTimeKeywords(isTv: Boolean): Int = if (isTv) GUEST_TV_TIME_KEYWORDS else GUEST_MOBILE_TIME_KEYWORDS

    fun guestStarterSeeds(isTv: Boolean): Int = if (isTv) GUEST_TV_STARTER_SEEDS else GUEST_MOBILE_STARTER_SEEDS

    /**
     * Battery saver is a mobile setting: the TV build is already light, so the
     * preference never trims anything on TV. Callers that read the preference
     * directly, outside composition, check this first.
     */
    fun batterySaverApplies(isTv: Boolean): Boolean = !isTv

    /** A low-RAM TV gets no glass blur: opaque surfaces instead of a per-frame full-screen blur. */
    fun hazeEnabled(isLowRamTv: Boolean): Boolean = !isLowRamTv

    fun isWeakTv(context: Context): Boolean = isTv(context) && DeviceCapabilities.isWeakDevice(context)

    /**
     * The retained feed on TV: at most [TV_MAX_RETAINED_VIDEOS] rows, keeping
     * [TV_FEED_LOOKBACK_ROWS] rows above the viewport so scrolling back still
     * works. Returns the same list when nothing needs dropping. The result is
     * a copy, never a sub-list view — a view would keep the whole backing
     * list alive and the trim would save nothing.
     */
    fun <T> trimFeedForTv(
        videos: List<T>,
        lastVisibleIndex: Int,
    ): List<T> {
        if (videos.size <= TV_MAX_RETAINED_VIDEOS || lastVisibleIndex < 0) return videos
        val firstKept = (lastVisibleIndex - TV_FEED_LOOKBACK_ROWS).coerceAtLeast(0)
        if (firstKept == 0) return videos
        val end = minOf(videos.size, firstKept + TV_MAX_RETAINED_VIDEOS)
        return ArrayList(videos.subList(firstKept, end))
    }

    /** Drops the tail past [TV_MAX_RETAINED_VIDEOS]; the rows below the viewport, which load-more refetches. */
    fun <T> capFeedForTv(videos: List<T>): List<T> =
        if (videos.size > TV_MAX_RETAINED_VIDEOS) videos.take(TV_MAX_RETAINED_VIDEOS) else videos
}
