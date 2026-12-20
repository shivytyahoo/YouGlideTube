package io.github.shivytyahoo.glidetube.player.factory

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.util.EventLogger
import io.github.shivytyahoo.glidetube.BuildConfig
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactor
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactorDetector
import io.github.shivytyahoo.glidetube.player.audio.shouldHandleAudioFocus
import io.github.shivytyahoo.glidetube.player.config.DeviceCapabilities
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import io.github.shivytyahoo.glidetube.player.config.VideoSizeCap
import io.github.shivytyahoo.glidetube.player.renderer.CustomRenderersFactory
import io.github.shivytyahoo.glidetube.player.subtitle.SubtitleDelay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicBoolean

@UnstableApi
class PlayerFactory {
    companion object {
        private const val TAG = "PlayerFactory"
        private const val EVENT_LOG_TAG = "GlideVideoEvents"

        // Mirrors PlayerPreferences' defaults (STABLE profile; TV window on TV), used
        // only when a player is built before the async preload has read DataStore.
        private const val DEFAULT_MIN_BUFFER_MS = 60_000
        private const val DEFAULT_MAX_BUFFER_MS = 300_000
        private const val DEFAULT_PLAYBACK_BUFFER_MS = 1_000
        private const val DEFAULT_REBUFFER_MS = 2_000
        private const val TV_DEFAULT_MIN_BUFFER_MS = 45_000
        private const val TV_DEFAULT_MAX_BUFFER_MS = 90_000
        private const val TV_DEFAULT_REBUFFER_MS = 2_000
    }

    private class CachedPrefs(
        val audioLanguage: String,
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val bufferForPlaybackMs: Int,
        val bufferRebufferMs: Int,
        val playDuringCalls: Boolean,
        val bandwidthEstimateBps: Long?,
        val longBufferEnabled: Boolean,
    )

    @Volatile
    private var cachedPrefs: CachedPrefs? = null

    private val preloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val preloadStarted = AtomicBoolean(false)

    private fun ensurePrefs(context: Context): CachedPrefs {
        cachedPrefs?.let { return it }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            // Never block the main thread on DataStore: if preload has not landed yet,
            // build this player from the preference defaults and let the async preload
            // fill the cache for the next one. Blocking here froze the UI (and on a
            // 2 GB TV, the whole app) whenever a player was built before preload ran.
            Log.w(TAG, "Player preferences not preloaded; using defaults for this player")
            if (preloadStarted.compareAndSet(false, true)) {
                val appContext = context.applicationContext
                preloadScope.launch {
                    runCatching { preloadPreferences(appContext) }
                        .onFailure {
                            preloadStarted.set(false)
                            Log.w(TAG, "Player preference preload failed", it)
                        }
                }
            }
            return defaultPrefs(context)
        }
        val prefs = PlayerPreferences(context)
        val result =
            runBlocking {
                val buffers = prefs.effectiveBufferDurations.first()
                CachedPrefs(
                    audioLanguage = prefs.preferredAudioLanguage.first(),
                    minBufferMs = buffers.minMs,
                    maxBufferMs = buffers.maxMs,
                    bufferForPlaybackMs = buffers.playbackMs,
                    bufferRebufferMs = buffers.rebufferMs,
                    playDuringCalls = prefs.playDuringCalls.first(),
                    bandwidthEstimateBps = prefs.bandwidthEstimateBps.first(),
                    longBufferEnabled = prefs.longBufferEnabled.first(),
                )
            }
        cachedPrefs = result
        return result
    }

    /** The DataStore defaults, for a player built on the main thread before preload. */
    private fun defaultPrefs(context: Context): CachedPrefs {
        val isTv = DeviceFormFactorDetector.detect(context) == DeviceFormFactor.TV
        return CachedPrefs(
            audioLanguage = "original",
            minBufferMs = if (isTv) TV_DEFAULT_MIN_BUFFER_MS else DEFAULT_MIN_BUFFER_MS,
            maxBufferMs = if (isTv) TV_DEFAULT_MAX_BUFFER_MS else DEFAULT_MAX_BUFFER_MS,
            bufferForPlaybackMs = DEFAULT_PLAYBACK_BUFFER_MS,
            bufferRebufferMs = if (isTv) TV_DEFAULT_REBUFFER_MS else DEFAULT_REBUFFER_MS,
            playDuringCalls = false,
            bandwidthEstimateBps = null,
            longBufferEnabled = false,
        )
    }

    suspend fun preloadPreferences(context: Context) {
        if (cachedPrefs != null) return
        val prefs = PlayerPreferences(context)
        val buffers = prefs.effectiveBufferDurations.first()
        cachedPrefs =
            CachedPrefs(
                audioLanguage = prefs.preferredAudioLanguage.first(),
                minBufferMs = buffers.minMs,
                maxBufferMs = buffers.maxMs,
                bufferForPlaybackMs = buffers.playbackMs,
                bufferRebufferMs = buffers.rebufferMs,
                playDuringCalls = prefs.playDuringCalls.first(),
                bandwidthEstimateBps = prefs.bandwidthEstimateBps.first(),
                longBufferEnabled = prefs.longBufferEnabled.first(),
            )
    }

    fun createBandwidthMeter(context: Context): BandwidthMeter {
        // Seed from the last measured estimate so the ABR starts at the real link speed
        // instead of re-walking the ladder after every restart; an unseeded first launch
        // falls back to the (deliberately modest) default estimate. The seed is capped:
        // a stale-high estimate from another network (fast Wi-Fi, now slow 4G) would
        // otherwise start the session at 4K and stall the first seconds. The returned
        // meter additionally caps the live estimate at the sustained throughput, so a
        // burst-inflated reading never picks a rung the link cannot hold.
        val seeded = ensurePrefs(context).bandwidthEstimateBps?.coerceIn(100_000L, PlayerConfig.MAX_INITIAL_BANDWIDTH_ESTIMATE_BPS)
        val delegate =
            DefaultBandwidthMeter
                .Builder(context)
                .setInitialBitrateEstimate(seeded ?: PlayerConfig.INITIAL_BANDWIDTH_ESTIMATE)
                .setResetOnNetworkTypeChange(true)
                .build()
        // TV climbs to the top rungs need five sustained samples before the median is trusted.
        val isTv = DeviceFormFactorDetector.detect(context) == DeviceFormFactor.TV
        return CappedBandwidthMeter(delegate, isTelevision = isTv)
    }

    fun createTrackSelector(
        context: Context,
        videoSizeCap: VideoSizeCap,
    ): DefaultTrackSelector {
        val isTv = DeviceFormFactorDetector.detect(context) == DeviceFormFactor.TV
        val trackSelectionFactory =
            AdaptiveTrackSelection.Factory(
                // Same TV-scaled climb gate as QualityManager: the phone gate sits outside
                // the low-RAM TV buffer window, so Media3 could never climb there either.
                if (isTv) {
                    PlayerConfig.TV_ABR_MIN_BUFFER_FOR_QUALITY_INCREASE_MS
                } else {
                    PlayerConfig.ABR_MIN_BUFFER_FOR_QUALITY_INCREASE_MS
                },
                // On TV a collapsed link steps down while 10 s are buffered instead of
                // draining a full buffer for minutes at the top rung first.
                if (isTv) PlayerConfig.TV_ABR_MAX_BUFFER_FOR_QUALITY_DECREASE_MS else PlayerConfig.ABR_MAX_BUFFER_FOR_QUALITY_DECREASE_MS,
                AdaptiveTrackSelection.DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
                PlayerConfig.AUTO_BANDWIDTH_FRACTION,
            )
        val prefs = ensurePrefs(context)

        return DefaultTrackSelector(context, trackSelectionFactory).apply {
            // On TV the codec families run by what a hardware decoder sustains at 2160p,
            // not the phone order — a TV whose AV1 decoder only manages 2160p30 should
            // not lead with it while VP9 decodes 2160p60.
            val mimeTypes =
                if (isTv) {
                    DeviceCapabilities.tvOrderedMimeTypes()
                } else {
                    PlayerConfig.PREFERRED_VIDEO_MIME_TYPES
                }
            val builder =
                buildUponParameters()
                    .setPreferredVideoMimeTypes(*mimeTypes)
                    // One video AdaptationSet carries every rung, so adaptation crosses
                    // codec families inside that set; a second adaptive selection would
                    // only fight the first. AAC leads the audio order.
                    .setAllowVideoMixedMimeTypeAdaptiveness(true)
                    .setAllowMultipleAdaptiveSelections(false)
                    .setPreferredAudioMimeTypes(androidx.media3.common.MimeTypes.AUDIO_AAC)
                    .setForceHighestSupportedBitrate(false)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .setViewportSizeToPhysicalDisplaySize(context, videoSizeCap.constrainToViewport)
                    .setMaxVideoSize(videoSizeCap.maxWidth, videoSizeCap.maxHeight)

            when (prefs.audioLanguage) {
                "original", "" -> {}

                else -> {
                    builder.setPreferredAudioLanguage(prefs.audioLanguage)
                }
            }

            setParameters(builder.build())
        }
    }

    fun createLoadControl(context: Context): DefaultLoadControl {
        val prefs = ensurePrefs(context)
        return LoadControlFactory.forVideo(
            context = context,
            minMs = prefs.minBufferMs,
            maxMs = prefs.maxBufferMs,
            playbackMs = prefs.bufferForPlaybackMs,
            rebufferMs = prefs.bufferRebufferMs,
            // Like the other buffer preferences, this is read once per process: flipping the
            // toggle takes effect when the player is next created.
            longBuffer = prefs.longBufferEnabled,
        )
    }

    fun createRenderersFactory(
        context: Context,
        audioProcessors: Array<AudioProcessor> = emptyArray(),
        subtitleDelay: SubtitleDelay = SubtitleDelay(),
    ): DefaultRenderersFactory =
        CustomRenderersFactory(context, audioProcessors, subtitleDelay)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)

    fun createPlayer(
        context: Context,
        trackSelector: DefaultTrackSelector,
        loadControl: DefaultLoadControl,
        renderersFactory: DefaultRenderersFactory,
        bandwidthMeter: BandwidthMeter,
        dataSourceFactory: DataSource.Factory?,
    ): ExoPlayer {
        val factory = dataSourceFactory ?: DefaultDataSource.Factory(context)
        val prefs = ensurePrefs(context)

        return ExoPlayer
            .Builder(context, renderersFactory)
            .experimentalSetDynamicSchedulingEnabled(PlayerConfig.ENABLE_DYNAMIC_SCHEDULING)
            .setTrackSelector(trackSelector)
            .setBandwidthMeter(bandwidthMeter)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                shouldHandleAudioFocus(prefs.playDuringCalls),
            ).setHandleAudioBecomingNoisy(true)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .build()
            .also {
                it.setSeekParameters(SeekParameters.CLOSEST_SYNC)
                it.setWakeMode(C.WAKE_MODE_LOCAL)
                // Renderer, decoder, surface and stall events under one tag, so a stall can be
                // timed from logcat instead of argued about (#1298).
                if (BuildConfig.DEBUG) it.addAnalyticsListener(EventLogger(EVENT_LOG_TAG))
                Log.d(TAG, "ExoPlayer instance created")
            }
    }
}
