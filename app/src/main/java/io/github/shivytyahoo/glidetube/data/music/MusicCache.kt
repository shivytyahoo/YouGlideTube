package io.github.shivytyahoo.glidetube.data.music

import io.github.shivytyahoo.glidetube.data.music.model.MusicTrack
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Memory cache for trending music, so the music home loads instantly on a revisit.
 * Bounded and expiring: a long session must not accumulate entries without limit.
 */
object MusicCache {
    private val mutex = Mutex()

    private data class CacheEntry<T>(
        val data: T,
        val timestamp: Long = System.currentTimeMillis(),
    )

    private const val CACHE_EXPIRY_MS = 30 * 60 * 1000L // 30 minutes
    private const val MAX_ENTRIES = 8

    private val trendingCache =
        object : LinkedHashMap<String, CacheEntry<List<MusicTrack>>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<List<MusicTrack>>>): Boolean =
                size > MAX_ENTRIES
        }

    private fun <T> CacheEntry<T>.isValid(): Boolean = System.currentTimeMillis() - timestamp < CACHE_EXPIRY_MS

    suspend fun getTrendingMusic(limit: Int): List<MusicTrack>? =
        mutex.withLock {
            trendingCache["trending_$limit"]?.takeIf { it.isValid() }?.data
        }

    suspend fun cacheTrendingMusic(
        limit: Int,
        tracks: List<MusicTrack>,
    ) = mutex.withLock {
        trendingCache["trending_$limit"] = CacheEntry(tracks)
    }

    suspend fun clearTrendingCache() =
        mutex.withLock {
            trendingCache.clear()
        }
}
