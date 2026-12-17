package io.github.shivytyahoo.glidetube.ui.screens.home

import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy

/**
 * Process-lifetime in-memory cache for the Home feed.
 *
 * Survives ViewModel recreation (which happens when the user navigates away
 * from Home and comes back via the bottom nav), preventing an unwanted
 * network reload on every tab switch. The cache expires after [CACHE_TTL_MS]
 * (default 30 minutes) and is explicitly cleared when the user pulls-to-refresh.
 */
internal object HomeFeedCache {
    private const val CACHE_TTL_MS = 30 * 60 * 1000L // 30 minutes

    @Volatile var videos: List<Video> = emptyList()
        private set

    @Volatile var shorts: List<Video> = emptyList()
        private set

    @Volatile var timestamp: Long = 0L
        private set

    fun isFresh(): Boolean = videos.isNotEmpty() && (System.currentTimeMillis() - timestamp) < CACHE_TTL_MS

    fun update(
        newVideos: List<Video>,
        newShorts: List<Video>,
    ) {
        videos = newVideos
        // The shelf appends a page of reels with every feed page; the process-lifetime
        // copy keeps only the freshest window, never the whole session's shelf.
        shorts = TvMemoryPolicy.capShorts(newShorts, isTv = false)
        timestamp = System.currentTimeMillis()
    }

    fun clear() {
        videos = emptyList()
        shorts = emptyList()
        timestamp = 0L
    }

    /**
     * The memory-pressure shed: on TV the cache is a second retained copy of
     * the whole feed, so the tail past [TvMemoryPolicy.TV_MAX_RETAINED_VIDEOS]
     * is dropped. The live feed trims the same way from the viewport; this
     * covers the copy the ViewModel is not holding. No-op on a short feed.
     */
    fun trimForTv() {
        videos = TvMemoryPolicy.capFeedForTv(videos)
        shorts = TvMemoryPolicy.capShorts(shorts, isTv = true)
    }

    /**
     * Remove videos by blocked channel/topic from the cached feed without
     * requiring a network refetch, keeping the cache TTL alive.
     */
    fun filterOut(
        channelId: String? = null,
        videoId: String? = null,
    ) {
        if (channelId != null) {
            videos = videos.filter { it.channelId != channelId }
            shorts = shorts.filter { it.channelId != channelId }
        }
        if (videoId != null) {
            videos = videos.filter { it.id != videoId }
            shorts = shorts.filter { it.id != videoId }
        }
    }
}
