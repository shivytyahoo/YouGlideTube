package io.github.shivytyahoo.glidetube.data.shorts

import android.util.Log
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import io.github.shivytyahoo.glidetube.player.error.StreamDenialClassifier
import io.github.shivytyahoo.glidetube.player.shorts.ShortsStartupTrace
import io.github.shivytyahoo.glidetube.player.stream.ClientGateTracker
import io.github.shivytyahoo.glidetube.player.stream.InFlightRequestCoalescer
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor.VideoExtractionResult
import io.github.shivytyahoo.glidetube.player.stream.VideoCodecUtils
import io.github.shivytyahoo.glidetube.player.stream.durationMs
import io.github.shivytyahoo.glidetube.player.stream.playableAudioFormats
import io.github.shivytyahoo.glidetube.player.stream.playableVideoFormats
import io.github.shivytyahoo.glidetube.utils.PerformanceDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** What one reel's `/player` response says about it, carried with the streams so nothing asks twice. */
data class ShortDetails(
    val title: String,
    val channelName: String,
    val channelId: String,
    val viewCount: Long?,
    val durationMs: Long?,
)

data class ShortPlaybackStreams(
    val videoUrl: String,
    val audioUrl: String?,
    val durationMs: Long?,
    /** See [ShortsDashManifest]. Null means play the URL progressively. */
    val videoDashManifest: String? = null,
    val audioDashManifest: String? = null,
    val details: ShortDetails? = null,
    /** The client that minted these URLs, so a later demotion can retire them from cache. */
    val clientName: String? = null,
)

data class ShortVideoQuality(
    val heightClass: Int,
    val label: String,
    val videoUrl: String,
    val codecLabel: String,
    val codecKey: String = "",
    val dashManifest: String? = null,
)

data class ShortAudioTrack(
    val label: String,
    val url: String,
    val dashManifest: String?,
    val isOriginal: Boolean,
    val bitrate: Int,
)

/**
 * Streams for a reel, from the one extraction path the main player uses. The `/player` response is
 * kept for the reel's lifetime on screen so the quality, audio-track and download sheets read it
 * instead of fetching it again, and every URL expires with the response it came from.
 */
@Singleton
class ShortsStreamResolver internal constructor(
    private val playerPreferences: PlayerPreferences,
    private val extract: suspend (String) -> VideoExtractionResult?,
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val gatedAtMs: (String?) -> Long? = ClientGateTracker::gatedAtMs,
) {
    @Inject
    constructor(playerPreferences: PlayerPreferences) : this(
        playerPreferences = playerPreferences,
        extract = { videoId -> InnerTubeVideoStreamExtractor.extract(videoId, allowLowTrust = true) },
    )

    private class Expiring<T>(
        val value: T,
        val expiresAtMillis: Long,
        val storedAtMillis: Long,
    )

    private val extractions = lruCache<String, Expiring<VideoExtractionResult>>(MAX_EXTRACTIONS)
    private val streams = lruCache<String, Expiring<ShortPlaybackStreams>>(MAX_STREAMS)
    private val scope = CoroutineScope(SupervisorJob() + PerformanceDispatcher.networkIO)
    private val extractionCoalescer = InFlightRequestCoalescer<String, Expiring<VideoExtractionResult>?>(scope)
    private val streamCoalescer = InFlightRequestCoalescer<String, ShortPlaybackStreams?>(scope)

    suspend fun resolve(
        videoId: String,
        targetHeight: Int,
        preferredAudioLanguage: String,
    ): ShortPlaybackStreams? {
        ShortsStartupTrace.onRequested(videoId)
        val codecKey = playerPreferences.videoCodecPriority.first()
        val key = "$videoId|$targetHeight|$preferredAudioLanguage|$codecKey"
        cachedEntry(streams, key)?.let { entry ->
            if (!entry.isStreamsFromGatedClient()) {
                ShortsStartupTrace.onStreamsResolved(videoId, cached = true, strategy = "cache")
                return entry.value
            }
            // Minted before its client was demoted: these are the URLs GVS is refusing, and
            // serving them again would freeze the reel at the same byte offset.
            invalidate(videoId)
        }
        return streamCoalescer.run(key) {
            val extraction = extractionEntry(videoId) ?: return@run null
            val result = extraction.value
            val resolved = result.toPlaybackStreams(targetHeight, preferredAudioLanguage, codecKey) ?: return@run null
            synchronized(streams) {
                streams[key] = Expiring(resolved, expiryOf(result), extraction.storedAtMillis)
            }
            ShortsStartupTrace.onStreamsResolved(videoId, cached = false, strategy = result.usedClient.clientName)
            resolved
        }
    }

    /**
     * Drops everything cached for [videoId] so the next resolve re-extracts. A refused stream
     * must not be re-served from here: the URLs stay unexpired for hours after GVS starts
     * refusing them, which is what left a frozen reel frozen on every swipe back.
     */
    fun invalidate(videoId: String) {
        synchronized(extractions) { extractions.remove(videoId) }
        synchronized(streams) { streams.keys.removeAll { it.startsWith("$videoId|") } }
    }

    suspend fun availableQualities(videoId: String): List<ShortVideoQuality> {
        val result = extraction(videoId) ?: return emptyList()
        val durationMs = result.durationMs()
        return result
            .playableVideoFormats()
            .groupBy { "${shortsQualityClass(it)}_${VideoCodecUtils.codecKeyFromMimeType(it.mimeType)}" }
            .mapNotNull { (_, group) ->
                val best = group.maxByOrNull { it.averageBitrate ?: it.bitrate } ?: return@mapNotNull null
                val url = best.url ?: return@mapNotNull null
                val heightClass = shortsQualityClass(best)
                val codecKey = VideoCodecUtils.codecKeyFromMimeType(best.mimeType)
                ShortVideoQuality(
                    heightClass = heightClass,
                    label = VideoCodecUtils.qualityLabelWithFrameRate(heightClass, best.fps ?: 0),
                    videoUrl = url,
                    codecLabel = VideoCodecUtils.codecLabelFromKey(codecKey),
                    codecKey = codecKey,
                    dashManifest = ShortsDashManifest.forVideo(best, url, durationMs),
                )
            }.sortedWith(
                compareByDescending<ShortVideoQuality> { it.heightClass }
                    .thenBy { VideoCodecUtils.playbackCodecRank(it.codecKey) },
            )
    }

    /** One entry per audio track, best bitrate of each, the original first. */
    suspend fun availableAudioTracks(videoId: String): List<ShortAudioTrack> {
        val result = extraction(videoId) ?: return emptyList()
        val durationMs = result.durationMs()
        return result
            .playableAudioFormats()
            .groupBy { it.audioTrack?.id ?: it.audioLanguageTag ?: "default" }
            .mapNotNull { (_, group) ->
                val best = group.maxByOrNull { it.averageBitrate ?: it.bitrate } ?: return@mapNotNull null
                val url = best.url ?: return@mapNotNull null
                ShortAudioTrack(
                    label = best.audioTrackLabel() ?: return@mapNotNull null,
                    url = url,
                    dashManifest = ShortsDashManifest.forAudio(best, url, durationMs),
                    isOriginal = best.isOriginal,
                    bitrate = (best.averageBitrate ?: best.bitrate).coerceAtLeast(0),
                )
            }.sortedWith(compareByDescending<ShortAudioTrack> { it.isOriginal }.thenBy { it.label })
    }

    suspend fun downloadFormats(
        videoId: String,
    ): Pair<List<PlayerResponse.StreamingData.Format>, List<PlayerResponse.StreamingData.Format>> {
        val result = extraction(videoId) ?: return emptyList<PlayerResponse.StreamingData.Format>() to emptyList()
        return result.playableVideoFormats() to result.playableAudioFormats()
    }

    suspend fun durationMs(videoId: String): Long? = extraction(videoId)?.durationMs()

    private suspend fun extraction(videoId: String): VideoExtractionResult? = extractionEntry(videoId)?.value

    private suspend fun extractionEntry(videoId: String): Expiring<VideoExtractionResult>? {
        cachedEntry(extractions, videoId)?.let { entry ->
            if (!entry.isExtractionFromGatedClient()) return entry
            invalidate(videoId)
        }
        return extractionCoalescer.run(videoId) {
            val result =
                try {
                    withTimeoutOrNull(EXTRACT_TIMEOUT_MS) { extract(videoId) }
                } catch (e: Exception) {
                    Log.w(TAG, "Extraction failed for $videoId: ${e.message}")
                    null
                } ?: return@run null
            Expiring(result, expiryOf(result), nowMillis()).also { entry ->
                synchronized(extractions) { extractions[videoId] = entry }
            }
        }
    }

    private fun <T> cachedEntry(
        cache: MutableMap<String, Expiring<T>>,
        key: String,
    ): Expiring<T>? =
        synchronized(cache) {
            val entry = cache[key] ?: return null
            if (nowMillis() < entry.expiresAtMillis) entry else null.also { cache.remove(key) }
        }

    /**
     * Whether this entry was minted before the client that served it was demoted. Entries minted
     * after the demotion are the ladder's knowing choice (nothing ungated would serve the reel)
     * and stay usable; entries from before it carry the refused URLs.
     */
    private fun Expiring<VideoExtractionResult>.isExtractionFromGatedClient(): Boolean {
        val gatedAt = gatedAtMs(value.usedClient.clientName) ?: return false
        return storedAtMillis < gatedAt
    }

    private fun Expiring<ShortPlaybackStreams>.isStreamsFromGatedClient(): Boolean =
        listOf(
            value.clientName,
            StreamDenialClassifier.clientOf(value.videoUrl),
            StreamDenialClassifier.clientOf(value.audioUrl),
        ).any { client ->
            val gatedAt = gatedAtMs(client) ?: return@any false
            storedAtMillis < gatedAt
        }

    /** A googlevideo URL outlives its `expiresInSeconds` by nothing; stop trusting it well before. */
    private fun expiryOf(result: VideoExtractionResult): Long {
        val ttlSeconds =
            result.playerResponse.streamingData
                ?.expiresInSeconds
                ?.takeIf { it > 0 }
                ?.toLong() ?: DEFAULT_TTL_SECONDS
        return nowMillis() + ttlSeconds * 1_000L * EXPIRY_FRACTION_PERCENT / 100L
    }

    private fun VideoExtractionResult.toPlaybackStreams(
        targetHeight: Int,
        preferredAudioLanguage: String,
        codecKey: String,
    ): ShortPlaybackStreams? {
        val videoFormats = playableVideoFormats()
        val video = selectShortVideoFormat(videoFormats, targetHeight, codecKey) ?: return null
        val videoUrl = video.url ?: return null
        val audio = selectShortAudioFormat(playableAudioFormats(), preferredAudioLanguage)
        val durationMs = durationMs()
        return ShortPlaybackStreams(
            videoUrl = videoUrl,
            audioUrl = audio?.url,
            durationMs = durationMs,
            videoDashManifest = ShortsDashManifest.forVideo(video, videoUrl, durationMs),
            audioDashManifest = audio?.url?.let { ShortsDashManifest.forAudio(audio, it, durationMs) },
            details = playerResponse.videoDetails?.toShortDetails(durationMs),
            clientName = usedClient.clientName,
        )
    }

    private fun PlayerResponse.VideoDetails.toShortDetails(durationMs: Long?) =
        ShortDetails(
            title = title.orEmpty(),
            channelName = author.orEmpty(),
            channelId = channelId,
            viewCount = viewCount?.toLongOrNull(),
            durationMs = durationMs,
        )

    private companion object {
        const val TAG = "ShortsStreamResolver"
        const val MAX_EXTRACTIONS = 20
        const val MAX_STREAMS = 50
        const val EXTRACT_TIMEOUT_MS = 8_000L
        const val DEFAULT_TTL_SECONDS = 60L * 60L
        const val EXPIRY_FRACTION_PERCENT = 80L

        fun <K, V> lruCache(maxEntries: Int): MutableMap<K, V> =
            object : LinkedHashMap<K, V>(maxEntries, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxEntries
            }
    }
}
