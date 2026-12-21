package io.github.shivytyahoo.glidetube.utils

import android.content.Context
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import io.github.shivytyahoo.glidetube.data.local.ThumbnailQuality
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Warms the disk cache for the thumbnails just past the first screen of the TV home feed, so
 * scrolling into them reads from disk instead of opening a network fetch per card.
 *
 * The official TV app prefetches its home feed in the background for the same reason; the
 * equivalent here is narrower on purpose: the fetch never touches the main thread, never
 * populates the memory cache (the decoded bitmaps of cards the viewer has not reached would
 * evict the visible ones), and is bounded to two screens past the first. The caller keeps
 * [alreadyWarmed] across feed updates so a video is warmed once per home session, and gates
 * the call on an unmetered network.
 *
 * Warming runs in its own bounded lane ([PREFETCH_CONCURRENCY] at a time) instead of landing
 * two dozen requests in the image queue at once: visible cards must never wait behind
 * warm-ahead work for the same host.
 */
object ThumbnailPrefetcher {
    /** Warm-ahead requests in flight at once; visible cards keep the rest of the lane. */
    internal const val PREFETCH_CONCURRENCY = 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lane = Semaphore(PREFETCH_CONCURRENCY)

    /**
     * The videos past the first screen worth warming, in feed order. Pure, so the window is
     * unit-testable without Coil: the first screen is already on screen, the tail past
     * [maxCount] is a load-more away, and a video already warmed is never warmed twice.
     */
    fun selectPrefetchTargets(
        videos: List<Video>,
        alreadyWarmed: Set<String>,
        firstScreenCount: Int = TvMemoryPolicy.TV_THUMBNAIL_PREFETCH_FIRST_SCREEN,
        maxCount: Int = TvMemoryPolicy.TV_THUMBNAIL_PREFETCH_MAX,
    ): List<Video> {
        if (videos.size <= firstScreenCount || maxCount <= 0) return emptyList()
        return videos
            .drop(firstScreenCount)
            .filter { it.id.isNotBlank() && it.id !in alreadyWarmed }
            .take(maxCount)
    }

    /**
     * Queues a disk-only load for the first thumbnail candidate of each selected video — the
     * same URL the card itself requests first, so the warm lands on the exact disk entry the
     * scroll will read. Returns the ids actually queued; the caller records them in
     * [alreadyWarmed].
     */
    fun prefetchUpcoming(
        imageLoader: ImageLoader,
        context: Context,
        videos: List<Video>,
        alreadyWarmed: MutableSet<String>,
        quality: ThumbnailQuality = ThumbnailQuality.MEDIUM,
    ): List<String> {
        if (quality == ThumbnailQuality.OFF) return emptyList()
        val targets = selectPrefetchTargets(videos, alreadyWarmed)
        val enqueued = ArrayList<String>(targets.size)
        for (video in targets) {
            val url =
                ThumbnailUrlResolver
                    .resolveVideoThumbnailCandidates(video.id, video.thumbnailUrl, quality, portrait = false)
                    .firstOrNull()
                    ?: continue
            val request =
                ImageRequest
                    .Builder(context)
                    .data(url)
                    // Warm the disk entry only: a 1x1 decode costs nothing next to decoding
                    // 24 full thumbnails and discarding them during the first scroll.
                    .size(1, 1)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            scope.launch {
                lane.withPermit {
                    runCatching { imageLoader.execute(request) }
                }
            }
            alreadyWarmed.add(video.id)
            enqueued.add(video.id)
        }
        return enqueued
    }
}
