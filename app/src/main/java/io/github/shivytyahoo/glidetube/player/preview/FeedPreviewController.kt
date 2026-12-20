package io.github.shivytyahoo.glidetube.player.preview

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.local.VideoQuality
import io.github.shivytyahoo.glidetube.player.cache.SharedPlayerCacheProvider
import io.github.shivytyahoo.glidetube.player.datasource.YouTubeHttpDataSource
import io.github.shivytyahoo.glidetube.player.factory.LoadControlFactory
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
import io.github.shivytyahoo.glidetube.player.stream.PlaybackMethod
import io.github.shivytyahoo.glidetube.utils.NetworkState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One player for feed previews, shared by every card: only the most-visible card gets a
 * surface at a time, and the player is re-pointed at whatever that card is.
 *
 * The preview plays a stream near the user's chosen preview quality (Auto: 720p on Wi-Fi,
 * 480p on mobile data), not the stream the full player would start on and not the lowest
 * one: a preview is a moving thumbnail on a full-width card, so 144p reads as broken,
 * while 720p+ would burn data for a glimpse. Live videos are never previewed.
 * Previews start muted; the speaker button on the previewing card unmutes that preview only,
 * and the next preview starts muted again.
 *
 * The video pick is a video-only adaptive stream, so it carries no audio track at all —
 * unmuting it alone could never produce sound. The preview therefore merges the best
 * audio-only stream alongside the video, so unmute works instantly (the audio loads
 * with the video even while muted, a small data cost for gapless unmute).
 */
object FeedPreviewController {
    private const val TAG = "FeedPreview"

    /**
     * The TV preview's fixed height. 360p is the lowest rung that still reads as video on a
     * TV card — the phone preview's own floor — and it is fixed rather than read from the
     * preview-quality preference, so a TV settle never pays for a DataStore read or risks a
     * 720p decode on a 2 GB TV.
     */
    private const val TV_PREVIEW_HEIGHT = 360

    // A TV preview extraction gets this long, then the card keeps its thumbnail. The
    // full ladder (with its shared PoToken mint) per settled card queued expensive
    // work ahead of the video the viewer actually clicked.
    private const val TV_PREVIEW_EXTRACT_TIMEOUT_MS = 6_000L

    /** Hard ceiling for a TV preview rung; above it the card keeps its thumbnail. */
    private const val TV_PREVIEW_MAX_HEIGHT = 720

    /** A TV preview rung at or below this is preferred over anything taller. */
    private const val TV_PREVIEW_PREFERRED_MAX_HEIGHT = 480

    /** A settled TV preview stops itself after this long instead of looping forever. */
    private const val TV_PREVIEW_MAX_MS = 45_000L

    /**
     * The TV preview rung index from candidate [heights], or null when no rung is at or
     * below the hard cap — the card then keeps its thumbnail rather than decoding a
     * full-size stream for a glimpse. Rungs at or below the preferred cap win over
     * taller ones; inside the pool the rung closest to the target height is picked.
     */
    internal fun tvPreviewRungIndex(heights: List<Int>): Int? {
        val capped = heights.withIndex().filter { it.value in 1..TV_PREVIEW_MAX_HEIGHT }
        if (capped.isEmpty()) return null
        val preferred = capped.filter { it.value <= TV_PREVIEW_PREFERRED_MAX_HEIGHT }
        return (preferred.ifEmpty { capped })
            .minByOrNull { kotlin.math.abs(it.value - TV_PREVIEW_HEIGHT) }
            ?.index
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: ExoPlayer? = null
    private var mediaSourceFactory: ProgressiveMediaSource.Factory? = null
    private var tvMediaSourceFactory: ProgressiveMediaSource.Factory? = null
    private var playJob: Job? = null
    private var idleStopJob: Job? = null
    private var playGeneration = 0

    private val _previewVideoId = MutableStateFlow<String?>(null)
    val previewVideoId: StateFlow<String?> = _previewVideoId.asStateFlow()

    private val _previewReady = MutableStateFlow(false)
    val previewReady: StateFlow<Boolean> = _previewReady.asStateFlow()

    private val _isMuted = MutableStateFlow(true)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    val currentPlayer: ExoPlayer?
        get() = player

    /** The preview's position for [videoId], or 0 when that video is not the live preview. */
    fun positionIfPreviewing(videoId: String): Long = if (_previewVideoId.value == videoId) player?.currentPosition ?: 0L else 0L

    fun toggleMute() {
        val current = player ?: return
        val muted = !_isMuted.value
        _isMuted.value = muted
        current.volume = if (muted) 0f else 1f
    }

    private val readyListener =
        object : Player.Listener {
            override fun onRenderedFirstFrame() {
                if (_previewVideoId.value != null) _previewReady.value = true
            }
        }

    /**
     * The height the preview stream is picked around. The preview is a single fixed
     * progressive stream, so it cannot adapt mid-play — Auto therefore resolves to a
     * conservative height up front (720p on Wi-Fi, 480p on mobile data) instead of
     * gambling on a high stream that could stall. A fixed choice is used as-is.
     * Shorts shown in the feed use their own quality pair, not the full-screen
     * Shorts player's setting.
     */
    private suspend fun previewTargetHeight(
        context: Context,
        isShort: Boolean,
    ): Int {
        val preferences = PlayerPreferences(context.applicationContext)
        val onWifi = NetworkState.isOnUnmeteredNetwork(context.applicationContext)
        val quality =
            when {
                isShort && onWifi -> preferences.shortsPreviewQualityWifi.first()
                isShort -> preferences.shortsPreviewQualityCellular.first()
                onWifi -> preferences.previewQualityWifi.first()
                else -> preferences.previewQualityCellular.first()
            }
        return when {
            quality != VideoQuality.AUTO -> quality.height
            onWifi -> 720
            else -> 480
        }
    }

    fun play(
        context: Context,
        videoId: String,
        isShort: Boolean = false,
    ) {
        playInternal(context, videoId, isShort, tvLight = false)
    }

    /**
     * The TV feed preview: the same shared player, but lighter than [play] — a fixed 360p
     * video-only stream, never merged with audio. A TV preview is always muted and has no
     * mute button, so the audio track would only cost a second decode and more data for a
     * sound nobody can turn on. Only ever called after focus has settled on a card; a
     * focus move cancels the job through [stop], and the generation check below drops a
     * stale extraction that finishes after the move.
     */
    fun playTvPreview(
        context: Context,
        videoId: String,
    ) {
        playInternal(context, videoId, isShort = false, tvLight = true)
    }

    @OptIn(UnstableApi::class)
    private fun playInternal(
        context: Context,
        videoId: String,
        isShort: Boolean,
        tvLight: Boolean,
    ) {
        if (_previewVideoId.value == videoId) return
        playJob?.cancel()
        _previewReady.value = false
        val generation = ++playGeneration
        playJob =
            scope.launch {
                val targetHeight = if (tvLight) TV_PREVIEW_HEIGHT else previewTargetHeight(context, isShort)
                val extracted =
                    if (tvLight) {
                        // Fast token-free client only, time-bounded: no full ladder, no
                        // SABR upgrade and no queueing on the shared PoToken mutex for a
                        // muted thumbnail. If it cannot answer quickly, no preview.
                        withTimeoutOrNull(TV_PREVIEW_EXTRACT_TIMEOUT_MS) {
                            runCatching {
                                InnerTubeVideoStreamExtractor.extract(
                                    videoId,
                                    skipSabrUpgrade = true,
                                    forcedMethod = PlaybackMethod.VISIONOS,
                                )
                            }.getOrNull()
                        }
                    } else {
                        runCatching { InnerTubeVideoStreamExtractor.extract(videoId) }.getOrNull()
                    }
                if (generation != playGeneration) return@launch
                if (extracted == null || extracted.isLive || extracted.liveHlsUrl != null) return@launch
                val candidates = extracted.videoFormats.filter { it.url != null }
                // On TV prefer H.264: a VP9/AV1 360p preview can land on a software decoder
                // and fight browsing for the weakest core on the box.
                val pool =
                    if (tvLight) {
                        candidates.filter { it.mimeType.contains("avc1") }.ifEmpty { candidates }
                    } else {
                        candidates
                    }
                val format =
                    if (tvLight) {
                        // Hard cap: no rung at or below it, no preview — the thumbnail stays.
                        tvPreviewRungIndex(pool.map { it.height ?: 0 })?.let { pool[it] }
                    } else {
                        pool
                            .filter { (it.height ?: 0) in minOf(360, targetHeight)..maxOf(720, targetHeight) }
                            .minByOrNull { kotlin.math.abs((it.height ?: 0) - targetHeight) }
                            ?: pool.filter { (it.height ?: 0) >= 360 }.minByOrNull { it.height ?: Int.MAX_VALUE }
                            ?: pool.minByOrNull { it.height ?: Int.MAX_VALUE }
                    }
                val url = format?.url ?: return@launch
                val factory =
                    if (tvLight) {
                        // TV previews bypass the disk cache: a muted glimpse must not evict
                        // the main player's banked segments or compete for disk on a 2 GB box.
                        tvMediaSourceFactory ?: buildTvFactory(context).also { tvMediaSourceFactory = it }
                    } else {
                        mediaSourceFactory ?: withContext(Dispatchers.IO) { buildFactory(context) }.also {
                            mediaSourceFactory = it
                        }
                    }
                val current =
                    player ?: ExoPlayer
                        .Builder(context.applicationContext)
                        .apply { if (tvLight) setLoadControl(LoadControlFactory.forPreview()) }
                        .build()
                        .also {
                            it.volume = 0f
                            it.repeatMode = Player.REPEAT_MODE_ONE
                            it.addListener(readyListener)
                            player = it
                        }
                current.stop()
                current.clearMediaItems()
                current.volume = 0f
                _isMuted.value = true
                _previewVideoId.value = videoId
                // The video stream is video-only: without a merged audio track the
                // speaker button would unmute silence. Highest-bitrate audio, with
                // the loudness-flattened DRC copy skipped when a plain one exists.
                // TV previews skip the merge entirely: they are always muted with no
                // mute button, so the audio track is pure cost.
                val source =
                    if (tvLight) {
                        factory.createMediaSource(MediaItem.fromUri(url))
                    } else {
                        val audioFormats = extracted.audioFormats.filter { it.url != null }
                        val audioUrl =
                            (audioFormats.filter { !it.isDynamicRangeCompressed }.ifEmpty { audioFormats })
                                .maxByOrNull { it.bitrate }
                                ?.url
                        val videoSource = factory.createMediaSource(MediaItem.fromUri(url))
                        if (audioUrl != null) {
                            MergingMediaSource(videoSource, factory.createMediaSource(MediaItem.fromUri(audioUrl)))
                        } else {
                            videoSource
                        }
                    }
                current.setMediaSource(source)
                current.prepare()
                current.playWhenReady = true
                if (tvLight) {
                    // Idle bound: a card left settled stops its preview instead of
                    // looping a decode for as long as the feed sits untouched.
                    idleStopJob?.cancel()
                    idleStopJob =
                        scope.launch {
                            delay(TV_PREVIEW_MAX_MS)
                            if (generation == playGeneration) stop()
                        }
                }
            }
    }

    fun pause() {
        player?.playWhenReady = false
    }

    fun resume() {
        if (_previewVideoId.value != null) player?.playWhenReady = true
    }

    fun stop() {
        playJob?.cancel()
        idleStopJob?.cancel()
        idleStopJob = null
        // A load in flight checks only the generation after extraction, so a
        // stop during extraction must invalidate it — otherwise the preview
        // starts playing under the player that was just opened.
        playGeneration++
        player?.playWhenReady = false
        // Release the prepared stream, buffer and codec on every form factor, not
        // just pause them: the retained preview decoder competes with the main
        // player and Shorts for the same hardware blocks, and re-playing a card
        // re-extracts and re-prepares anyway, so clearing costs no latency. The
        // player instance itself stays for the next preview.
        player?.stop()
        player?.clearMediaItems()
        _previewVideoId.value = null
        _previewReady.value = false
    }

    fun release() {
        stop()
        player?.removeListener(readyListener)
        player?.release()
        player = null
    }

    /** The TV preview factory: direct upstream, no disk cache. */
    private fun buildTvFactory(context: Context): ProgressiveMediaSource.Factory =
        ProgressiveMediaSource.Factory(
            DefaultDataSource.Factory(context.applicationContext, YouTubeHttpDataSource.Factory()),
        )

    private fun buildFactory(context: Context): ProgressiveMediaSource.Factory {
        val cache = SharedPlayerCacheProvider.getOrCreate(context.applicationContext)
        val cacheFactory =
            CacheDataSource
                .Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(
                    DefaultDataSource.Factory(context.applicationContext, YouTubeHttpDataSource.Factory()),
                ).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return ProgressiveMediaSource.Factory(cacheFactory)
    }
}
