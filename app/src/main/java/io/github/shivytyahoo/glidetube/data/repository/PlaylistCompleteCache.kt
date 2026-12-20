package io.github.shivytyahoo.glidetube.data.repository

/**
 * The remembered whole playlists behind [YouTubePlaylistRepository]: a small
 * least-recently-used cache with a total video budget, not an ever-growing map.
 * One playlist can hold about 6,000 videos, so remembering every playlist opened
 * in a session would keep tens of thousands of rows alive on a 2 GB TV. Entries
 * expire after [ttlMs]; expired entries are evicted on every read and write, the
 * least recently used entries leave until both budgets hold, and a single list
 * larger than the whole budget is never retained (its caller still gets it).
 *
 * Pure and clock-injected so the eviction rules are unit-testable without a device.
 */
internal class PlaylistCompleteCache(
    private val maxEntries: Int = MAX_ENTRIES,
    private val maxTotalVideos: Int = MAX_TOTAL_VIDEOS,
    private val ttlMs: Long = TTL_MS,
) {
    private data class Entry(
        val page: RemotePlaylistPage,
        val loadedAtMs: Long,
    )

    // Access-ordered: reading an entry makes it the most recently used.
    private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)

    @Synchronized
    fun get(
        playlistId: String,
        nowMs: Long,
    ): RemotePlaylistPage? {
        evictExpired(nowMs)
        return entries[playlistId]?.page
    }

    @Synchronized
    fun put(
        playlistId: String,
        page: RemotePlaylistPage,
        nowMs: Long,
    ) {
        evictExpired(nowMs)
        entries.remove(playlistId)
        if (page.videos.size > maxTotalVideos) return
        entries[playlistId] = Entry(page.copy(continuation = null), nowMs)
        trimToBudget()
    }

    @Synchronized
    fun remove(playlistId: String) {
        entries.remove(playlistId)
    }

    /** Drops everything re-fetchable under memory pressure; [critical] also drops the freshest entry. */
    @Synchronized
    fun shed(
        critical: Boolean,
        nowMs: Long,
    ) {
        evictExpired(nowMs)
        if (critical) {
            entries.clear()
            return
        }
        // Keep only the most recently used entry within half the video budget.
        while (entries.size > 1 || totalVideos() > maxTotalVideos / 2) {
            val eldest = entries.keys.firstOrNull() ?: return
            entries.remove(eldest)
        }
    }

    @Synchronized
    fun size(): Int = entries.size

    @Synchronized
    fun totalVideos(): Int = entries.values.sumOf { it.page.videos.size }

    private fun evictExpired(nowMs: Long) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            if (nowMs - iterator.next().value.loadedAtMs >= ttlMs) iterator.remove()
        }
    }

    private fun trimToBudget() {
        while (entries.size > maxEntries || totalVideos() > maxTotalVideos) {
            val eldest = entries.keys.firstOrNull() ?: return
            entries.remove(eldest)
        }
    }

    companion object {
        /** Playlists remembered at once: the one on screen and a few neighbours. */
        const val MAX_ENTRIES = 4

        /** Videos remembered across every entry: one large playlist, not a session of them. */
        const val MAX_TOTAL_VIDEOS = 3_000

        const val TTL_MS = 10 * 60 * 1000L
    }
}
