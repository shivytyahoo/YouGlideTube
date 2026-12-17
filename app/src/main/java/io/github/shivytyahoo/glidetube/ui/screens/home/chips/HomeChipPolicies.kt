package io.github.shivytyahoo.glidetube.ui.screens.home.chips

/** Tuning for the Home chips, in one place. */
internal object HomeChipParams {
    const val MAX_VIDEOS = 40
    const val LOAD_MORE_PAGE_SIZE = 20
}

/**
 * Loaded chip results, each fresh for its chip's time to live.
 *
 * Bounded three ways so a long session cannot retain every chip ever opened, each grown
 * by endless load-more: at most [maxEntries] chips (least recently used out first), at
 * most [maxTotalVideos] videos across them, and each feed slides inside
 * [maxVideosPerFeed]. Expired entries are evicted on read and swept on write instead of
 * sitting in the map until their chip happens to be reopened.
 */
internal class ChipResultCache(
    private var maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private var maxTotalVideos: Int = DEFAULT_MAX_TOTAL_VIDEOS,
    private var maxVideosPerFeed: Int = DEFAULT_MAX_VIDEOS_PER_FEED,
) {
    private class Entry(
        val feed: ChipFeed,
        val storedAtMs: Long,
        val ttlMs: Long,
    )

    // Access-ordered: reading a chip makes it the most recently used.
    private val entries = LinkedHashMap<String, Entry>(0, 0.75f, true)

    /** The surface's bounds, handed down once the form factor is known; trims what is held. */
    @Synchronized
    fun configure(
        maxEntries: Int,
        maxTotalVideos: Int,
        maxVideosPerFeed: Int,
    ) {
        this.maxEntries = maxEntries
        this.maxTotalVideos = maxTotalVideos
        this.maxVideosPerFeed = maxVideosPerFeed
        trimToBounds(protectedKey = null)
    }

    @Synchronized
    fun get(
        chip: HomeChip,
        now: Long,
    ): ChipFeed? {
        val entry = entries[chip.key] ?: return null
        if (now - entry.storedAtMs >= chip.ttlMs) {
            entries.remove(chip.key)
            return null
        }
        return entry.feed
    }

    @Synchronized
    fun put(
        chip: HomeChip,
        feed: ChipFeed,
        now: Long,
    ) {
        evictExpired(now)
        entries[chip.key] = Entry(bounded(feed), now, chip.ttlMs)
        trimToBounds(protectedKey = chip.key)
    }

    /** Swaps in an updated result without renewing its time to live. */
    @Synchronized
    fun replace(
        chip: HomeChip,
        feed: ChipFeed,
    ) {
        entries[chip.key]?.let { entries[chip.key] = Entry(bounded(feed), it.storedAtMs, it.ttlMs) }
        trimToBounds(protectedKey = chip.key)
    }

    /** Chips whose fresh result was empty: hidden until it expires. */
    @Synchronized
    fun emptyKeys(
        chips: List<HomeChip>,
        now: Long,
    ): Set<String> = chips.filter { get(it, now) == ChipFeed.Empty }.mapTo(HashSet()) { it.key }

    /**
     * Memory-pressure shed: every cached chip except [keepKey] (the one on screen) goes;
     * a critical shed drops that one too — the published feed still shows, only the
     * re-open cache is lost.
     */
    @Synchronized
    fun shed(
        keepKey: String?,
        critical: Boolean,
    ) {
        if (critical || keepKey == null) {
            entries.clear()
        } else {
            entries.keys.retainAll(setOf(keepKey))
        }
    }

    /** One feed inside its window: load-more slides the head off, the tail always lands. */
    private fun bounded(feed: ChipFeed): ChipFeed =
        if (feed is ChipFeed.Videos && feed.videos.size > maxVideosPerFeed) {
            feed.copy(videos = ArrayList(feed.videos.subList(feed.videos.size - maxVideosPerFeed, feed.videos.size)))
        } else {
            feed
        }

    private fun evictExpired(now: Long) {
        entries.entries.removeAll { now - it.value.storedAtMs >= it.value.ttlMs }
    }

    private fun trimToBounds(protectedKey: String?) {
        while (entries.size > maxEntries || totalVideos() > maxTotalVideos) {
            val eldest = entries.keys.firstOrNull { it != protectedKey } ?: break
            entries.remove(eldest)
        }
    }

    private fun totalVideos(): Int = entries.values.sumOf { (it.feed as? ChipFeed.Videos)?.videos?.size ?: 0 }

    private companion object {
        const val DEFAULT_MAX_ENTRIES = 12
        const val DEFAULT_MAX_TOTAL_VIDEOS = 1_200
        const val DEFAULT_MAX_VIDEOS_PER_FEED = 300
    }
}
