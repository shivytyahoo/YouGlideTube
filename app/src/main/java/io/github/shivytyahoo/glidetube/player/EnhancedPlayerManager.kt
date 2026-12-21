package io.github.shivytyahoo.glidetube.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.SurfaceHolder
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.session.MediaSession
import dagger.hilt.android.EntryPointAccessors
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.local.SponsorBlockAction
import io.github.shivytyahoo.glidetube.data.local.VideoQuality
import io.github.shivytyahoo.glidetube.data.localmedia.LocalMediaIds
import io.github.shivytyahoo.glidetube.data.model.SponsorBlockCategories
import io.github.shivytyahoo.glidetube.data.model.SponsorBlockSegment
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.repository.YouTubeRepository
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.innertube.models.YouTubeClient
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import io.github.shivytyahoo.glidetube.player.analytics.PlaybackAnalyticsLogger
import io.github.shivytyahoo.glidetube.player.analytics.RenderedFirstFrameListener
import io.github.shivytyahoo.glidetube.player.audio.AudioEffectsEntryPoint
import io.github.shivytyahoo.glidetube.player.audio.AudioFeaturesManager
import io.github.shivytyahoo.glidetube.player.audio.AudioSessionAnnouncer
import io.github.shivytyahoo.glidetube.player.audio.eq.EqualizerAudioProcessor
import io.github.shivytyahoo.glidetube.player.cache.DiskReadAhead
import io.github.shivytyahoo.glidetube.player.cache.PlayerCacheManager
import io.github.shivytyahoo.glidetube.player.cache.QualityRungWarmer
import io.github.shivytyahoo.glidetube.player.config.DeviceCapabilities
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import io.github.shivytyahoo.glidetube.player.config.VideoSizeCap
import io.github.shivytyahoo.glidetube.player.config.resetVideoSizeTo
import io.github.shivytyahoo.glidetube.player.datasource.RefusedStreamRecovery
import io.github.shivytyahoo.glidetube.player.error.PlayerDiagnostics
import io.github.shivytyahoo.glidetube.player.error.PlayerErrorHandler
import io.github.shivytyahoo.glidetube.player.factory.PlayerFactory
import io.github.shivytyahoo.glidetube.player.media.MediaLoader
import io.github.shivytyahoo.glidetube.player.preload.GaplessPreloadController
import io.github.shivytyahoo.glidetube.player.preload.PreloadTarget
import io.github.shivytyahoo.glidetube.player.quality.AdaptiveLadder
import io.github.shivytyahoo.glidetube.player.quality.LiveQualityPick
import io.github.shivytyahoo.glidetube.player.quality.LiveQualitySelection
import io.github.shivytyahoo.glidetube.player.quality.QualityManager
import io.github.shivytyahoo.glidetube.player.recovery.ClearedMediaRecoveryState
import io.github.shivytyahoo.glidetube.player.recovery.PlaybackRecoveryBudget
import io.github.shivytyahoo.glidetube.player.recovery.RecoveryStep
import io.github.shivytyahoo.glidetube.player.recovery.ReloadGeneration
import io.github.shivytyahoo.glidetube.player.recovery.ReloadTargetPolicy
import io.github.shivytyahoo.glidetube.player.recovery.StreamDenialReloader
import io.github.shivytyahoo.glidetube.player.resolver.AdaptiveDashManifest
import io.github.shivytyahoo.glidetube.player.sabr.SabrPrewarm
import io.github.shivytyahoo.glidetube.player.sabr.integration.SabrStreamInfo
import io.github.shivytyahoo.glidetube.player.sabr.integration.SabrUrlResolver
import io.github.shivytyahoo.glidetube.player.service.BackgroundServiceManager
import io.github.shivytyahoo.glidetube.player.sponsorblock.SponsorBlockHandler
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import io.github.shivytyahoo.glidetube.player.state.HdrBadgeState
import io.github.shivytyahoo.glidetube.player.state.HdrBadgeVisibility
import io.github.shivytyahoo.glidetube.player.state.PlaybackCompletion
import io.github.shivytyahoo.glidetube.player.state.QualityOption
import io.github.shivytyahoo.glidetube.player.state.SubtitleLoadFailure
import io.github.shivytyahoo.glidetube.player.state.queuePresence
import io.github.shivytyahoo.glidetube.player.stream.CaptionTrackResolver
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoMapper
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
import io.github.shivytyahoo.glidetube.player.stream.ResolvedCaption
import io.github.shivytyahoo.glidetube.player.stream.ResolvedStreamData
import io.github.shivytyahoo.glidetube.player.stream.ServicePlaybackStreamSelector
import io.github.shivytyahoo.glidetube.player.stream.StreamProcessor
import io.github.shivytyahoo.glidetube.player.stream.VideoCodecUtils
import io.github.shivytyahoo.glidetube.player.subtitle.SubtitleAutoPolicy
import io.github.shivytyahoo.glidetube.player.subtitle.SubtitleDelay
import io.github.shivytyahoo.glidetube.player.subtitle.SubtitleTracks
import io.github.shivytyahoo.glidetube.player.surface.SurfaceManager
import io.github.shivytyahoo.glidetube.player.surface.VideoSurfacePolicy
import io.github.shivytyahoo.glidetube.player.tracker.PlaybackTracker
import io.github.shivytyahoo.glidetube.player.tracker.WedgedPlaybackPolicy
import io.github.shivytyahoo.glidetube.utils.MusicPlayerUtils
import io.github.shivytyahoo.glidetube.utils.NetworkState
import io.github.shivytyahoo.glidetube.utils.ThumbnailUrlResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.concurrent.ConcurrentHashMap

@UnstableApi
class EnhancedPlayerManager private constructor() {
    companion object {
        private const val TAG = PlayerConfig.TAG
        private const val LIVE_EDGE_THRESHOLD_MS = 700L
        private const val SABR_QUALITY_KEY_PREFIX = "sabr:"
        private const val LIVE_QUALITY_KEY_PREFIX = "live:"
        private const val AUTO_NEXT_TAG = "GlideVideoAutoNext"
        private const val MAX_PLAYED_VIDEO_IDS = 500

        // Deliberately the error handler's tag: these lines are what a user's diagnostics dump is read for.
        private const val DENIAL_TAG = "PlayerErrorHandler"
        private const val DENIAL_RELOAD_TIMEOUT_MS = 25_000L

        @Volatile
        private var instance: EnhancedPlayerManager? = null

        fun getInstance(): EnhancedPlayerManager =
            instance ?: synchronized(this) {
                instance ?: EnhancedPlayerManager().also { instance = it }
            }
    }

    // Core player components
    private var player: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var bandwidthMeter: BandwidthMeter? = null
    private var videoEqualizer: EqualizerAudioProcessor? = null
    private var eqObserver: Job? = null
    private var audioEffects: AudioEffectsEntryPoint? = null
    private var audioSessionAnnouncer: AudioSessionAnnouncer? = null

    // State management
    private val _playerState = MutableStateFlow(EnhancedPlayerState())
    val playerState: StateFlow<EnhancedPlayerState> = _playerState.asStateFlow()
    val hasQueue: Flow<Boolean> = playerState.queuePresence()

    // Stream data
    private var currentVideoId: String? = null
    private var availableVideoStreams: List<VideoStream> = emptyList()
    private var availableAudioStreams: List<AudioStream> = emptyList()
    private val subtitleTracks = SubtitleTracks()
    private val subtitleDelay = SubtitleDelay()
    private var subtitleDelayVideoId: String? = null
    private val _subtitleLoadFailedEvent = MutableSharedFlow<SubtitleLoadFailure>(extraBufferCapacity = 1)
    private var currentVideoStream: VideoStream? = null
    private var currentAudioStream: AudioStream? = null
    private var innerTubeVideoFormats: List<PlayerResponse.StreamingData.Format> = emptyList()
    private var innerTubeAudioFormats: List<PlayerResponse.StreamingData.Format> = emptyList()

    // Duration and manifest info
    private var currentDurationSeconds: Long = -1
    private var currentDashManifestUrl: String? = null
    private var currentHlsUrl: String? = null
    private var currentIsLiveStream = false
    private var currentLiveLatencyClass: String? = null
    private var liveQualityHeights: List<Int> = emptyList()
    private var liveIsPortrait = false
    private var liveQualityPick: LiveQualityPick? = null
    private var videoSizeCap = VideoSizeCap.UHD

    /**
     * Device codec behaviour, read once at initialisation: a weak device ranks H.264 first
     * whatever the preference says, and on TV the codec families rank by the tallest height
     * they decode. Both stay at their defaults until the player is created.
     */
    private var weakDevice = false
    private var tvCodecOrder: List<String>? = null
    private var tvMimeTypes: Array<String>? = null

    // The ladder filter for Auto: a rung the hardware cannot decode is not a rung at all.
    // Built once at initialisation, next to the weak-device flag it shares a probe with.
    private var decodesRung: ((VideoStream) -> Boolean)? = null

    private var pendingLiveQualityHeight: Int = 0

    /**
     * The codec the user asked for, kept for the live path.
     *
     * A VOD picks its codec when the stream is chosen, so [QualityManager] carries the preference
     * there. A livestream has no such step — the manifest is handed to the player whole — so the
     * only lever is the track selector's codec order, and it has to be re-applied on every live
     * quality change because each one rebuilds the selector parameters (#727).
     */
    private var preferredVideoCodecKey: String = "auto"
    private var lastLiveEdgeRecoveryMs = 0L

    /**
     * The self-heal ladder budget for the current video: prolonged stalls, wedged states, and
     * loads that produced no media all climb it, and only a new video, an explicit play or
     * retry, or sustained smooth playback starts it over.
     */
    private val recoveryBudget = PlaybackRecoveryBudget()
    private var smoothPlaybackTicks = 0
    private var decoderShedRetryUsed = false
    private var lastPlayWhenReadyChangeReason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
    private var isRebuildingPlayer = false
    private var loadFailureRecoveryPending = false
    private var preLivePlaybackSpeed: Float? = null
    private var pendingLiveDisplaySeekPositionMs: Long? = null
    private var pendingLiveDisplaySeekAtMs: Long = 0L
    private var pendingInitialLiveEdgeSeek = false

    private var currentSabrInfo: SabrStreamInfo? = null
    private var sabrPreferred = false

    private val audioOnlyMode = AudioOnlyMode()
    private var currentLocalFilePath: String? = null

    /** The audio track group of the local file that is playing, for multi-audio switching. */
    private var localAudioTrackGroup: Tracks.Group? = null
    private val clearedMediaRecoveryState = ClearedMediaRecoveryState()
    private var pendingSurfaceFirstFrameStartedAtMs = 0L
    private var surfaceFirstFrameWatchdog: Job? = null

    // Queue management
    private val queue = PlaybackQueueController()
    private val abandonedSkips = AbandonedVideoSkips()
    private var manualLoopEnabled: Boolean = false
    private var globalLoopEnabled: Boolean = false

    @Volatile private var autoplayEnabled: Boolean = true

    @Volatile private var queueAutoplayEnabled: Boolean = true
    private var autoplayCandidates: List<Video> = emptyList()
    private var autoplaySourceVideoId: String? = null

    // Videos this session already played. Every video's related list leads with the same few
    // popular songs, and autoplay re-seeds from each new video — without this memory the
    // player cycles those songs forever instead of moving on to new ones.
    private val playedVideoIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    @Volatile private var relatedCandidatesSnapshot = RelatedCandidatesSnapshot()
    private var autoplayJob: Job? = null

    @Volatile private var autoplayCountdownSeconds: Int = 0

    // Application context
    private var appContext: Context? = null

    /** Set by the DI graph; null until then, when queue advance streams as before. */
    @Volatile
    var localCopySource: LocalCopySource? = null
    var localCaptionSource: LocalCaptionSource? = null

    /** Set by the DI graph; null until then, when autoplay hides nothing as before. */
    @Volatile
    var feedExclusionsSource: FeedExclusionsSource? = null

    /** The AI Filter, kept current by [observePreferences]; autoplay seeds from it. */
    @Volatile
    private var aiFilterEnabled: Boolean = false

    // Coroutine scope
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val buildScope = PlayerBuildScope(scope)

    /**
     * Owns the HDR badge's brief on-screen life: it shows for a few seconds when an HDR track
     * starts playing, then hides on its own. Its shown state is mirrored into [playerState] below.
     */
    private val hdrBadgeVisibility = HdrBadgeVisibility(scope)

    private val autoplayCountdownController =
        AutoplayCountdownController(
            scope = scope,
            onElapsed = { performAutoAdvance() },
            log = { autoNextLog(it) },
        )
    val autoplayCountdown: StateFlow<AutoplayCountdownState> = autoplayCountdownController.state

    // The video the near-end prefetch already fired for; compared against the current video
    // so the trigger fires once per video without an explicit reset.
    private var nearEndPreloadFiredFor: String? = null

    private val preload =
        GaplessPreloadController(
            scope = scope,
            player = { player },
            context = { appContext },
            currentVideoId = { currentVideoId },
            nextTarget = { nextPreloadTarget() },
            isLooping = { _playerState.value.isLooping },
            isLiveStream = { currentIsLiveStream },
            resolveStreams = { video, ctx -> resolveStreamsForVideo(video, ctx) },
            hasLocalCopy = { video -> localCopySource?.localCopyPath(video.id) != null },
            buildMediaSource = { resolved, ctx ->
                val videoStreams = StreamProcessor.processVideoStreams(resolved.videoStreams)
                mediaLoader?.buildPreloadMediaSource(
                    context = ctx,
                    videoStream = resolved.videoStream,
                    audioStream = resolved.audioStream,
                    availableVideoStreams = videoStreams,
                    dashManifestUrl = resolved.dashManifestUrl,
                    durationSeconds = resolved.durationSeconds,
                    captions = StreamProcessor.processCaptions(resolved.subtitles),
                    mediaId = resolved.enrichedVideo.id,
                    mediaMetadata =
                        resolved.enrichedVideo
                            .toVideoSessionMetadata()
                            .toMedia3Metadata(),
                    adaptiveLadder =
                        AdaptiveLadder.forPreload(
                            // A standing manual request pins the preload ladder too, or the
                            // decoder gate would drop the requested rung before promotion.
                            resolved.videoStream ?: requestedPreloadPin(videoStreams),
                            videoStreams,
                            resolved.preferredCodec,
                            bandwidthMeter?.bitrateEstimate,
                            weakDevice = weakDevice,
                            familyOrder = tvCodecOrder,
                            decodes = decodesRung,
                            displaySupportsHdr = qualityManager?.displaySupportsHdr ?: true,
                        ),
                    availableAudioStreams = resolved.audioStreams,
                )
            },
            log = { autoNextLog(it) },
            // Lite resolves nothing for the next video while this one plays;
            // the near-end trigger is the one exception, fired when the buffer
            // is already banked to the end, so it cannot starve playback.
            deferUntilNearEnd = { true },
        )

    private val denialReloads =
        StreamDenialReloader(
            scope = scope,
            currentVideoId = { currentVideoId },
            positionMs = { player?.currentPosition ?: 0L },
            playDownload = ::playDownloadAfterDenial,
            extract = { videoId -> withTimeoutOrNull(DENIAL_RELOAD_TIMEOUT_MS) { extractForDenialReload(videoId) } },
            prepare = { videoId, extraction, startPositionMs ->
                // Teardown (stop/release) clears the current video; a reload that
                // finishes after it must not resurrect playback.
                if (currentVideoId != videoId || player == null) {
                    false
                } else {
                    val resume = player?.playWhenReady ?: true
                    prepareExtractedStreams(videoId, extraction, startPositionMs, keepAudioOnly = audioOnlyMode.isActive)
                        .also { prepared -> if (prepared && resume) resumePlaybackInternal() }
                }
            },
            evictCache = { clearCacheForCurrentVideo() },
            abandon = ::abandonDeniedVideo,
            log = { message ->
                Log.w(DENIAL_TAG, message)
                PlayerDiagnostics.logWarning(DENIAL_TAG, message)
            },
        )
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingReloadJob: Job? = null
    private val reloadGeneration = ReloadGeneration()
    private val autoplayGeneration = ReloadGeneration()
    private var advanceWakeLock: PowerManager.WakeLock? = null

    /**
     * The extraction a denied-stream reload replays with. On TV the reload targets SABR
     * first — the attested path that cannot be cut off mid-video the way the unattested
     * fast clients are — and only falls back to the plain ladder when SABR resolves
     * nothing, so a video is never abandoned for a SABR outage. Phones re-race the
     * ladder exactly as before.
     */
    private suspend fun extractForDenialReload(videoId: String): InnerTubeVideoStreamExtractor.VideoExtractionResult? {
        if (!isTelevision()) return InnerTubeVideoStreamExtractor.extract(videoId)
        return InnerTubeVideoStreamExtractor.extract(videoId, forceSabr = true)
            ?: InnerTubeVideoStreamExtractor.extract(videoId)
    }

    private fun isOnMainThread(): Boolean = Looper.myLooper() == Looper.getMainLooper()

    private fun isDisplayInteractive(): Boolean =
        appContext?.let { context ->
            runCatching {
                val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                pm.isInteractive
            }.getOrDefault(true)
        } ?: true

    private fun isTelevision(): Boolean =
        appContext?.let { context ->
            runCatching {
                val uiModeManager =
                    context.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
                uiModeManager?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
            }.getOrDefault(false)
        } == true

    private fun acquireAdvanceWakeLock() {
        val ctx = appContext ?: return
        try {
            if (advanceWakeLock == null) {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
                advanceWakeLock =
                    pm
                        .newWakeLock(
                            PowerManager.PARTIAL_WAKE_LOCK,
                            "YouGlideTube:AutoAdvanceWakeLock",
                        ).apply { setReferenceCounted(false) }
            }
            if (advanceWakeLock?.isHeld != true) {
                advanceWakeLock?.acquire(60_000L)
                Log.d(TAG, "Advance wake lock acquired")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to acquire advance wake lock", e)
        }
    }

    private fun releaseAdvanceWakeLock() {
        try {
            if (advanceWakeLock?.isHeld == true) {
                advanceWakeLock?.release()
                Log.d(TAG, "Advance wake lock released")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to release advance wake lock", e)
        }
    }

    private fun playerStateName(state: Int?): String =
        when (state) {
            Player.STATE_IDLE -> "IDLE"
            Player.STATE_BUFFERING -> "BUFFERING"
            Player.STATE_READY -> "READY"
            Player.STATE_ENDED -> "ENDED"
            null -> "NO_PLAYER"
            else -> "UNKNOWN($state)"
        }

    private fun autoNextSnapshot(): String {
        if (!isOnMainThread()) {
            val nextTarget = runCatching { nextPreloadTarget()?.video?.id }.getOrNull()
            return "thread=${Thread.currentThread().name} main=false playerSnapshot=skipped " +
                "stateVideo=${_playerState.value.currentVideoId} managerVideo=$currentVideoId " +
                "queue=${queue.currentIndex}/${queue.size} hasNext=${hasNext()} " +
                "autoplay=$autoplayEnabled candidates=${autoplayCandidates.size} target=$nextTarget " +
                preload.diagnostics
        }
        val p = player
        val nextTarget = runCatching { nextPreloadTarget()?.video?.id }.getOrNull()
        return "video=$currentVideoId exo=${playerStateName(p?.playbackState)} " +
            "pwr=${p?.playWhenReady} playing=${p?.isPlaying} " +
            "pos=${p?.currentPosition}/${p?.duration} idx=${p?.currentMediaItemIndex} count=${p?.mediaItemCount} " +
            "queue=${queue.currentIndex}/${queue.size} hasNext=${hasNext()} " +
            "autoplay=$autoplayEnabled candidates=${autoplayCandidates.size} target=$nextTarget " +
            "${preload.diagnostics} " +
            "audioOnly=${audioOnlyMode.isActive} tracksDisabled=${audioOnlyMode.tracksDisabled} " +
            "surface=$isSurfaceReady live=$currentIsLiveStream"
    }

    private fun autoNextLog(message: String) {
        val full = "$message | ${autoNextSnapshot()}"
        Log.w(AUTO_NEXT_TAG, full)
        PlayerDiagnostics.logWarning(AUTO_NEXT_TAG, full)
    }

    @Volatile private var videoMediaSession: MediaSession? = null
    private var videoSessionButtonsJob: Job? = null

    fun getVideoMediaSession(): MediaSession? = videoMediaSession

    private fun initializeVideoMediaSession(context: Context) {
        if (videoMediaSession != null) return
        val realPlayer = player ?: return
        try {
            val appCtx = context.applicationContext
            val launchIntent =
                appCtx.packageManager
                    .getLaunchIntentForPackage(appCtx.packageName)
                    ?.apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra("open_video_player", true)
                    }
            val sessionActivity =
                launchIntent?.let {
                    PendingIntent.getActivity(
                        appCtx,
                        1002,
                        it,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                }

            val sessionPlayer =
                object : ForwardingPlayer(realPlayer) {
                    override fun getMediaMetadata(): MediaMetadata {
                        val v = GlobalPlayerState.currentVideo.value ?: return super.getMediaMetadata()
                        return v.toVideoSessionMetadata().toMedia3Metadata()
                    }

                    override fun getAvailableCommands(): Player.Commands =
                        super
                            .getAvailableCommands()
                            .buildUpon()
                            .add(Player.COMMAND_SEEK_TO_NEXT)
                            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                            .build()

                    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

                    override fun seekToNext() {
                        autoNextLog("MediaSession seekToNext")
                        this@EnhancedPlayerManager.skipToNextFromSession()
                    }

                    override fun seekToNextMediaItem() {
                        autoNextLog("MediaSession seekToNextMediaItem")
                        this@EnhancedPlayerManager.skipToNextFromSession()
                    }

                    override fun seekToPrevious() {
                        this@EnhancedPlayerManager.playPrevious()
                    }

                    override fun seekToPreviousMediaItem() {
                        this@EnhancedPlayerManager.playPrevious()
                    }

                    override fun hasNextMediaItem(): Boolean = this@EnhancedPlayerManager.hasNextForSession()

                    override fun hasPreviousMediaItem(): Boolean = this@EnhancedPlayerManager.hasPrevious()
                }

            val controls =
                VideoSessionButtons(
                    context = appCtx,
                    currentState = { _playerState.value.toVideoSessionState() },
                    onLoop = { target ->
                        toggleLoop(target.videoLoop)
                        if (queue.loopEnabled != target.queueLoop) toggleQueueLoop(target.queueLoop)
                    },
                    onShuffle = ::toggleQueueShuffle,
                )
            val builder =
                MediaSession
                    .Builder(appCtx, sessionPlayer)
                    .setId("flow_video_session")
                    .setBitmapLoader(sessionArtworkBitmapLoader(appCtx))
                    .setCallback(controls.callback)
            if (sessionActivity != null) builder.setSessionActivity(sessionActivity)
            videoMediaSession = builder.build()
            videoSessionButtonsJob =
                scope.launch {
                    _playerState
                        .map { it.toVideoSessionState() }
                        .distinctUntilChanged()
                        .collect { state -> videoMediaSession?.setMediaButtonPreferences(controls.buttons(state)) }
                }
            Log.d(TAG, "Video MediaSession created")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create video MediaSession", e)
        }
    }

    private fun releaseVideoMediaSession() {
        videoSessionButtonsJob?.cancel()
        videoSessionButtonsJob = null
        try {
            videoMediaSession?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to release video MediaSession", e)
        }
        videoMediaSession = null
    }

    private fun EnhancedPlayerState.toVideoSessionState() =
        VideoSessionControls.State(
            videoLooping = isLooping,
            queueLooping = isQueueLooping,
            queueShuffled = isQueueShuffled,
            queueSize = queueSize,
        )

    /**
     * Set to true while PlaybackRefocusEffect is recovering from a screen-off/on cycle.
     * Prevents onPlaybackStateChanged(STATE_ENDED) from skipping to the next video or
     * seeking to 0 during the transient states that ExoPlayer goes through during recovery.
     */
    @Volatile private var isRecoveringFromBackground = false

    /** Call at the start of a screen-off recovery sequence (before prepare()). */
    fun beginBackgroundRecovery() {
        isRecoveringFromBackground = true
    }

    /** Call after the recovery sequence completes or is abandoned. */
    fun endBackgroundRecovery() {
        isRecoveringFromBackground = false
    }

    // Modular components
    private val playerFactory = PlayerFactory()
    private val backgroundServiceManager = BackgroundServiceManager()
    private var cacheManager: PlayerCacheManager? = null
    private var diskReadAhead: DiskReadAhead? = null
    private var qualityRungWarmer: QualityRungWarmer? = null
    private var qualityManager: QualityManager? = null
    private var surfaceManager: SurfaceManager? = null
    private var sponsorBlockHandler: SponsorBlockHandler? = null
    private var playbackTracker: PlaybackTracker? = null
    private var errorHandler: PlayerErrorHandler? = null

    private val _playbackAbandonedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val playbackAbandonedEvent: SharedFlow<Unit> = _playbackAbandonedEvent.asSharedFlow()

    private val _decoderFailureEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val decoderFailureEvent: SharedFlow<Unit> = _decoderFailureEvent.asSharedFlow()

    private val _queueAutoAdvanceEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val queueAutoAdvanceEvent: SharedFlow<Unit> = _queueAutoAdvanceEvent.asSharedFlow()

    /** Emitted when a video plays to its end, before looping or autoplay replaces it. */
    private val _playbackCompletedEvent = MutableSharedFlow<PlaybackCompletion>(extraBufferCapacity = 4)
    val playbackCompletedEvent: SharedFlow<PlaybackCompletion> = _playbackCompletedEvent.asSharedFlow()

    private var audioFeaturesManager: AudioFeaturesManager? = null
    private var mediaLoader: MediaLoader? = null

    // Public Queue State
    val queueVideos: StateFlow<List<Video>> = queue.videos
    val currentQueueIndexState: StateFlow<Int> = queue.currentIndexState

    private val _firstFrameVideoId = MutableStateFlow<String?>(null)

    /** The video whose picture is on the surface, set by its first rendered frame. */
    val firstFrameVideoId: StateFlow<String?> = _firstFrameVideoId.asStateFlow()

    // Public surface ready state
    val isSurfaceReady: Boolean
        get() = surfaceManager?.isSurfaceReady ?: false

    // ===== Initialization =====

    fun initialize(context: Context) {
        appContext = context.applicationContext

        if (player == null) {
            val built = buildScope.open()
            initializeComponents(context)
            initializePlayer(context)
            setupPlayerListener()
            startPlaybackTracker()
            observePreferences(context, built)
            initializeVideoMediaSession(context)
            Log.d(TAG, "Player initialized")
        }
    }

    /**
     * Cold-start entry point: does the disk-bound preparation off the main thread, then finishes
     * construction on it.
     *
     * [initialize] must run on the main thread because ExoPlayer binds to the calling Looper, but
     * the expensive part is not the object graph — it is the DataStore reads and the SimpleCache
     * index scan underneath it. Preloading those leaves the main thread paying only for
     * construction. [appContext] is assigned up front so a playback request arriving mid-flight
     * can still fall back to a synchronous [initialize].
     */
    suspend fun initializeAsync(context: Context) {
        if (player != null) return
        val applicationContext = context.applicationContext
        appContext = applicationContext
        withContext(Dispatchers.IO) {
            playerFactory.preloadPreferences(applicationContext)
            PlayerCacheManager.preload(applicationContext)
        }
        withContext(Dispatchers.Main) { initialize(applicationContext) }
    }

    /**
     * The ladder filter for Auto: a rung is out when its short side is taller than the
     * screen's short side (phones only — a 4K TV often reports a 1080p UI display mode,
     * and filtering on it removed every 2160p rung from Auto), or when no hardware
     * decoder plays it at its size and frame rate.
     * A rung without dimensions to judge by is kept — the manifest builder drops it anyway
     * when it cannot be described. On TV a rung whose frame rate is unknown is judged at
     * 60 fps, never by size alone: a 2160p30-only decoder must not pass for a 60 fps video.
     */
    private fun buildDecodesPredicate(context: Context): (VideoStream) -> Boolean {
        val displaySize =
            runCatching { Util.getCurrentDisplayModeSize(context) }
                .getOrNull()
        val screenShortSide =
            if (displaySize != null && displaySize.x > 0 && displaySize.y > 0) {
                minOf(displaySize.x, displaySize.y)
            } else {
                0
            }
        val isTv = isTelevision()
        return { stream ->
            val itag = stream.itagItem
            val width = itag?.width ?: 0
            val height = itag?.height ?: 0
            if (width <= 0 || height <= 0) {
                true
            } else if (!isTv && screenShortSide > 0 && minOf(width, height) > screenShortSide) {
                false
            } else {
                val mime = VideoCodecUtils.mimeTypeForCodecKey(VideoCodecUtils.codecKeyFromStream(stream))
                val frameRate = VideoCodecUtils.frameRateFromStream(stream)
                mime == null ||
                    if (isTv) {
                        DeviceCapabilities.decodesTv(mime, width, height, frameRate)
                    } else {
                        DeviceCapabilities.decodes(mime, width, height, frameRate)
                    }
            }
        }
    }

    private fun initializeComponents(context: Context) {
        // Initialize cache manager
        cacheManager = PlayerCacheManager(context) { currentVideoId }.also { it.initialize() }

        // Initialize surface manager
        surfaceManager = SurfaceManager()

        // Initialize sponsor block handler
        sponsorBlockHandler = SponsorBlockHandler(scope)

        // Initialize audio features manager
        audioFeaturesManager = AudioFeaturesManager(scope, _playerState)

        // Initialize bandwidth meter and track selector via factory
        bandwidthMeter = playerFactory.createBandwidthMeter(context)
        videoSizeCap = VideoSizeCap.forDevice(context)
        // Codec-policy weakness only: on TV the hardware-probed codec order and decoder
        // gate govern, so a small-heap 2 GB TV is not trapped in an H.264-only ladder
        // that tops out at 1080p. Buffer/memory policy reads the heap separately.
        weakDevice = DeviceCapabilities.isWeakDevice(context) && !isTelevision()
        decodesRung = buildDecodesPredicate(context)
        // The SABR warm/upgrade policy is decided here, once, from the real device: no
        // later caller can bypass the low-RAM TV gate by omitting a context.
        SabrPrewarm.initialize(context)
        if (isTelevision()) {
            // The TV codec order comes from hardware probes, not from the tallest height a
            // decoder merely claims: a family whose hardware decoder only manages 2160p30
            // never anchors a 4K ladder, and VP9 leads where every family manages 2160p60.
            // The extractor is told too, so its ladder prefers the TV client on this device.
            tvCodecOrder = DeviceCapabilities.tvCodecOrder()
            tvMimeTypes = DeviceCapabilities.tvOrderedMimeTypes()
            io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor.tvPreferred = true
        }
        trackSelector = playerFactory.createTrackSelector(context, videoSizeCap)

        // Initialize media loader
        mediaLoader =
            MediaLoader(context.applicationContext, _playerState, cacheManager, surfaceManager).also { loader ->
                loader.onSabrFallbackNeeded = {
                    scope.launch {
                        Log.w(TAG, "SABR fallback triggered — requesting full re-extraction")
                        // The reload captures the position first; the media stays in place
                        // until fresh streams replace it, never IDLE with zero items.
                        onStreamsDenied()
                        currentSabrInfo = null
                        loader.releaseSabr()
                    }
                }
                loader.onSubtitleLoadFailed = { index, label ->
                    val failed = subtitleTracks.captions.getOrNull(index)
                    scope.launch {
                        _subtitleLoadFailedEvent.emit(
                            SubtitleLoadFailure(
                                index = index,
                                label = label,
                                language = failed?.languageTag,
                                isTranslated = failed?.isTranslated == true,
                            ),
                        )
                    }
                }
            }

        // Initialize quality manager
        qualityManager =
            QualityManager(
                bandwidthMeter = bandwidthMeter,
                trackSelector = trackSelector,
                videoSizeCap = videoSizeCap,
                stateFlow = _playerState,
                onQualitySwitch = { stream, position ->
                    currentVideoStream = stream
                    loadMediaInternal(stream, currentAudioStream, position)
                },
                weakDevice = weakDevice,
                familyOrder = tvCodecOrder,
                tvMimeTypes = tvMimeTypes,
                isTelevision = isTelevision(),
                onWarmRung = { stream, position -> qualityRungWarmer?.warm(stream, position) },
            )

        // A rung the hardware cannot decode is not a rung at all: Auto's ladder is filtered
        // to what a hardware decoder plays at the screen's size. Manual pins escape it.
        qualityManager?.decodesRung = decodesRung
        qualityManager?.displaySupportsHdr = DeviceCapabilities.displaySupportsHdr(context)

        // Initialize error handler
        errorHandler =
            PlayerErrorHandler(
                appContext = context.applicationContext,
                stateFlow = _playerState,
                onReloadStream = { position, reason -> reloadCurrentStream(position, reason) },
                onQualityDowngrade = { attemptQualityDowngrade() },
                onPlaybackShutdown = { onPlaybackShutdown() },
                isPlayingDeviceFile = { currentLocalFilePath != null },
                onStreamExpired = { onStreamsDenied() },
                onPlaybackAbandoned = { if (!skipAbandonedVideo()) scope.launch { _playbackAbandonedEvent.emit(Unit) } },
                onDecoderGaveUp = { scope.launch { _decoderFailureEvent.emit(Unit) } },
                onGatedCodecFallback = { position -> qualityManager?.fallbackToAlternateCodec(position) ?: false },
                getFailedStreamUrls = {
                    qualityManager?.let { qm ->
                        availableVideoStreams.filter { qm.hasStreamFailed(it.getContent()) }.map { it.getContent() }.toSet()
                    } ?: emptySet()
                },
                markStreamFailed = { url -> qualityManager?.markStreamFailed(url) },
                incrementStreamErrors = { qualityManager?.incrementStreamErrors() },
                getStreamErrorCount = { qualityManager?.streamErrorCount ?: 0 },
                isAdaptiveQualityEnabled = { qualityManager?.isAdaptiveQualityEnabled ?: true },
                getManualQualityHeight = { qualityManager?.manualQualityHeight },
                getCurrentVideoStream = { currentVideoStream },
                getCurrentAudioStream = { currentAudioStream },
                getAvailableAudioStreams = { availableAudioStreams },
                setCurrentAudioStream = { audio -> currentAudioStream = audio },
                setRecoveryState = { errorHandler?.setRecovery() },
                reloadPlaybackManager = { reloadPlaybackManager() },
                onDecoderRebuild = { shedAndRebuildAfterDecoderFailure() },
            )

        // Initialize playback tracker
        playbackTracker =
            PlaybackTracker(
                scope = scope,
                stateFlow = _playerState,
                // skipToSegmentEnd, not a raw seek: a CLOSEST_SYNC seek lands on the keyframe before a
                // short segment, which re-arms the skip and loops the outro forever (#814).
                onSponsorBlockTick = { pos ->
                    sponsorBlockHandler?.checkForSkip(pos)?.let { skipToSegmentEnd(it) }
                },
                onBufferingDetected = {
                    qualityManager?.let { qm ->
                        qm.incrementBufferingCount()
                        if (qm.hasReachedBufferingThreshold()) {
                            val position = player?.currentPosition ?: 0L
                            val bufferedAhead = (player?.bufferedPosition ?: 0L) - position
                            qm.checkAdaptiveQualityDowngrade(
                                forceCheck = true,
                                currentPosition = position,
                                videoId = currentVideoId,
                                bufferedAheadMs = bufferedAhead,
                            )
                            qm.resetBufferingCount()
                        }
                    }
                },
                onProlongedStall = {
                    // A mid-playback stop with no error must heal itself, and repeating the
                    // reload that already failed is not healing: each stall climbs the ladder
                    // from same-URL reload to re-extraction to an in-place player rebuild.
                    val stalledVideoId = currentVideoId
                    if (stalledVideoId != null && currentLocalFilePath == null) {
                        if (RefusedStreamRecovery.isSwapInFlight(stalledVideoId)) {
                            // A refused-stream swap is already fetching replacement
                            // URLs; reloading now would reopen the refused ones under
                            // it. The tracker re-arms and asks again if still stuck.
                            Log.w(TAG, "Prolonged stall for $stalledVideoId while a stream swap is in flight; deferring")
                        } else {
                            // Live included: the ladder reloads the manifest and
                            // rejoins at the live edge (see escalateRecovery), and a
                            // manual pin reloads at its pinned height, never lower.
                            Log.w(TAG, "Prolonged stall at ${player?.currentPosition}ms live=$currentIsLiveStream; escalating recovery")
                            PlayerDiagnostics.logWarning(TAG, "Prolonged stall live=$currentIsLiveStream; escalating recovery")
                            escalateRecovery(if (currentIsLiveStream) "prolonged-live-stall" else "prolonged-stall")
                        }
                    }
                },
                onSmoothPlayback = {
                    qualityManager?.resetBufferingCount()
                    // Sustained smooth playback earns the ladder back: a video that played
                    // well for a while and stalls again is a new incident, not the old one.
                    if (player?.isPlaying == true) {
                        smoothPlaybackTicks++
                        if (smoothPlaybackTicks >= SMOOTH_PLAYBACK_RESET_TICKS) {
                            smoothPlaybackTicks = 0
                            recoveryBudget.reset()
                            decoderShedRetryUsed = false
                        }
                    }
                },
                onWedgedPlayback = { wedge -> onWedgedPlayback(wedge) },
                onBandwidthCheckNeeded = {
                    qualityManager?.let { qm ->
                        if (qm.shouldCheckBandwidth()) {
                            qm.updateBandwidthCheckTime()
                            val position = player?.currentPosition ?: 0L
                            val bufferedAhead = (player?.bufferedPosition ?: 0L) - position
                            qm.checkAdaptiveQualityDowngrade(
                                forceCheck = false,
                                currentPosition = position,
                                videoId = currentVideoId,
                                bufferedAheadMs = bufferedAhead,
                            )
                            qm.checkAdaptiveQualityUpgrade(position, bufferedAhead)
                        }
                    }
                },
                onLivePlaybackTick = { exoPlayer ->
                    mediaLoader?.getActiveSabrOrchestrator()?.updatePlayhead(exoPlayer.currentPosition)
                    updateLiveEdgeState(exoPlayer)
                    if (currentIsLiveStream &&
                        _playerState.value.playbackSpeed > 1.0f &&
                        isPlayerAtLiveEdge(exoPlayer)
                    ) {
                        setPlaybackSpeed(1.0f)
                    }
                },
                onNearEndTick = { positionMs, durationMs -> maybePrefetchNearEnd(positionMs, durationMs) },
                isTelevision = isTelevision(),
            )
    }

    private fun initializePlayer(context: Context) {
        val effects =
            audioEffects ?: EntryPointAccessors
                .fromApplication(context.applicationContext, AudioEffectsEntryPoint::class.java)
                .also { audioEffects = it }
        val loadControl = playerFactory.createLoadControl(context)
        // Fresh processor per player instance — a sink must never share one with a live player.
        val equalizer =
            EqualizerAudioProcessor().also {
                it.setSpec(effects.equalizerRepository().processingSpec.value)
            }
        videoEqualizer = equalizer
        if (eqObserver == null) {
            eqObserver =
                scope.launch {
                    effects.equalizerRepository().processingSpec.collect { spec -> videoEqualizer?.setSpec(spec) }
                }
        }
        val renderersFactory = playerFactory.createRenderersFactory(context, arrayOf(equalizer), subtitleDelay)

        player =
            playerFactory.createPlayer(
                context = context,
                trackSelector = trackSelector!!,
                loadControl = loadControl,
                renderersFactory = renderersFactory,
                bandwidthMeter = bandwidthMeter!!,
                dataSourceFactory = cacheManager?.getDataSourceFactory(),
            )
        // A TV decoder that cannot sustain 4K drops frames while the buffer stays full, so
        // the rebuffer stall net never fires: the drop reports step the rung down instead.
        // TV-only — a phone that plays smoothly today must not gain a new step-down path.
        player?.addAnalyticsListener(
            PlaybackAnalyticsLogger(
                tag = TAG,
                videoIdProvider = { currentVideoId },
                onDecoderOverload =
                    if (isTelevision()) {
                        {
                            qualityManager?.let { qm ->
                                val position = player?.currentPosition ?: 0L
                                val bufferedAhead = (player?.bufferedPosition ?: 0L) - position
                                qm.onDecoderOverload(position, currentVideoId, bufferedAhead)
                            }
                        }
                    } else {
                        null
                    },
                isTelevision = isTelevision(),
            ),
        )
        diskReadAhead =
            player?.let { built ->
                cacheManager?.let { cache ->
                    DiskReadAhead(context.applicationContext, built, cache, PlayerPreferences(context), scope)
                        .also(built::addAnalyticsListener)
                }
            }
        // No rung warmer: a quality tap climbs through the track selector at
        // once, and a parallel warm fetch only competes with the segments the
        // player itself is fetching (Lite fetches nothing beside playback).
        qualityRungWarmer = null
        player?.addAnalyticsListener(
            RenderedFirstFrameListener(currentVideoId = { currentVideoId }) { videoId -> _firstFrameVideoId.value = videoId },
        )
        player?.let { built ->
            audioSessionAnnouncer =
                AudioSessionAnnouncer(effects.audioSessionRegistry(), AudioEffect.CONTENT_TYPE_MOVIE) {
                    audioFeaturesManager?.onAudioSessionChanged()
                }.also { it.attach(built) }
        }

        audioFeaturesManager?.setPlayer(player!!)

        // Apply initial loop preference + restore remembered playback speed
        scope.launch {
            val prefs = PlayerPreferences(context)
            val loopEnabled = prefs.videoLoopEnabled.first()
            player?.repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            if (prefs.rememberPlaybackSpeed.first()) {
                val savedSpeed = prefs.playbackSpeed.first()
                if (savedSpeed != 1.0f) setPlaybackSpeed(savedSpeed)
            }
        }

        surfaceManager?.reattachSurfaceIfValid(player)
    }

    fun setVolumeBoost(volume: Float) {
        audioFeaturesManager?.setVolumeBoost(player, volume)
    }

    private fun observePreferences(
        context: Context,
        built: CoroutineScope,
    ) {
        audioFeaturesManager?.observeSkipSilencePreference(context, built)
        audioFeaturesManager?.observeStableVolumePreference(context, built)

        val prefs = PlayerPreferences(context)
        built.launch {
            prefs.sponsorBlockEnabled.collect { isEnabled ->
                sponsorBlockHandler?.setEnabled(isEnabled)
            }
        }
        built.launch {
            prefs.showHdrBadge.collect { isEnabled ->
                hdrBadgeVisibility.setEnabled(isEnabled)
            }
        }
        built.launch {
            prefs.aiFilterEnabled.collect { isEnabled ->
                aiFilterEnabled = isEnabled
            }
        }
        built.launch {
            hdrBadgeVisibility.shownBadge.collect { shown ->
                _playerState.value = _playerState.value.copy(hdrBadgeState = shown)
            }
        }
        sponsorBlockHandler?.let { handler ->
            built.launch {
                handler.muteEvent.collect { muted -> if (muted) player?.mute() else player?.unmute() }
            }
        }

        built.launch {
            prefs.videoLoopEnabled.collect { isEnabled ->
                globalLoopEnabled = isEnabled
                player?.repeatMode = if (isEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                updateEffectiveLoopState()
            }
        }

        built.launch {
            combine(prefs.autoEnableSubtitles, prefs.preferredSubtitleLanguage) { enabled, language ->
                SubtitleAutoPolicy(enabled, language)
            }.collect { policy ->
                if (subtitleTracks.setPolicy(policy)) {
                    publishSubtitles()
                    applySubtitleTrackSelection()
                }
            }
        }

        built.launch {
            prefs.autoplayEnabled.collect { isEnabled ->
                autoplayEnabled = isEnabled
            }
        }

        built.launch {
            prefs.queueAutoplayEnabled.collect { isEnabled ->
                queueAutoplayEnabled = isEnabled
            }
        }

        built.launch {
            prefs.autoplayCountdownSeconds.collect { seconds ->
                val previousSeconds = autoplayCountdownSeconds
                autoplayCountdownSeconds = seconds
                if (seconds > 0) {
                    preload.clear()
                } else if (previousSeconds > 0 && player?.playbackState == Player.STATE_READY) {
                    preload.request("autoplay-countdown-disabled")
                }
            }
        }

        // Collect per-category SponsorBlock actions and update handler
        SponsorBlockCategories.all.forEach { category ->
            built.launch {
                prefs.sbActionForCategory(category).collect { action ->
                    val current = sponsorBlockHandler?.categoryActions?.toMutableMap() ?: mutableMapOf()
                    current[category] = action
                    sponsorBlockHandler?.categoryActions = current
                }
            }
        }
    }

    // ===== Player Listener =====

    private fun setupPlayerListener() {
        player?.addListener(
            object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.height > 0) {
                        _playerState.value =
                            _playerState.value.copy(
                                effectiveQuality = VideoCodecUtils.qualityClass(videoSize.width, videoSize.height),
                            )
                        refreshHdrBadgeState()
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    val exoLive = player?.isCurrentMediaItemLive == true
                    _playerState.value =
                        _playerState.value.copy(
                            isBuffering = playbackState == Player.STATE_BUFFERING,
                            playWhenReady = player?.playWhenReady ?: false,
                            hasEnded = playbackState == Player.STATE_ENDED && !isRecoveringFromBackground && !exoLive,
                        )
                    if (playbackState == Player.STATE_READY ||
                        playbackState == Player.STATE_ENDED ||
                        playbackState == Player.STATE_BUFFERING
                    ) {
                        autoNextLog(
                            "onPlaybackStateChanged ${playerStateName(playbackState)} " +
                                "recovering=$isRecoveringFromBackground live=$exoLive",
                        )
                    }

                    if (playbackState == Player.STATE_ENDED && !isRecoveringFromBackground && exoLive) {
                        val now = System.currentTimeMillis()
                        if (now - lastLiveEdgeRecoveryMs < 2500L) {
                            autoNextLog("STATE_ENDED on live again too soon -> stop recovering")
                            _playerState.value = _playerState.value.copy(hasEnded = true)
                        } else {
                            lastLiveEdgeRecoveryMs = now
                            autoNextLog("STATE_ENDED on live -> seekToLiveEdge")
                            seekToLiveEdge(resetSpeed = false)
                            player?.play()
                        }
                        return
                    }

                    if (playbackState == Player.STATE_ENDED && !isRecoveringFromBackground) {
                        acquireAdvanceWakeLock()
                        autoNextLog("STATE_ENDED branch entered")
                        emitPlaybackCompletion()
                        if (_playerState.value.isLooping) {
                            autoNextLog("STATE_ENDED loop replay")
                            player?.seekTo(0)
                            player?.play()
                        } else {
                            maybeStartAutoplayCountdownOrAdvance()
                        }
                    }

                    if (playbackState == Player.STATE_BUFFERING) {
                        logBandwidthInfo()
                    }

                    if (playbackState == Player.STATE_READY) {
                        releaseAdvanceWakeLock()
                        // On low-RAM TV the next video's extraction must not compete with the
                        // current video's buffer at its shallowest moment; the near-end
                        // trigger still resolves it in time to advance.
                        // Nothing for the next video is resolved at STATE_READY:
                        // the first segments are still banking the cushion, and
                        // a next-video extraction competes with them. The
                        // near-end trigger resolves it in time to advance.
                        autoNextLog("STATE_READY preload deferred until near end")
                    }

                    if (playbackState == Player.STATE_READY && pendingInitialLiveEdgeSeek) {
                        player?.let { exoPlayer ->
                            if (currentIsLiveStream || exoPlayer.isCurrentMediaItemLive) {
                                pendingInitialLiveEdgeSeek = false
                                if (exoPlayer.currentMediaItem != null) {
                                    exoPlayer.seekToDefaultPosition(exoPlayer.currentMediaItemIndex)
                                } else {
                                    exoPlayer.seekToDefaultPosition()
                                }
                                val liveEdgePosition =
                                    exoPlayer.duration
                                        .takeIf { it > 0L && it != C.TIME_UNSET }
                                        ?: exoPlayer.currentPosition.coerceAtLeast(0L)
                                markLiveDisplaySeek(liveEdgePosition)
                                updateLiveEdgeState(exoPlayer)
                            }
                        }
                    }
                }

                override fun onMediaItemTransition(
                    mediaItem: androidx.media3.common.MediaItem?,
                    reason: Int,
                ) {
                    autoNextLog("onMediaItemTransition reason=$reason mediaId=${mediaItem?.mediaId}")
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
                    ) {
                        val idx = player?.currentMediaItemIndex ?: 0
                        if (idx >= 1 && preload.preloaded != null) {
                            releaseAdvanceWakeLock()
                            promotePreloadedItem()
                        }
                    }
                }

                override fun onTimelineChanged(
                    timeline: Timeline,
                    reason: Int,
                ) {
                    autoNextLog("onTimelineChanged reason=$reason windows=${timeline.windowCount}")
                }

                override fun onRenderedFirstFrame() {
                    Log.d(TAG, "First frame rendered - video renderer working")
                    surfaceManager?.setSurfaceReady(true)
                    errorHandler?.onFirstFrameRendered()
                    surfaceFirstFrameWatchdog?.cancel()
                    surfaceFirstFrameWatchdog = null
                    pendingSurfaceFirstFrameStartedAtMs.takeIf { it > 0L }?.let { startedAtMs ->
                        pendingSurfaceFirstFrameStartedAtMs = 0L
                        Log.w(
                            "GlideVideoLifecycle",
                            "firstFrameAfterSurfaceAttach latencyMs=${SystemClock.elapsedRealtime() - startedAtMs} " +
                                "video=$currentVideoId pos=${player?.currentPosition} pwr=${player?.playWhenReady}",
                        )
                    }
                    val rendererAvailable = isVideoRendererAvailable()
                    Log.d(TAG, "Video renderer confirmed available after first frame: $rendererAvailable")
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    // isPlaying is true only in STATE_READY, where isBuffering is
                    // false by definition — a forced isBuffering=true that outlived
                    // its READY event is cleared the moment playback resumes.
                    _playerState.value =
                        _playerState.value.copy(
                            isPlaying = isPlaying,
                            isBuffering = if (isPlaying) false else _playerState.value.isBuffering,
                        )
                    if (isPlaying) abandonedSkips.onPlaybackStarted()
                    hdrBadgeVisibility.onPlayingChanged(isPlaying)
                    autoNextLog("onIsPlayingChanged isPlaying=$isPlaying")
                }

                override fun onPlayWhenReadyChanged(
                    playWhenReady: Boolean,
                    reason: Int,
                ) {
                    lastPlayWhenReadyChangeReason = reason
                    _playerState.value = _playerState.value.copy(playWhenReady = playWhenReady)
                    autoNextLog("onPlayWhenReadyChanged playWhenReady=$playWhenReady reason=$reason")
                }

                override fun onPlayerError(error: PlaybackException) {
                    errorHandler?.handleError(error, player)
                }

                override fun onTracksChanged(tracks: Tracks) {
                    if (subtitleTracks.onTracksChanged(tracks)) publishSubtitles()
                    applySubtitleTrackSelection()
                    refreshHdrBadgeState()
                    if (currentIsLiveStream) updateLiveQualityOptions(tracks)
                    if (currentLocalFilePath != null) updateLocalAudioTracks(tracks)
                }
            },
        )
    }

    /**
     * Re-reads the badge off the selected video track's resolved format. Called on track changes —
     * the quality switch and the next video both re-select tracks — and on the first decoded size,
     * which is when the format is certainly selected. No polling: the player only calls these
     * listeners when something actually changed. The badge itself shows only briefly: an HDR
     * track re-shows it for a few seconds, an SDR one hides it at once.
     */
    private fun refreshHdrBadgeState() {
        hdrBadgeVisibility.onBadgeStateChanged(
            HdrBadgeState.fromFormat(player?.videoFormat),
            player?.isPlaying == true,
        )
    }

    private fun startPlaybackTracker() {
        player?.let { playbackTracker?.start(it) }
    }

    // ===== Offline / Local File Playback =====

    /**
     * Play a local (downloaded) file directly, bypassing all stream requirements.
     * Muxed MP4 files are self-contained with both audio and video tracks.
     *
     * @param savedSegments Optional SponsorBlock segments loaded from local DB.
     *   When non-empty, they are applied directly without a network call, enabling
     *   offline sponsor-skip. Pass null to fall back to fetching from the API.
     */
    fun playLocalFile(
        videoId: String,
        filePath: String,
        savedSegments: List<SponsorBlockSegment>? = null,
        preservePosition: Long? = null,
        subtitles: List<ResolvedCaption> = emptyList(),
    ) {
        Log.d(TAG, "playLocalFile: videoId=$videoId, path=$filePath, offlineSegments=${savedSegments?.size}, resumePos=$preservePosition")
        resetPlaybackStateForNewVideo(videoId)
        updateLivePlaybackMode(isLive = false)
        configureTrackSelectorForLocalFile()
        // The previous video's audio options must not linger until this file's tracks arrive.
        localAudioTrackGroup = null
        _playerState.value = _playerState.value.copy(availableAudioTracks = emptyList(), currentAudioTrack = 0)
        currentVideoId = videoId
        currentLocalFilePath = filePath
        subtitleTracks.load(videoId, StreamProcessor.processCaptions(subtitles), acceptsEmbedded = true)
        publishSubtitles()
        startPlaybackTracker()

        // Stored segments win even when empty (looked up, none found); a device file has none to look up.
        sponsorBlockHandler?.reset()
        when {
            savedSegments != null -> sponsorBlockHandler?.loadSegmentsFromList(videoId, savedSegments)
            LocalMediaIds.isLocal(videoId) -> Unit
            else -> sponsorBlockHandler?.loadSegments(videoId)
        }

        loadMediaInternal(
            videoStream = null,
            audioStream = null,
            localFilePath = filePath,
            preservePosition = preservePosition,
        )
    }

    /** Adds a subtitle file to the device file that is playing and shows it, where it was. */
    fun addLocalCaption(caption: ResolvedCaption): Boolean {
        val videoId = currentVideoId ?: return false
        val path = currentLocalFilePath ?: return false
        val position = player?.currentPosition ?: 0L
        val playWhenReady = player?.playWhenReady ?: true
        subtitleTracks.load(videoId, StreamProcessor.processCaptions(subtitleTracks.captions + caption), acceptsEmbedded = true)
        subtitleTracks.select(caption.url)
        publishSubtitles()
        return loadMediaInternal(
            videoStream = null,
            audioStream = null,
            localFilePath = path,
            preservePosition = position,
            playWhenReady = playWhenReady,
        )
    }

    // ===== Stream Management =====

    suspend fun setStreams(
        videoId: String,
        videoStream: VideoStream?,
        audioStream: AudioStream?,
        videoStreams: List<VideoStream>,
        audioStreams: List<AudioStream>,
        subtitles: List<ResolvedCaption>,
        durationSeconds: Long = -1,
        dashManifestUrl: String? = null,
        localFilePath: String? = null,
        hlsUrl: String? = null,
        streamType: StreamType? = null,
        startPosition: Long = 0L,
        sabrInfo: SabrStreamInfo? = null,
        itVideoFormats: List<io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse.StreamingData.Format> = emptyList(),
        itAudioFormats: List<io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse.StreamingData.Format> = emptyList(),
        preferredVideoCodec: String = "auto",
        keepAudioOnly: Boolean = false,
        preferSabr: Boolean = false,
        preferredLiveQualityHeight: Int = 0,
        liveLatencyClass: String? = null,
        perVideoLoudnessGainDb: Float? = null,
    ) {
        if (!isOnMainThread()) {
            autoNextLog("setStreams switching to main id=$videoId from=${Thread.currentThread().name}")
            withContext(Dispatchers.Main) {
                setStreams(
                    videoId = videoId,
                    videoStream = videoStream,
                    audioStream = audioStream,
                    videoStreams = videoStreams,
                    audioStreams = audioStreams,
                    subtitles = subtitles,
                    durationSeconds = durationSeconds,
                    dashManifestUrl = dashManifestUrl,
                    localFilePath = localFilePath,
                    hlsUrl = hlsUrl,
                    streamType = streamType,
                    startPosition = startPosition,
                    sabrInfo = sabrInfo,
                    itVideoFormats = itVideoFormats,
                    itAudioFormats = itAudioFormats,
                    preferredVideoCodec = preferredVideoCodec,
                    keepAudioOnly = keepAudioOnly,
                    preferSabr = preferSabr,
                    preferredLiveQualityHeight = preferredLiveQualityHeight,
                    liveLatencyClass = liveLatencyClass,
                    perVideoLoudnessGainDb = perVideoLoudnessGainDb,
                )
            }
            return
        }
        // Cold start builds the player asynchronously, so a video opened before that lands must
        // finish initialization here rather than have its streams silently dropped.
        if (player == null) appContext?.let { initialize(it) }
        Log.d(
            TAG,
            "setStreams(id=$videoId, " +
                "videoHeight=${videoStream?.let(VideoCodecUtils::qualityHeightFromStream)}, " +
                "sabr=${sabrInfo != null}, preferSabr=$preferSabr, " +
                "itVideo=${itVideoFormats.size}, itAudio=${itAudioFormats.size}, " +
                "keepAudioOnly=$keepAudioOnly)",
        )
        resetPlaybackStateForNewVideo(videoId)
        preferredVideoCodecKey = preferredVideoCodec
        currentLocalFilePath = localFilePath
        if (localFilePath != null) configureTrackSelectorForLocalFile()
        currentSabrInfo = sabrInfo
        sabrPreferred = preferSabr
        innerTubeVideoFormats = itVideoFormats
        innerTubeAudioFormats = itAudioFormats
        audioOnlyMode.applyStreams(keepAudioOnly)
        setVideoTracksDisabled(keepAudioOnly)

        // Reset and load SponsorBlock
        sponsorBlockHandler?.reset()
        sponsorBlockHandler?.loadSegments(videoId)

        this.currentDurationSeconds = durationSeconds
        this.currentDashManifestUrl = dashManifestUrl
        val useLiveManifest =
            streamType == StreamType.LIVE_STREAM ||
                streamType == StreamType.POST_LIVE_STREAM
        this.currentHlsUrl = hlsUrl.takeIf { useLiveManifest }
        val liveDurationMs =
            if (!currentHlsUrl.isNullOrEmpty() && durationSeconds > 0) {
                durationSeconds * 1000L
            } else {
                0L
            }
        val isLiveStream =
            useLiveManifest &&
                (!currentHlsUrl.isNullOrEmpty() || !currentDashManifestUrl.isNullOrEmpty())
        liveQualityPick = LiveQualitySelection.retainedPick(videoId, liveQualityPick)
        pendingLiveQualityHeight =
            if (isLiveStream) LiveQualitySelection.targetHeight(videoId, liveQualityPick, preferredLiveQualityHeight) else 0
        if (isLiveStream) applyLiveCodecPreference()
        updateLivePlaybackMode(isLive = isLiveStream, forceLiveSpeedReset = true)
        currentLiveLatencyClass = liveLatencyClass
        pendingInitialLiveEdgeSeek = streamType == StreamType.LIVE_STREAM
        currentVideoId = videoId

        // Process streams using StreamProcessor
        availableVideoStreams = StreamProcessor.processVideoStreams(videoStreams)
        availableAudioStreams = StreamProcessor.processAudioStreams(audioStreams)
        subtitleTracks.load(videoId, StreamProcessor.processCaptions(subtitles), acceptsEmbedded = localFilePath != null)
        if (audioStream == null && availableAudioStreams.isEmpty()) {
            Log.w(TAG, "setStreams: no separate audio stream for $videoId; attempting video-only/muxed playback")
        }

        // Ensure playback tracker is running
        startPlaybackTracker()

        // Update quality manager with available streams
        qualityManager?.setAvailableStreams(availableVideoStreams)
        qualityManager?.preferredCodecKey = preferredVideoCodec
        // A switch before the load lands takes the reload path: nothing is multi-rung yet.
        qualityManager?.isMultiRungDashSource = false

        // Quality selection: a standing viewer-tapped manual request wins over the
        // preference, clamped to what this video offers; the request itself is kept
        // for the next video. Otherwise the preference stream, else Auto.
        val requestedStream =
            if (!isLiveStream && localFilePath == null) {
                qualityManager?.resolveRequestedManualStream()
            } else {
                null
            }
        if (requestedStream != null) {
            currentVideoStream = requestedStream
            qualityManager?.setCurrentStream(currentVideoStream)
            qualityManager?.setManualMode(VideoCodecUtils.qualityHeightFromStream(requestedStream))
        } else if (videoStream != null) {
            currentVideoStream = videoStream
            qualityManager?.setCurrentStream(currentVideoStream)
            qualityManager?.setManualMode(VideoCodecUtils.qualityHeightFromStream(videoStream))
        } else {
            val smartStream = qualityManager?.selectSmartInitialQuality()
            currentVideoStream = smartStream ?: availableVideoStreams.firstOrNull()
            qualityManager?.setCurrentStream(currentVideoStream)
        }
        currentAudioStream = audioStream

        val isAutoMode = requestedStream == null && videoStream == null

        // Update state with available options
        _playerState.value =
            _playerState.value.copy(
                currentVideoId = videoId,
                sourceVideoAspectRatio = resolveSourceVideoAspectRatio(),
                effectiveQuality =
                    currentVideoStream
                        ?.let(VideoCodecUtils::qualityHeightFromStream)
                        ?.let(QualityManager::normalizeQualityHeight)
                        ?: 0,
                availableQualities = buildAvailableQualityOptions(),
                availableAudioTracks = StreamProcessor.toAudioTrackOptions(availableAudioStreams),
                availableSubtitles = subtitleTracks.options,
                selectedSubtitleUrl = subtitleTracks.selected?.url,
                currentQuality =
                    if (isAutoMode) {
                        0
                    } else {
                        currentVideoStream
                            ?.let(VideoCodecUtils::qualityHeightFromStream)
                            ?.let(QualityManager::normalizeQualityHeight)
                            ?: 0
                    },
                currentQualityKey = if (isAutoMode) null else currentVideoStream?.getContent()?.takeIf { it.isNotBlank() },
                currentAudioTrack = StreamProcessor.indexOfAudioTrack(availableAudioStreams, currentAudioStream),
                isLive = currentIsLiveStream,
                isAtLiveEdge = false,
                liveDurationMs = liveDurationMs,
            )

        val resumePos = startPosition.takeIf { it > 0L }
        // Start-low: Media3 picks the ladder's initial rung from the live bandwidth estimate,
        // which a burst phase inflates far above the sustained link, so cap the rendered rung
        // at the capped pick before the media loads. Pinned and live loads skip it.
        if (isAutoMode && !isLiveStream) {
            qualityManager?.applyStartLowConstraint(currentVideoStream)
        }
        // A pinned load plays the ladder too: pin the rendered rung before the media loads,
        // or Media3's burst-inflated estimate starts it at the top rung instead of the pin.
        if (!isAutoMode && !isLiveStream && localFilePath == null) {
            qualityManager?.applyPinConstraint()
        }
        // The per-video loudness attenuation goes on before the media loads, so the first
        // frame already plays at the normalised level.
        audioFeaturesManager?.setPerVideoLoudnessGainDb(perVideoLoudnessGainDb)
        when {
            localFilePath != null -> loadMediaInternal(null, audioStream, localFilePath = localFilePath, preservePosition = resumePos)
            currentVideoStream != null -> loadMediaInternal(currentVideoStream, currentAudioStream, preservePosition = resumePos)
            else -> loadMediaInternal(null, currentAudioStream ?: audioStream, preservePosition = resumePos)
        }
    }

    /**
     * The video the viewer opened paused. It waits for [play] however often its media is reloaded
     * (stream expiry, a quality or audio-track change) and stops applying once another video loads.
     */
    private var startPausedVideoId: String? = null

    /** Opens [videoId] paused, or clears that when null. */
    fun armStartPaused(videoId: String?) {
        startPausedVideoId = videoId
    }

    fun isStartPausedArmed(videoId: String?): Boolean = videoId != null && videoId == startPausedVideoId

    /**
     * The one recovery-budget reset every new-video path goes through, gapless promotion
     * included. A different video starts with a full ladder, no abandonment latch, a fresh
     * decoder policy, and no cleared-media snapshot from its predecessor; the same video
     * prepared again (a quality switch, a denied-stream reload) keeps its denial budget, so
     * a reload loop stays bounded.
     */
    private fun resetRecoveryBudgets(
        videoId: String,
        previousVideoId: String?,
    ) {
        recoveryBudget.reset()
        smoothPlaybackTicks = 0
        decoderShedRetryUsed = false
        lastLiveEdgeRecoveryMs = 0L
        errorHandler?.resetForNewVideo()
        clearedMediaRecoveryState.clear()
        // A reload queued for the previous selection must never clear this one.
        reloadGeneration.invalidate()
        pendingReloadJob?.cancel()
        pendingReloadJob = null
        if (previousVideoId != videoId) {
            denialReloads.onNewVideo(videoId)
        }
    }

    private fun resetPlaybackStateForNewVideo(videoId: String) {
        val previousVideoId = currentVideoId
        if (startPausedVideoId != videoId) startPausedVideoId = null
        clearAutoplayCountdownInternal()
        // Every video that starts counts as played, so the next advance never brings it back.
        if (playedVideoIds.size >= MAX_PLAYED_VIDEO_IDS) playedVideoIds.clear()
        playedVideoIds += videoId
        // Watching it clears its notification, wherever it was opened from — a video
        // opened from Home or Search is just as watched as one tapped from the inbox.
        appContext?.let { context ->
            scope.launch { runCatching { PlayerPreferences(context).markInboxRead(videoId) } }
        }
        currentVideoId = videoId
        liveQualityHeights = emptyList()
        liveIsPortrait = false
        pendingLiveQualityHeight = 0
        resetRecoveryBudgets(videoId, previousVideoId)
        qualityManager?.resetForNewVideo()
        playbackTracker?.reset()
        mediaLoader?.releaseSabr()
        currentSabrInfo = null
        sabrPreferred = false
        currentLocalFilePath = null
        innerTubeVideoFormats = emptyList()
        innerTubeAudioFormats = emptyList()
        currentVideoStream = null
        currentAudioStream = null
        currentDashManifestUrl = null
        currentHlsUrl = null
        subtitleTracks.load(videoId, emptyList(), acceptsEmbedded = false)
        resetSubtitleDelayFor(videoId)
        applySubtitleTrackSelection()
        pendingLiveDisplaySeekPositionMs = null
        pendingLiveDisplaySeekAtMs = 0L
        pendingInitialLiveEdgeSeek = false

        player?.stop()

        // The previous video's badge must not linger into the next one: its hide timer is
        // cancelled and the badge clears until the new video's own HDR track is known.
        hdrBadgeVisibility.onVideoChanged()

        _playerState.value =
            _playerState.value.copy(
                currentVideoId = videoId,
                isBuffering = true,
                error = null,
                hasEnded = false,
                isPrepared = false,
                recoveryAttempted = false,
                currentQuality = 0,
                currentQualityKey = null,
                hdrBadgeState = HdrBadgeState.NONE,
                sourceVideoAspectRatio = null,
                playWhenReady = player?.playWhenReady ?: true,
                isAtLiveEdge = false,
                liveDurationMs = 0L,
                availableSubtitles = emptyList(),
                selectedSubtitleUrl = null,
            )
    }

    private fun updateLivePlaybackMode(
        isLive: Boolean,
        forceLiveSpeedReset: Boolean = false,
    ) {
        player?.setSeekParameters(if (isLive) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC)

        if (isLive == currentIsLiveStream) {
            if (isLive && forceLiveSpeedReset) {
                setPlaybackSpeed(1.0f)
            }
            _playerState.value =
                _playerState.value.copy(
                    isLive = isLive,
                    liveDurationMs = if (isLive) _playerState.value.liveDurationMs else 0L,
                )
            return
        }

        if (isLive) {
            val currentSpeed = _playerState.value.playbackSpeed
            if (currentSpeed != 1.0f) {
                preLivePlaybackSpeed = currentSpeed
            }
            setPlaybackSpeed(1.0f)
        } else {
            preLivePlaybackSpeed?.let { speed ->
                if (speed != 1.0f) {
                    setPlaybackSpeed(speed)
                }
            }
            preLivePlaybackSpeed = null
        }

        currentIsLiveStream = isLive
        _playerState.value =
            _playerState.value.copy(
                isLive = isLive,
                isAtLiveEdge = false,
                liveDurationMs = if (isLive) _playerState.value.liveDurationMs else 0L,
            )
    }

    private fun loadMediaInternal(
        videoStream: VideoStream?,
        audioStream: AudioStream?,
        preservePosition: Long? = null,
        localFilePath: String? = null,
        audioOnly: Boolean = false,
        playWhenReady: Boolean = !isStartPausedArmed(currentVideoId),
    ): Boolean {
        val loaded =
            prepareMediaSource(
                videoStream = videoStream,
                audioStream = audioStream,
                preservePosition = preservePosition,
                localFilePath = localFilePath,
                audioOnly = audioOnly,
                playWhenReady = playWhenReady,
            )
        if (!loaded) {
            // Drop a previous video's item so a failed load doesn't leave the notification
            // advertising the video we just left, but keep this video's own item: it is the
            // only thing a prepare() retry or the wedge watchdog can still act on.
            val queuedVideoId = player?.currentMediaItem?.mediaId
            if (queuedVideoId != null && queuedVideoId != currentVideoId) {
                player?.clearMediaItems()
            }
            onLoadProducedNoMedia(preservePosition)
        }
        return loaded
    }

    private fun prepareMediaSource(
        videoStream: VideoStream?,
        audioStream: AudioStream?,
        preservePosition: Long?,
        localFilePath: String?,
        audioOnly: Boolean,
        playWhenReady: Boolean,
    ): Boolean {
        autoNextLog("loadMediaInternal audioOnly=$audioOnly preserve=$preservePosition local=${localFilePath != null}")
        // A warm from the previous video/switch must not compete with this load.
        qualityRungWarmer?.cancel()
        preload.clear()
        if (audioOnly || audioOnlyMode.isActive) {
            setVideoTracksDisabled(true)
        } else if (videoStream != null || localFilePath != null) {
            setVideoTracksDisabled(false)
        }

        val sessionMetadata = GlobalPlayerState.currentVideo.value?.toVideoSessionMetadata()

        if (localFilePath != null) {
            Log.d(TAG, "loadMediaInternal: Playing local file: $localFilePath")
            qualityManager?.isAdaptiveLadderActive = false
            return mediaLoader?.loadMedia(
                player = player,
                context = appContext,
                videoStream = videoStream,
                audioStream = audioStream ?: availableAudioStreams.firstOrNull(),
                availableVideoStreams = availableVideoStreams,
                currentVideoStream = currentVideoStream,
                dashManifestUrl = null,
                hlsUrl = null,
                isLiveStream = false,
                durationSeconds = currentDurationSeconds,
                currentDurationSeconds = currentDurationSeconds,
                preservePosition = preservePosition,
                localFilePath = localFilePath,
                audioOnly = false,
                playWhenReady = playWhenReady,
                captions = subtitleTracks.captions,
                mediaId = sessionMetadata?.mediaId.orEmpty(),
                mediaMetadata = sessionMetadata?.toMedia3Metadata() ?: MediaMetadata.EMPTY,
            ) ?: false
        }

        val audio = audioStream ?: availableAudioStreams.firstOrNull()
        val hasSabrSession = currentSabrInfo != null
        if (audioOnly && audio == null && !hasSabrSession) {
            Log.w(TAG, "loadMediaInternal: audio-only load requested without an audio stream")
            return false
        }
        val hasPlayableVideo =
            videoStream != null ||
                currentVideoStream != null ||
                availableVideoStreams.isNotEmpty() ||
                hasSabrSession ||
                !currentDashManifestUrl.isNullOrEmpty() ||
                !currentHlsUrl.isNullOrEmpty()
        if (audio == null && !hasPlayableVideo) {
            Log.w(TAG, "loadMediaInternal: no playable audio/video streams")
            return false
        }
        // A pinned load plays the ladder too, with the pin as a track-selector constraint —
        // so the ladder is built around the pin, not only around Auto's anchor.
        val ladder =
            if (audioOnly || currentIsLiveStream) {
                emptyList()
            } else {
                qualityManager?.pinnedLadder(videoStream ?: currentVideoStream).orEmpty()
            }
        val result =
            mediaLoader?.loadMedia(
                player = player,
                context = appContext,
                videoStream = videoStream,
                audioStream = audio,
                availableVideoStreams = availableVideoStreams,
                currentVideoStream = currentVideoStream,
                dashManifestUrl = currentDashManifestUrl,
                hlsUrl = currentHlsUrl,
                isLiveStream = currentIsLiveStream,
                durationSeconds = currentDurationSeconds,
                currentDurationSeconds = currentDurationSeconds,
                preservePosition = preservePosition,
                localFilePath = localFilePath,
                audioOnly = audioOnly,
                playWhenReady = playWhenReady,
                captions = subtitleTracks.captions,
                sabrInfo = currentSabrInfo,
                sabrVideoId = currentVideoId,
                sabrPreferred = sabrPreferred,
                innerTubeVideoFormats = innerTubeVideoFormats,
                innerTubeAudioFormats = innerTubeAudioFormats,
                mediaId = sessionMetadata?.mediaId.orEmpty(),
                mediaMetadata = sessionMetadata?.toMedia3Metadata() ?: MediaMetadata.EMPTY,
                adaptiveLadder = ladder,
                liveLatencyClass = currentLiveLatencyClass,
                availableAudioStreams = availableAudioStreams,
            ) ?: false
        qualityManager?.isAdaptiveLadderActive = result && mediaLoader?.lastSourceWasAdaptiveLadder == true
        if (qualityManager?.isAdaptiveLadderActive == true) {
            qualityManager?.logPlayStall(currentVideoId, videoStream ?: currentVideoStream, -1L)
        }
        qualityManager?.isMultiRungDashSource = result && mediaLoader?.lastSourceWasMultiRungDash == true
        // Snapshot the ladder this load actually carries, so a later quality tap is
        // judged against the loaded manifest, not a recomputed one.
        qualityManager?.setLoadedLadder(if (result) ladder else emptyList())
        // A reload rebuilt the ladder in a new family: re-apply the pin constraint to it.
        if (result) {
            qualityManager?.applyPinConstraint()
        }
        return result
    }

    private fun setVideoTracksDisabled(disabled: Boolean) {
        if (!audioOnlyMode.setTracksDisabled(disabled)) return
        autoNextLog("setVideoTracksDisabled disabled=$disabled")
        trackSelector?.let { selector ->
            selector.setParameters(
                selector
                    .buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
                    .build(),
            )
        }
        mediaLoader?.getActiveSabrOrchestrator()?.setAudioOnly(disabled)
    }

    private fun configureTrackSelectorForLocalFile() {
        trackSelector?.let { selector ->
            selector.setParameters(
                selector
                    .buildUponParameters()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    .setPreferredVideoMimeTypes(*emptyArray())
                    .clearVideoSizeConstraints()
                    .clearViewportSizeConstraints()
                    .build(),
            )
        }
    }

    /**
     * A downloaded file can carry several audio tracks (a multi-audio download), but the
     * stream-based audio menu is empty for a local file — so the options come from the
     * file's own audio track group instead, and switching selects inside that group.
     * Clearing the audio override above means every file starts on its default track.
     */
    private fun updateLocalAudioTracks(tracks: Tracks) {
        val group = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
        localAudioTrackGroup = group
        if (group == null || group.length == 0) {
            _playerState.value = _playerState.value.copy(availableAudioTracks = emptyList(), currentAudioTrack = 0)
            return
        }
        val options =
            (0 until group.length).map { index ->
                val format = group.getTrackFormat(index)
                val tag = format.language?.takeIf { it.isNotBlank() } ?: ""
                val display =
                    when {
                        tag.isBlank() || tag == "und" -> {
                            "Audio ${index + 1}"
                        }

                        else -> {
                            java.util.Locale
                                .forLanguageTag(tag)
                                .displayLanguage
                                .takeIf { it.isNotBlank() } ?: tag
                        }
                    }
                AudioTrackOption(
                    index = index,
                    label = display,
                    language = display,
                    bitrate = format.averageBitrate.coerceAtLeast(0).toLong(),
                )
            }
        val selected = (0 until group.length).firstOrNull { group.isTrackSelected(it) } ?: 0
        _playerState.value = _playerState.value.copy(availableAudioTracks = options, currentAudioTrack = selected)
    }

    // ===== Queue Management =====

    fun setQueue(
        videos: List<Video>,
        startIndex: Int,
        title: String? = null,
        shuffle: Boolean? = null,
    ) {
        if (!isOnMainThread()) {
            autoNextLog("setQueue posted to main size=${videos.size} start=$startIndex from=${Thread.currentThread().name}")
            mainHandler.post { setQueue(videos, startIndex, title, shuffle) }
            return
        }
        val startVideo = queue.setQueue(videos, startIndex, title, shuffle)
        autoNextLog("setQueue size=${videos.size} start=${queue.currentIndex} title=$title")

        updateQueueState()

        if (startVideo != null) {
            startPlaybackFromQueue(startVideo, loadStreamsInPlayer = false)
            preload.request("queue-set")
        }
    }

    fun playNext(loadStreamsInPlayer: Boolean = true): Boolean {
        val nextIndex =
            queue.nextIndex() ?: run {
                autoNextLog("playNext queue unavailable")
                return false
            }
        if (nextIndex == queue.currentIndex) {
            replay()
            return true
        }
        val nextVideo = queue.videoAt(nextIndex) ?: return false
        if (advanceToPreloadedItem(nextVideo.id)) {
            autoNextLog("playNext using preloaded window next=${nextVideo.id}")
            return true
        }
        autoNextLog("playNext queue loadStreams=$loadStreamsInPlayer")
        queue.moveTo(nextIndex)
        startPlaybackFromQueue(nextVideo, loadStreamsInPlayer)
        updateQueueState()
        return true
    }

    fun playPrevious(loadStreamsInPlayer: Boolean = true): Boolean {
        val previousVideo = queue.movePrevious() ?: return false
        startPlaybackFromQueue(previousVideo, loadStreamsInPlayer)
        updateQueueState()
        return true
    }

    fun hasNext(): Boolean = queue.hasNext

    /**
     * The playing video's streams were refused and could not be swapped in place. The player owns
     * the reload, so it runs whether or not a screen is attached (#921).
     */
    private fun onStreamsDenied() = denialReloads.onStreamsDenied()

    /** Plays [videoId]'s download, when it has one, instead of fetching the refused streams again. */
    private suspend fun playDownloadAfterDenial(
        videoId: String,
        startPositionMs: Long,
    ): Boolean {
        val path = localCopySource?.localCopyPath(videoId) ?: return false
        val local = localCaptionSource?.captionsFor(videoId, path)
        // The lookups above suspend; stop/release meanwhile must win.
        if (currentVideoId != videoId || player == null) return false
        val resume = player?.playWhenReady ?: true
        playLocalFile(
            videoId = videoId,
            filePath = path,
            preservePosition = startPositionMs,
            subtitles = local?.captions.orEmpty(),
        )
        local?.offsetMs?.takeIf { it != 0L }?.let(::setSubtitleOffset)
        if (audioOnlyMode.isActive) {
            audioOnlyMode.applyStreams(true)
            setVideoTracksDisabled(true)
        }
        if (resume) resumePlaybackInternal()
        return true
    }

    private fun abandonDeniedVideo(videoId: String) {
        if (currentVideoId != videoId || player == null) return
        appContext?.let { context -> scope.launch(Dispatchers.IO) { PlayerPreferences(context).markVideoUnplayable(videoId) } }
        if (skipAbandonedVideo()) return
        player?.stop()
        player?.clearMediaItems()
        scope.launch { _playbackAbandonedEvent.emit(Unit) }
    }

    /** A user asked for playback (play, retry): every recovery budget starts over. */
    fun resetStreamRecovery() {
        denialReloads.onPlaybackRequested()
        recoveryBudget.reset()
        smoothPlaybackTicks = 0
        decoderShedRetryUsed = false
        errorHandler?.resetForNewVideo()
    }

    fun onStreamLoadStarted(videoId: String) = denialReloads.onLoadStarted(videoId)

    /** True while [videoId]'s refused streams are being reloaded; nothing else should prepare it meanwhile. */
    fun isRecoveringStreams(videoId: String?): Boolean = denialReloads.isReloading(videoId)

    /**
     * Moves a queue past a video whose streams could not be recovered, instead of stopping the
     * whole playlist on it. False when there is nothing to move to or too many failed in a row.
     */
    fun skipAbandonedVideo(): Boolean {
        if (!abandonedSkips.trySkip(hasNext())) return false
        PlayerDiagnostics.logWarning(TAG, "Streams for $currentVideoId could not be recovered; moving to the next video in the queue")
        val abandonedVideoId = currentVideoId
        // Posted so the failing load has unwound before the next one starts; dropped
        // if teardown or a new selection replaced the abandoned video meanwhile.
        mainHandler.post {
            if (player != null && currentVideoId == abandonedVideoId) {
                playNext(loadStreamsInPlayer = true)
            }
        }
        return true
    }

    fun hasPrevious(): Boolean = queue.hasPrevious || (player?.currentPosition ?: 0) > 3000

    /** True when the queue advanced to [videoId]; such items start from the beginning instead of resuming. */
    fun isReachedByQueueAdvance(videoId: String): Boolean = queue.isReachedByAdvance(videoId)

    /**
     * Insert [video] immediately after the current position (Play Next).
     * If no queue is active but a video is currently playing, silently build a
     * [currentVideo, video] queue starting at index 0 — no playback interruption.
     * If nothing is playing at all, start the video immediately.
     */
    fun addVideoToQueueNext(video: Video) {
        if (!isOnMainThread()) {
            autoNextLog("addVideoToQueueNext posted to main video=${video.id} from=${Thread.currentThread().name}")
            mainHandler.post { addVideoToQueueNext(video) }
            return
        }
        autoNextLog("addVideoToQueueNext ${video.id}")
        when (queue.addNext(video, GlobalPlayerState.currentVideo.value)) {
            QueueAddOutcome.NoActiveQueue -> setQueue(listOf(video), 0)
            QueueAddOutcome.QueueCreated -> onQueueMutated("queue-created-play-next")
            QueueAddOutcome.Inserted -> onQueueMutated("queue-play-next")
        }
    }

    /**
     * Append [video] to the end of the current queue.
     * If no queue is active but a video is currently playing, silently build a
     * [currentVideo, video] queue starting at index 0 — no playback interruption.
     * If nothing is playing at all, start the video immediately.
     */
    fun addVideoToQueue(video: Video) {
        if (!isOnMainThread()) {
            autoNextLog("addVideoToQueue posted to main video=${video.id} from=${Thread.currentThread().name}")
            mainHandler.post { addVideoToQueue(video) }
            return
        }
        autoNextLog("addVideoToQueue ${video.id}")
        when (queue.append(video, GlobalPlayerState.currentVideo.value)) {
            QueueAddOutcome.NoActiveQueue -> setQueue(listOf(video), 0)
            QueueAddOutcome.QueueCreated -> onQueueMutated("queue-created-add")
            QueueAddOutcome.Inserted -> onQueueMutated("queue-add")
        }
    }

    fun playVideoAtIndex(
        index: Int,
        loadStreamsInPlayer: Boolean = true,
    ) {
        if (index == queue.currentIndex) return
        val video = queue.moveTo(index) ?: return
        startPlaybackFromQueue(video, loadStreamsInPlayer)
        updateQueueState()
    }

    /** @return what an undo needs to put the video back; null when nothing was removed or the call was posted. */
    fun removeVideoAtIndex(index: Int): RemovedQueueEntry? {
        if (!isOnMainThread()) {
            mainHandler.post { removeVideoAtIndex(index) }
            return null
        }
        val removed = queue.removeAt(index) ?: return null

        preload.clear()
        onQueueMutated("queue-remove")
        return removed
    }

    fun restoreRemovedVideo(entry: RemovedQueueEntry) {
        if (!isOnMainThread()) {
            mainHandler.post { restoreRemovedVideo(entry) }
            return
        }
        if (!queue.restore(entry)) return

        preload.clear()
        onQueueMutated("queue-restore")
    }

    fun moveVideoAtIndex(
        fromIndex: Int,
        toIndex: Int,
    ) {
        if (!isOnMainThread()) {
            mainHandler.post { moveVideoAtIndex(fromIndex, toIndex) }
            return
        }
        if (!queue.move(fromIndex, toIndex)) return

        preload.clear()
        onQueueMutated("queue-move")
    }

    private fun onQueueMutated(reason: String) {
        updateQueueState()
        preload.request(reason)
    }

    private fun startPlaybackFromQueue(
        video: Video,
        loadStreamsInPlayer: Boolean,
    ) {
        // Reset player state for new video
        resetPlaybackStateForNewVideo(video.id)

        _playerState.value =
            _playerState.value.copy(
                currentVideoId = video.id,
                isPlaying = true,
                playWhenReady = true,
                isBuffering = true,
            )

        GlobalPlayerState.setCurrentVideo(video)
        startBackgroundService(
            videoId = video.id,
            title = video.title,
            channel = video.channelName,
            thumbnail = video.thumbnailUrl,
        )
        if (loadStreamsInPlayer) {
            playVideoFromServiceLayer(video, reason = "queue-advance")
        }
    }

    private fun updateQueueState() {
        _playerState.value =
            _playerState.value.copy(
                hasNext = hasNext(),
                hasPrevious = hasPrevious(),
                queueTitle = queue.title,
                queueSize = queue.size,
                isQueueLooping = queue.loopEnabled,
                isQueueShuffled = queue.shuffleEnabled,
            )
    }

    fun toggleQueueLoop(enabled: Boolean) {
        if (!isOnMainThread()) {
            mainHandler.post { toggleQueueLoop(enabled) }
            return
        }
        queue.setLoopEnabled(enabled)
        preload.clear()
        onQueueMutated("queue-loop-toggle")
    }

    fun toggleQueueShuffle(enabled: Boolean) {
        if (!isOnMainThread()) {
            mainHandler.post { toggleQueueShuffle(enabled) }
            return
        }
        if (!queue.setShuffleEnabled(enabled)) return

        preload.clear()
        onQueueMutated("queue-shuffle-toggle")
    }

    fun setAutoplayCandidates(
        sourceVideoId: String,
        videos: List<Video>,
        enabled: Boolean = autoplayEnabled,
    ) {
        if (!isOnMainThread()) {
            autoNextLog("setAutoplayCandidates posted to main source=$sourceVideoId from=${Thread.currentThread().name}")
            mainHandler.post { setAutoplayCandidates(sourceVideoId, videos, enabled) }
            return
        }
        val previousAutoplayHeadId = autoplayCandidates.firstOrNull()?.id
        val previousAutoplaySourceId = autoplaySourceVideoId
        val previousAutoplayEnabled = autoplayEnabled
        autoplayEnabled = enabled
        autoplaySourceVideoId = sourceVideoId
        val existingRelatedCandidates =
            relatedCandidatesSnapshot
                .takeIf { it.sourceVideoId == sourceVideoId }
                ?.videos
                .orEmpty()
        val relatedCandidates =
            PlayerRelatedVideosPolicy.select(
                videoId = sourceVideoId,
                primary = videos,
                fallback = emptyList(),
                current = existingRelatedCandidates,
                aiFilterEnabled = aiFilterEnabled,
            )
        relatedCandidatesSnapshot = RelatedCandidatesSnapshot(sourceVideoId, relatedCandidates)
        autoplayCandidates = relatedCandidates.filter { !it.isLive && !it.isUpcoming && it.id !in playedVideoIds }
        Log.d(TAG, "Autoplay candidates for $sourceVideoId: ${autoplayCandidates.size}, enabled=$enabled")
        autoNextLog("setAutoplayCandidates source=$sourceVideoId input=${videos.size} filtered=${autoplayCandidates.size} enabled=$enabled")
        // A continuation page appending behind the same autoplay head must not cancel
        // and re-resolve the preload while the viewer browses Up Next.
        val autoplayHeadChanged =
            previousAutoplaySourceId != sourceVideoId ||
                previousAutoplayHeadId != autoplayCandidates.firstOrNull()?.id ||
                previousAutoplayEnabled != enabled
        if (sourceVideoId == currentVideoId && autoplayHeadChanged) {
            preload.request("autoplay-candidates")
        }
    }

    private fun hasNextForSession(): Boolean = hasNext() || (autoplayEnabled && autoplayCandidates.isNotEmpty())

    internal fun skipToNextFromSession(): Boolean {
        val expectedVideoId = nextSessionVideo()?.id
        autoNextLog("skipToNextFromSession expected=$expectedVideoId")
        if (expectedVideoId != null && advanceToPreloadedItem(expectedVideoId)) {
            autoNextLog("skipToNextFromSession using preloaded window")
            return true
        }
        return playNext(loadStreamsInPlayer = true) || playNextAutoplayCandidate()
    }

    private fun advanceToPreloadedItem(expectedVideoId: String): Boolean {
        val preloaded = preload.preloaded ?: return false
        if (preloaded.data.enrichedVideo.id != expectedVideoId) return false
        val p = player ?: return false
        if (p.currentMediaItemIndex >= p.mediaItemCount - 1) return false

        acquireAdvanceWakeLock()
        p.seekToNextMediaItem()
        p.playWhenReady = true
        p.play()
        return true
    }

    private fun playNextAutoplayCandidate(): Boolean {
        if (!autoplayEnabled || autoplayJob?.isActive == true || _playerState.value.isLooping) {
            autoNextLog("playNextAutoplayCandidate blocked")
            return false
        }
        return playNextCandidate(reason = "related-autoplay")
    }

    /** Manual next at the end of the queue: the next related video this session has not played yet. This is the viewer's explicit tap, so it does not wait on the autoplay switch. */
    internal fun playNextUnplayedCandidate(): Boolean {
        if (autoplayJob?.isActive == true || _playerState.value.isLooping) return false
        return playNextCandidate(reason = "manual-next")
    }

    private fun playNextCandidate(reason: String): Boolean {
        // firstOrNull() is null once the list runs out, and `null in playedVideoIds`
        // throws: the set is ConcurrentHashMap-backed and rejects null keys. An
        // empty list must end the advance, not crash it (2026-11-10 crash report).
        while (true) {
            val first = autoplayCandidates.firstOrNull() ?: break
            if (first.id !in playedVideoIds) break
            autoplayCandidates = autoplayCandidates.drop(1)
        }
        val nextVideo =
            autoplayCandidates.firstOrNull() ?: run {
                autoNextLog("playNextCandidate no candidate")
                return false
            }

        autoNextLog("playNextCandidate starting ${nextVideo.id}")
        autoplayCandidates = autoplayCandidates.drop(1)
        playVideoFromServiceLayer(nextVideo, reason = reason)
        return true
    }

    // ===== Autoplay countdown (delay before switching to the next video) =====

    internal fun nextSessionVideo(): Video? =
        when {
            hasNext() -> if (queueAutoplayEnabled) queue.nextVideo() else null
            autoplayEnabled -> autoplayCandidates.firstOrNull()
            else -> null
        }

    private fun emitPlaybackCompletion() {
        val videoId = currentVideoId ?: return
        val exoPlayer = player ?: return
        val durationMs = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: return
        // A refocus glitch can report ENDED near the start; only a position at the end counts.
        if (!PlaybackResumePolicy.shouldRestartCompletedPlayback(exoPlayer.currentPosition, durationMs)) return
        _playbackCompletedEvent.tryEmit(PlaybackCompletion(videoId, durationMs))
    }

    private fun maybeStartAutoplayCountdownOrAdvance() {
        val delaySeconds = autoplayCountdownSeconds
        val nextVideo = nextSessionVideo()
        if (delaySeconds > 0 && nextVideo != null) {
            startAutoplayCountdown(delaySeconds, nextVideo)
        } else {
            performAutoAdvance()
        }
    }

    private fun performAutoAdvance() {
        if (hasNext()) {
            // Queue autoplay can be disabled independently; manual next still works.
            if (!queueAutoplayEnabled) {
                autoNextLog("auto-advance queue disabled")
                return
            }
            autoNextLog("auto-advance queue playNext")
            _queueAutoAdvanceEvent.tryEmit(Unit)
            playNext(loadStreamsInPlayer = true)
        } else {
            autoNextLog("auto-advance related-autoplay")
            playNextAutoplayCandidate()
        }
    }

    private fun startAutoplayCountdown(
        totalSeconds: Int,
        nextVideo: Video,
    ) {
        autoplayCountdownController.start(totalSeconds, nextVideo)
    }

    fun skipAutoplayCountdown() {
        if (!autoplayCountdownController.stop()) return
        autoNextLog("autoplay countdown skipped -> advance now")
        performAutoAdvance()
    }

    fun cancelAutoplayCountdown() {
        if (!autoplayCountdownController.stop()) return
        releaseAdvanceWakeLock()
        autoNextLog("autoplay countdown cancelled")
    }

    /** Comments hold the countdown until they close; the overlay stays up with its remaining time. */
    fun setAutoplayHold(hold: Boolean) {
        autoplayCountdownController.setHold(hold)
    }

    fun restartFromAutoplayCountdown() {
        autoplayCountdownController.stop()
        releaseAdvanceWakeLock()
        player?.seekTo(0)
        player?.play()
        autoNextLog("autoplay countdown -> restart current")
    }

    private fun clearAutoplayCountdownInternal() {
        autoplayCountdownController.stop()
    }

    private fun playVideoFromServiceLayer(
        video: Video,
        reason: String,
    ) {
        val context = appContext ?: return
        val resumeInAudioOnly = audioOnlyMode.isActive
        acquireAdvanceWakeLock()
        preload.clear()
        autoNextLog("playVideoFromServiceLayer start video=${video.id} reason=$reason resumeAudioOnly=$resumeInAudioOnly")
        denialReloads.onLoadStarted(video.id)
        val loadGeneration = autoplayGeneration.next()
        autoplayJob?.cancel()
        val loadJob =
            scope.launch {
                Log.d(TAG, "Service-layer playback start: ${video.id} ($reason)")
                try {
                    initialize(context)
                    GlobalPlayerState.setCurrentVideo(video)
                    startBackgroundService(
                        videoId = video.id,
                        title = video.title,
                        channel = video.channelName,
                        thumbnail = video.thumbnailUrl,
                    )
                    _playerState.value =
                        _playerState.value.copy(
                            currentVideoId = video.id,
                            isBuffering = true,
                            isPlaying = false,
                            playWhenReady = true,
                            isPrepared = false,
                            hasEnded = false,
                            error = null,
                        )

                    val localCopyPath = localCopySource?.localCopyPath(video.id)
                    if (localCopyPath != null) {
                        if (shouldAbortServicePlaybackLoad(video.id, reason, loadGeneration, checkpoint = "local-copy")) {
                            return@launch
                        }
                        setAutoplayCandidates(sourceVideoId = video.id, videos = emptyList(), enabled = autoplayEnabled)
                        val local = localCaptionSource?.captionsFor(video.id, localCopyPath)
                        if (shouldAbortServicePlaybackLoad(video.id, reason, loadGeneration, checkpoint = "local-captions")) {
                            return@launch
                        }
                        playLocalFile(
                            videoId = video.id,
                            filePath = localCopyPath,
                            savedSegments = null,
                            preservePosition = null,
                            subtitles = local?.captions.orEmpty(),
                        )
                        local?.offsetMs?.takeIf { it != 0L }?.let(::setSubtitleOffset)
                        if (resumeInAudioOnly) {
                            audioOnlyMode.applyStreams(true)
                            setVideoTracksDisabled(true)
                        }
                        resumePlaybackInternal()
                        autoNextLog("playVideoFromServiceLayer played download video=${video.id} reason=$reason")
                        return@launch
                    }

                    val extractionDeferred =
                        async(Dispatchers.IO) {
                            try {
                                withTimeoutOrNull(25000L) {
                                    io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
                                        .extract(video.id)
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        }

                    val extraction =
                        extractionDeferred.await() ?: run {
                            autoNextLog("playVideoFromServiceLayer extraction failed video=${video.id}")
                            if (io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
                                    .isGone(video.id) && hasNext()
                            ) {
                                // Posted so this job has finished and cleared itself before the next one starts.
                                mainHandler.post { playNext(loadStreamsInPlayer = true) }
                                return@launch
                            }
                            _playerState.value =
                                _playerState.value.copy(
                                    isBuffering = false,
                                    error =
                                        appContext
                                            ?.getString(
                                                io.github.shivytyahoo.glidetube.R.string.error_unable_to_load_next_video,
                                            ).orEmpty(),
                                )
                            releaseAdvanceWakeLock()
                            return@launch
                        }
                    if (shouldAbortServicePlaybackLoad(video.id, reason, loadGeneration, checkpoint = "streams-resolved")) {
                        return@launch
                    }
                    val enrichedVideo = InnerTubeVideoMapper.videoFromResult(video.id, extraction, fallback = video)
                    GlobalPlayerState.setCurrentVideo(enrichedVideo)
                    startBackgroundService(
                        videoId = enrichedVideo.id,
                        title = enrichedVideo.title,
                        channel = enrichedVideo.channelName,
                        thumbnail = enrichedVideo.thumbnailUrl,
                    )
                    setAutoplayCandidates(
                        sourceVideoId = enrichedVideo.id,
                        videos = visibleRelatedCandidates(enrichedVideo.id),
                        enabled = autoplayEnabled,
                    )

                    val committed =
                        prepareExtractedStreams(
                            videoId = enrichedVideo.id,
                            extraction = extraction,
                            startPositionMs = 0L,
                            keepAudioOnly = resumeInAudioOnly,
                            beforeCommit = {
                                !shouldAbortServicePlaybackLoad(
                                    video.id,
                                    reason,
                                    loadGeneration,
                                    checkpoint = "before-commit",
                                )
                            },
                        )
                    if (!committed) return@launch
                    resumePlaybackInternal()
                    autoNextLog("playVideoFromServiceLayer loaded video=${video.id} reason=$reason")
                } catch (e: CancellationException) {
                    Log.d(TAG, "Service-layer playback cancelled for ${video.id} ($reason)")
                    autoNextLog("playVideoFromServiceLayer cancelled video=${video.id} reason=$reason")
                    releaseAdvanceWakeLock()
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Service-layer playback failed for ${video.id}", e)
                    autoNextLog(
                        "playVideoFromServiceLayer failed video=${video.id} reason=$reason " +
                            "error=${e.javaClass.simpleName}:${e.message}",
                    )
                    _playerState.value =
                        _playerState.value.copy(
                            isBuffering = false,
                            error =
                                e.message
                                    ?: appContext
                                        ?.getString(
                                            io.github.shivytyahoo.glidetube.R.string.error_unable_to_load_next_video,
                                        ).orEmpty(),
                        )
                    releaseAdvanceWakeLock()
                } finally {
                    // Only the load that still owns the slot may clear it; a superseded load
                    // finishing late must not mark its replacement as done.
                    if (autoplayGeneration.isCurrent(loadGeneration)) {
                        autoplayJob = null
                    }
                }
            }
        autoplayJob = loadJob
    }

    /**
     * Turns an extraction into the viewer's preferred streams and prepares them at [startPositionMs].
     * Shared by background advances and denied-stream reloads, so both pick streams the same way.
     * False when [beforeCommit] declines, or there is no context to read preferences from.
     */
    private suspend fun prepareExtractedStreams(
        videoId: String,
        extraction: InnerTubeVideoStreamExtractor.VideoExtractionResult,
        startPositionMs: Long,
        keepAudioOnly: Boolean,
        beforeCommit: () -> Boolean = { true },
    ): Boolean {
        val context = appContext ?: return false
        val prefs = PlayerPreferences(context)
        val preferredQuality =
            if (NetworkState.isOnUnmeteredNetwork(context)) {
                prefs.defaultQualityWifi.first()
            } else {
                prefs.defaultQualityCellular.first()
            }
        val preferredAudioLanguage = prefs.preferredAudioLanguage.first()
        val preferredSubtitleLanguage = prefs.preferredSubtitleLanguage.first()
        val preferredCodecKey = prefs.videoCodecPriority.first()
        val mergedVideoStreams =
            io.github.shivytyahoo.glidetube.player.stream.InnerTubeStreamBridge
                .convertVideoFormats(extraction.videoFormats)
        val mergedAudioStreams =
            io.github.shivytyahoo.glidetube.player.stream.InnerTubeStreamBridge
                .convertAudioFormats(extraction.audioFormats)
        Log.d(
            TAG,
            "Extracted streams for $videoId: ${mergedVideoStreams.size} video, " +
                "${mergedAudioStreams.size} audio (client=${extraction.usedClient.clientName})",
        )

        val selected =
            ServicePlaybackStreamSelector.selectStreams(
                videoCandidates = mergedVideoStreams,
                audioCandidatesAll = mergedAudioStreams,
                preferredQuality = preferredQuality,
                preferredAudioLanguage = preferredAudioLanguage,
                preferredCodecKey = preferredCodecKey,
            )
        if (!beforeCommit()) return false
        setStreams(
            videoId = videoId,
            videoStream = selected.first,
            audioStream = selected.second,
            videoStreams = mergedVideoStreams,
            audioStreams = mergedAudioStreams,
            subtitles =
                CaptionTrackResolver
                    .resolve(
                        extraction.playerResponse,
                        translateTo = preferredSubtitleLanguage,
                    ),
            durationSeconds = InnerTubeVideoMapper.durationSeconds(extraction),
            // The player response's own DASH manifest, as the preload path already passes
            // it: the main VOD path used to hand the resolver only the live manifest URL
            // (null for VOD), so every normal video fell back to the generated ladder and
            // Media3 never saw YouTube's own multi-family manifest.
            dashManifestUrl = extraction.dashManifestUrl ?: extraction.liveDashUrl,
            hlsUrl = extraction.liveHlsUrl,
            streamType = InnerTubeVideoMapper.streamType(extraction),
            startPosition = startPositionMs,
            sabrInfo = extraction.sabrInfo,
            itVideoFormats = extraction.videoFormats,
            itAudioFormats = extraction.audioFormats,
            preferredVideoCodec = preferredCodecKey,
            keepAudioOnly = keepAudioOnly,
            liveLatencyClass =
                extraction.playerResponse.playabilityStatus.liveStreamability
                    ?.liveStreamabilityRenderer
                    ?.latencyClass,
            perVideoLoudnessGainDb =
                MusicPlayerUtils.loudnessGainDb(
                    extraction.playerResponse.playerConfig?.audioConfig,
                    extraction.audioFormats.firstOrNull()?.loudnessDb,
                    extraction.audioFormats.firstOrNull()?.trackAbsoluteLoudnessLkfs,
                ),
        )
        return true
    }

    fun relatedCandidatesFor(videoId: String): List<Video> =
        relatedCandidatesSnapshot.takeIf { it.sourceVideoId == videoId }?.videos.orEmpty()

    private fun shouldAbortServicePlaybackLoad(
        videoId: String,
        reason: String,
        loadGeneration: Int,
        checkpoint: String,
    ): Boolean {
        if (!autoplayGeneration.isCurrent(loadGeneration)) {
            autoNextLog(
                "playVideoFromServiceLayer skipped video=$videoId reason=$reason " +
                    "checkpoint=$checkpoint decision=SUPERSEDED",
            )
            return true
        }
        val decision =
            ServicePlaybackLoadPolicy.decide(
                requestedVideoId = videoId,
                playerVideoId = _playerState.value.currentVideoId,
                globalVideoId = GlobalPlayerState.currentVideo.value?.id,
                isPreparedForRequestedVideo = isPreparedForPlayback(videoId),
            )
        if (decision == ServicePlaybackCommitDecision.COMMIT) return false

        autoNextLog(
            "playVideoFromServiceLayer skipped video=$videoId reason=$reason " +
                "checkpoint=$checkpoint decision=$decision",
        )
        releaseAdvanceWakeLock()
        return true
    }

    private data class RelatedCandidatesSnapshot(
        val sourceVideoId: String? = null,
        val videos: List<Video> = emptyList(),
    )

    private suspend fun visibleRelatedCandidates(videoId: String): List<Video> {
        val candidates = YouTubeRepository.getInstance().getRelatedCandidates(videoId)
        // The autoplay seed reads the same policy as the Up Next lane, including the AI Filter;
        // the preference is read per call, so a flip applies to the next autoplay pick.
        val aiFilterEnabled = appContext?.let { PlayerPreferences(it).aiFilterEnabled.first() } ?: false
        return withContext(Dispatchers.Default) {
            PlayerRelatedVideosPolicy.sanitizeHidden(videoId, candidates, feedExclusionsSource, aiFilterEnabled)
        }
    }

    private suspend fun resolveStreamsForVideo(
        video: Video,
        context: Context,
    ): ResolvedStreamData? =
        coroutineScope {
            val extractionDeferred =
                async(Dispatchers.IO) {
                    try {
                        withTimeoutOrNull(25000L) {
                            io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
                                .extract(video.id)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            val extraction = extractionDeferred.await() ?: return@coroutineScope null
            val enrichedVideo = InnerTubeVideoMapper.videoFromResult(video.id, extraction, fallback = video)
            val prefs = PlayerPreferences(context)
            val preferredQuality =
                if (NetworkState.isOnUnmeteredNetwork(
                        context,
                    )
                ) {
                    prefs.defaultQualityWifi.first()
                } else {
                    prefs.defaultQualityCellular.first()
                }
            val preferredAudioLanguage = prefs.preferredAudioLanguage.first()
            val preferredSubtitleLanguage = prefs.preferredSubtitleLanguage.first()
            val preferredCodecKey = prefs.videoCodecPriority.first()
            val mergedVideoStreams =
                io.github.shivytyahoo.glidetube.player.stream.InnerTubeStreamBridge
                    .convertVideoFormats(extraction.videoFormats)
            val mergedAudioStreams =
                io.github.shivytyahoo.glidetube.player.stream.InnerTubeStreamBridge
                    .convertAudioFormats(extraction.audioFormats)
            val selected =
                ServicePlaybackStreamSelector.selectStreams(
                    videoCandidates = mergedVideoStreams,
                    audioCandidatesAll = mergedAudioStreams,
                    preferredQuality = preferredQuality,
                    preferredAudioLanguage = preferredAudioLanguage,
                    preferredCodecKey = preferredCodecKey,
                )
            ResolvedStreamData(
                enrichedVideo = enrichedVideo,
                videoStream = selected.first,
                audioStream = selected.second,
                videoStreams = mergedVideoStreams,
                audioStreams = mergedAudioStreams,
                subtitles =
                    CaptionTrackResolver
                        .resolve(
                            extraction.playerResponse,
                            translateTo = preferredSubtitleLanguage,
                        ),
                durationSeconds = InnerTubeVideoMapper.durationSeconds(extraction),
                dashManifestUrl = extraction.dashManifestUrl ?: extraction.liveDashUrl,
                streamType = InnerTubeVideoMapper.streamType(extraction),
                relatedVideos = visibleRelatedCandidates(video.id),
                preferredCodec = preferredCodecKey,
                itVideoFormats = extraction.videoFormats,
                itAudioFormats = extraction.audioFormats,
            )
        }

    /**
     * Resolves the autoplay-next video once, 20 s from the end, so advancing needs no network
     * round trip. The 5 s up-next countdown already handles the last seconds; this fires
     * earlier, while there is still time to resolve. Skipped on metered connections unless
     * the next video comes from the queue or is audio-only.
     */
    private fun maybePrefetchNearEnd(
        positionMs: Long,
        durationMs: Long,
    ) {
        if (durationMs <= 0 || positionMs <= durationMs - GaplessPreloadController.NEAR_END_TRIGGER_MS) return
        val videoId = currentVideoId ?: return
        if (nearEndPreloadFiredFor == videoId) return
        val target = nextPreloadTarget() ?: return
        val ctx = appContext ?: return
        if (NetworkState.isMetered(ctx) && !target.fromQueue && !audioOnlyMode.isActive) return
        nearEndPreloadFiredFor = videoId
        preload.request("near-end")
    }

    private fun nextPreloadTarget(): PreloadTarget? {
        if (autoplayCountdownSeconds > 0) return null
        val fromQueue = hasNext()
        val nextVideo =
            when {
                fromQueue -> if (queueAutoplayEnabled) queue.nextVideo() else null
                autoplayEnabled && autoplayCandidates.isNotEmpty() -> autoplayCandidates.first()
                else -> null
            } ?: return null
        if (nextVideo.isLive || nextVideo.isUpcoming) return null
        return PreloadTarget(nextVideo, fromQueue)
    }

    /**
     * The stream a standing manual request pins a preload ladder around: the tallest rung
     * at or below the request (lightest at that height), or the lowest above it. Null
     * when no request stands, leaving the preload on Auto.
     */
    private fun requestedPreloadPin(streams: List<VideoStream>): VideoStream? {
        val requested = qualityManager?.requestedManualHeight ?: return null
        val heights = streams.map { QualityManager.normalizeQualityHeight(VideoCodecUtils.qualityHeightFromStream(it)) }
        val target = heights.filter { it <= requested }.maxOrNull() ?: heights.minOrNull() ?: return null
        return streams
            .filter { QualityManager.normalizeQualityHeight(VideoCodecUtils.qualityHeightFromStream(it)) == target }
            .minWithOrNull(
                compareBy<VideoStream> { VideoCodecUtils.playbackCodecRank(it) }.thenBy { it.bitrate },
            )
    }

    private fun promotePreloadedItem() {
        val pre = preload.consume() ?: return
        autoNextLog("promotePreloadedItem ${pre.data.enrichedVideo.id} fromQueue=${pre.fromQueue}")
        val data = pre.data
        Log.d(TAG, "Gapless: promoting auto-advanced item ${data.enrichedVideo.id} (fromQueue=${pre.fromQueue})")

        // A promoted video is a new video: it gets the same recovery reset as every other
        // new-video path, or one video's spent stall budget, abandonment latch, and decoder
        // policy would leave every gapless successor with no self-heal at all.
        val previousVideoId = currentVideoId
        resetRecoveryBudgets(data.enrichedVideo.id, previousVideoId)
        currentLocalFilePath = null
        if (startPausedVideoId != data.enrichedVideo.id) startPausedVideoId = null

        mediaLoader?.releaseSabr()
        currentSabrInfo = null
        sabrPreferred = false

        if (pre.fromQueue) {
            queue.nextIndex()?.let { nextIndex -> queue.moveTo(nextIndex) }
        } else {
            autoplayCandidates = autoplayCandidates.filter { it.id != data.enrichedVideo.id }
        }

        innerTubeVideoFormats = data.itVideoFormats
        innerTubeAudioFormats = data.itAudioFormats
        currentDurationSeconds = data.durationSeconds
        currentDashManifestUrl = data.dashManifestUrl
        currentHlsUrl = null
        currentIsLiveStream = false
        pendingInitialLiveEdgeSeek = false
        currentVideoId = data.enrichedVideo.id

        availableVideoStreams = StreamProcessor.processVideoStreams(data.videoStreams)
        availableAudioStreams = StreamProcessor.processAudioStreams(data.audioStreams)
        subtitleTracks.load(data.enrichedVideo.id, StreamProcessor.processCaptions(data.subtitles), acceptsEmbedded = false)
        resetSubtitleDelayFor(data.enrichedVideo.id)
        val ladder =
            AdaptiveLadder.forPreload(
                data.videoStream ?: requestedPreloadPin(availableVideoStreams),
                availableVideoStreams,
                data.preferredCodec,
                bandwidthMeter?.bitrateEstimate,
                weakDevice = weakDevice,
                familyOrder = tvCodecOrder,
                decodes = decodesRung,
                displaySupportsHdr = qualityManager?.displaySupportsHdr ?: true,
            )
        currentVideoStream = data.videoStream ?: ladder.lastOrNull() ?: availableVideoStreams.firstOrNull()
        currentAudioStream = data.audioStream
        applySubtitleTrackSelection()
        // The promoted window's ladder carries every audio track; point the selector at the
        // one this video resolved, or it may pick the global preference instead.
        if (qualityManager?.isAdaptiveLadderActive == true &&
            data.audioStream != null &&
            AdaptiveDashManifest.canDescribeAudio(data.audioStream)
        ) {
            data.audioStream.audioLocale?.toLanguageTag()?.let { language ->
                player?.let { exoPlayer ->
                    exoPlayer.trackSelectionParameters =
                        exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setPreferredAudioLanguage(language)
                            .build()
                }
            }
        }

        qualityManager?.resetForNewVideo()
        qualityManager?.setAvailableStreams(availableVideoStreams)
        qualityManager?.preferredCodecKey = data.preferredCodec
        // A standing manual request restores on the promoted video too, clamped to its
        // rungs; the preload ladder was pinned around it so the rung is really loaded.
        val requestedStream = qualityManager?.resolveRequestedManualStream()
        if (requestedStream != null) currentVideoStream = requestedStream
        qualityManager?.setCurrentStream(currentVideoStream)
        qualityManager?.isAdaptiveLadderActive = AdaptiveDashManifest.build(ladder, data.durationSeconds) != null
        qualityManager?.isMultiRungDashSource = qualityManager?.isAdaptiveLadderActive == true
        qualityManager?.setLoadedLadder(if (qualityManager?.isAdaptiveLadderActive == true) ladder else emptyList())
        // Start-low, as in setStreams: the preloaded ladder's anchor is its top rung, so cap
        // the rendered rung at the capped pick before the promoted source plays.
        if (data.videoStream == null && requestedStream == null && qualityManager?.isAdaptiveLadderActive == true) {
            qualityManager?.selectSmartInitialQuality()?.let { capped ->
                currentVideoStream = capped
                qualityManager?.applyStartLowConstraint(capped)
            }
        }
        if (qualityManager?.isAdaptiveLadderActive == true) {
            qualityManager?.logPlayStall(currentVideoId, currentVideoStream, -1L)
        }
        val pinnedStream = requestedStream ?: data.videoStream
        if (pinnedStream != null) {
            qualityManager?.setManualMode(VideoCodecUtils.qualityHeightFromStream(pinnedStream))
            // A pinned promotion plays the ladder too: pin the rendered rung, as in setStreams.
            qualityManager?.applyPinConstraint()
        }

        playbackTracker?.reset()
        startPlaybackTracker()

        sponsorBlockHandler?.reset()
        sponsorBlockHandler?.loadSegments(data.enrichedVideo.id)

        GlobalPlayerState.setCurrentVideo(data.enrichedVideo)
        startBackgroundService(
            videoId = data.enrichedVideo.id,
            title = data.enrichedVideo.title,
            channel = data.enrichedVideo.channelName,
            thumbnail = data.enrichedVideo.thumbnailUrl,
        )
        setAutoplayCandidates(data.enrichedVideo.id, data.relatedVideos, autoplayEnabled)

        val isAutoMode = data.videoStream == null && requestedStream == null
        _playerState.value =
            _playerState.value.copy(
                currentVideoId = data.enrichedVideo.id,
                sourceVideoAspectRatio = resolveSourceVideoAspectRatio(),
                isBuffering = false,
                isPlaying = player?.isPlaying ?: false,
                playWhenReady = player?.playWhenReady ?: true,
                hasEnded = false,
                isPrepared = true,
                error = null,
                effectiveQuality =
                    currentVideoStream
                        ?.let(VideoCodecUtils::qualityHeightFromStream)
                        ?.let(QualityManager::normalizeQualityHeight)
                        ?: 0,
                availableQualities = buildAvailableQualityOptions(),
                availableAudioTracks = StreamProcessor.toAudioTrackOptions(availableAudioStreams),
                availableSubtitles = subtitleTracks.options,
                selectedSubtitleUrl = subtitleTracks.selected?.url,
                currentQuality =
                    if (isAutoMode) {
                        0
                    } else {
                        currentVideoStream
                            ?.let(VideoCodecUtils::qualityHeightFromStream)
                            ?.let(QualityManager::normalizeQualityHeight)
                            ?: 0
                    },
                currentQualityKey = if (isAutoMode) null else currentVideoStream?.getContent()?.takeIf { it.isNotBlank() },
                currentAudioTrack = StreamProcessor.indexOfAudioTrack(availableAudioStreams, currentAudioStream),
                isLive = false,
                isAtLiveEdge = false,
                liveDurationMs = 0L,
            )
        updateQueueState()
        _queueAutoAdvanceEvent.tryEmit(Unit)

        player?.let { p ->
            val idx = p.currentMediaItemIndex
            for (i in idx - 1 downTo 0) {
                runCatching { p.removeMediaItem(i) }
            }
        }

        preload.restartAfterAdvance()
    }

    // ===== Playback Controls =====

    fun play() {
        // An explicit play is a fresh attempt: a video that spent its self-heal ladder is
        // never left with Play as a dead button until the app restarts.
        val wasExhausted =
            recoveryBudget.isExhausted ||
                (_playerState.value.recoveryAttempted && _playerState.value.error != null)
        recoveryBudget.reset()
        smoothPlaybackTicks = 0
        decoderShedRetryUsed = false
        val p = player
        if (wasExhausted && currentVideoId != null && p != null && !p.isPlaying &&
            !(p.playbackState == Player.STATE_IDLE && p.mediaItemCount == 0)
        ) {
            // The wedge spent the ladder and Play on a frozen READY/BUFFERING player
            // changes nothing: escalate (reload) immediately instead of waiting for
            // the watchdog to notice the same stall all over again. The IDLE-with-no-
            // media case is left to resumePlaybackInternal, which reconstructs at once.
            denialReloads.onPlaybackRequested()
            errorHandler?.resetForNewVideo()
            _playerState.value = _playerState.value.copy(error = null, isBuffering = true, playWhenReady = true)
            p.playWhenReady = true
            escalateRecovery("play-after-exhausted")
            return
        }
        resumePlaybackInternal()
    }

    /**
     * Resuming as part of a load or a recovery, not a viewer request: the ladder keeps its
     * place, or a re-extraction that resumes playback would reset the budget it just spent
     * and the stronger rungs would never be reached.
     */
    private fun resumePlaybackInternal() {
        startPausedVideoId = null
        if (audioOnlyMode.needsVideoRestore) {
            restoreVideoOutput()
        }
        val p = player ?: return
        if (p.playbackState == Player.STATE_IDLE) {
            if (reloadClearedMediaIfNeeded(playWhenReadyOverride = true)) return
            if (p.mediaItemCount > 0) {
                Log.d(TAG, "play(): player IDLE with media — calling prepare()")
                p.prepare()
            } else if (currentVideoId != null) {
                // IDLE with zero media items: Play reconstructs the media from what is held
                // for this video, or re-extracts when nothing loadable is held.
                Log.w(TAG, "play(): player IDLE with no media for $currentVideoId — reconstructing")
                PlayerDiagnostics.logWarning(TAG, "Play pressed on IDLE player with no media; reconstructing $currentVideoId")
                denialReloads.onPlaybackRequested()
                errorHandler?.resetForNewVideo()
                if (reconstructCurrentMedia(playWhenReady = true)) return
                onStreamsDenied()
                return
            }
        }
        if (p.playbackState == Player.STATE_ENDED && hasAbandonedPlayback()) {
            denialReloads.onPlaybackRequested()
            errorHandler?.resetForNewVideo()
        }
        p.play()
    }

    /**
     * Loads the current video's media again from the streams, session, manifest, or file
     * already held for it. False when nothing loadable is held and fresh extraction is the
     * only way back.
     */
    private fun reconstructCurrentMedia(
        playWhenReady: Boolean,
        preservePosition: Long? = player?.currentPosition?.takeIf { it > 0L },
    ): Boolean {
        val target =
            ReloadTargetPolicy.decide(
                isManualMode = qualityManager?.isAdaptiveQualityEnabled == false,
                hasLocalFile = currentLocalFilePath != null,
                hasCurrentStream = currentVideoStream != null,
                currentStreamFailed = currentVideoStream?.let { qualityManager?.hasStreamFailed(it.getContent()) } == true,
                hasWorkingStream = qualityManager?.getWorkingStreams()?.isNotEmpty() == true,
                hasManifestOrSession = hasManifestOrSession(),
            )
        return when (target) {
            ReloadTargetPolicy.Target.REEXTRACT -> {
                false
            }

            ReloadTargetPolicy.Target.WORKING_STREAM -> {
                val working =
                    qualityManager
                        ?.getWorkingStreams()
                        ?.maxByOrNull { VideoCodecUtils.qualityHeightFromStream(it) }
                if (working == null) {
                    false
                } else {
                    currentVideoStream = working
                    qualityManager?.resetStreamErrors()
                    loadMediaInternal(working, currentAudioStream, preservePosition, playWhenReady = playWhenReady)
                }
            }

            else -> {
                loadMediaInternal(
                    videoStream = currentVideoStream,
                    audioStream = currentAudioStream,
                    preservePosition = preservePosition,
                    localFilePath = currentLocalFilePath,
                    playWhenReady = playWhenReady,
                )
            }
        }
    }

    private fun hasManifestOrSession(): Boolean =
        currentSabrInfo != null ||
            !currentDashManifestUrl.isNullOrEmpty() ||
            !currentHlsUrl.isNullOrEmpty() ||
            currentIsLiveStream

    fun recoverClearedMediaAfterForeground(): Boolean = reloadClearedMediaIfNeeded()

    private fun reloadClearedMediaIfNeeded(playWhenReadyOverride: Boolean? = null): Boolean {
        val p = player ?: return false
        if (p.playbackState != Player.STATE_IDLE || p.mediaItemCount > 0) return false
        val recovery = clearedMediaRecoveryState.pendingFor(currentVideoId) ?: return false
        val resumePosition = recovery.positionMs.takeIf { it > 0L }
        val shouldPlay = playWhenReadyOverride ?: recovery.playWhenReady
        Log.w(
            TAG,
            "reloadClearedMedia: reloading ${recovery.videoId} " +
                "(resumePos=$resumePosition playWhenReady=$shouldPlay local=${recovery.localFilePath != null})",
        )
        val loaded =
            loadMediaInternal(
                videoStream = currentVideoStream,
                audioStream = currentAudioStream,
                preservePosition = resumePosition,
                localFilePath = recovery.localFilePath,
                playWhenReady = shouldPlay,
            )
        if (loaded) {
            clearedMediaRecoveryState.complete(recovery)
        }
        return loaded
    }

    fun pause() = player?.pause()

    /**
     * Nudges the playhead one frame.
     *
     * Only while paused: stepping a running player just fights playback. VOD seeks are
     * CLOSEST_SYNC, which would snap back to the same keyframe every time, so the step is made
     * EXACT and the parameter restored afterwards. Stepping backwards is slower than forwards
     * because it decodes forward from the preceding keyframe, which on YouTube can be seconds back.
     */
    fun stepFrame(forward: Boolean) {
        val p = player ?: return
        if (p.isPlaying || currentIsLiveStream || p.isCurrentMediaItemLive) return
        val target =
            FrameStepPolicy.stepTarget(
                positionMs = p.currentPosition,
                durationMs = p.duration,
                frameRate = p.videoFormat?.frameRate,
                forward = forward,
            ) ?: return
        p.setSeekParameters(SeekParameters.EXACT)
        p.seekTo(target)
        p.setSeekParameters(SeekParameters.CLOSEST_SYNC)
    }

    fun seekTo(position: Long) {
        val p = player ?: return
        val isLive = currentIsLiveStream || p.isCurrentMediaItemLive
        val target = resolveSeekTarget(p, position)
        val isEndBoundary = !isLive && isEndBoundarySeek(position, p.duration)
        if (!isLive && !isEndBoundary && mediaLoader?.getActiveSabrOrchestrator() != null) {
            sabrSeekTo(target)
            return
        }
        if (isLive || isEndBoundary) {
            p.setSeekParameters(SeekParameters.EXACT)
        }
        if (isLive) {
            markLiveDisplaySeek(target)
        }
        p.seekTo(target)
        if (isLive) {
            updateLiveEdgeState(p)
        } else if (isEndBoundary) {
            p.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        }
    }

    fun skipToSegmentEnd(endPositionMs: Long) {
        val p = player ?: return
        val isLive = currentIsLiveStream || p.isCurrentMediaItemLive
        if (!isLive && mediaLoader?.getActiveSabrOrchestrator() != null) {
            sabrSeekTo(resolveSeekTarget(p, endPositionMs))
            return
        }
        val target = resolveSeekTarget(p, endPositionMs)
        p.setSeekParameters(SeekParameters.EXACT)
        if (isLive) {
            markLiveDisplaySeek(target)
        }
        p.seekTo(target)
        if (isLive) {
            updateLiveEdgeState(p)
        } else {
            p.setSeekParameters(SeekParameters.CLOSEST_SYNC)
        }
    }

    private fun sabrSeekTo(positionMs: Long) {
        val shouldPlay = player?.playWhenReady ?: true
        Log.d(TAG, "SABR seek: rebuilding session at ${positionMs}ms")
        _playerState.value = _playerState.value.copy(isBuffering = true)
        scope.launch {
            mediaLoader?.releaseSabr()
            player?.stop()
            player?.clearMediaItems()
            val loaded = loadMediaInternal(currentVideoStream, currentAudioStream, positionMs)
            if (loaded) {
                player?.playWhenReady = shouldPlay
            }
        }
    }

    fun seekToLiveTimeline(position: Long) {
        val p = player ?: return
        val isLive = currentIsLiveStream || p.isCurrentMediaItemLive
        val target = resolveSeekTarget(p, position)
        if (isLive) {
            p.setSeekParameters(SeekParameters.EXACT)
            markLiveDisplaySeek(target)
        }
        p.seekTo(target)
        if (isLive) {
            updateLiveEdgeState(p)
        }
    }

    private fun resolveSeekTarget(
        player: ExoPlayer,
        requestedPositionMs: Long,
    ): Long {
        val playerDuration =
            player.duration
                .takeIf { it > 0L && it != C.TIME_UNSET }
                ?: return requestedPositionMs.coerceAtLeast(0L)

        return requestedPositionMs.coerceIn(0L, playerDuration)
    }

    fun seekToLiveEdge(resetSpeed: Boolean = true) {
        val p = player ?: return
        if (resetSpeed) {
            setPlaybackSpeed(1.0f)
        }
        if (p.currentMediaItem != null) {
            p.seekToDefaultPosition(p.currentMediaItemIndex)
        } else {
            p.seekToDefaultPosition()
        }
        val liveEdgePosition =
            p.duration
                .takeIf { it > 0L && it != C.TIME_UNSET }
                ?: p.currentPosition.coerceAtLeast(0L)
        markLiveDisplaySeek(liveEdgePosition)
        updateLiveEdgeState(p)
    }

    private fun markLiveDisplaySeek(positionMs: Long) {
        pendingLiveDisplaySeekPositionMs = positionMs.coerceAtLeast(0L)
        pendingLiveDisplaySeekAtMs = SystemClock.elapsedRealtime()
    }

    fun consumeRecentLiveDisplaySeek(maxAgeMs: Long = 2_000L): Long? {
        val position = pendingLiveDisplaySeekPositionMs ?: return null
        if (SystemClock.elapsedRealtime() - pendingLiveDisplaySeekAtMs > maxAgeMs) {
            pendingLiveDisplaySeekPositionMs = null
            return null
        }
        pendingLiveDisplaySeekPositionMs = null
        return position
    }

    fun setScrubbingModeEnabled(enabled: Boolean) {
        player?.let { p ->
            val isLive = currentIsLiveStream || p.isCurrentMediaItemLive
            p.setSeekParameters(
                if (enabled || isLive) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC,
            )
        }
    }

    fun replay() {
        player?.let { exoPlayer ->
            if (exoPlayer.currentMediaItem != null) {
                exoPlayer.seekToDefaultPosition(exoPlayer.currentMediaItemIndex)
            } else {
                exoPlayer.seekTo(0L)
            }
            _playerState.value = _playerState.value.copy(hasEnded = false)
            exoPlayer.play()
        }
    }

    fun toggleLoop(enabled: Boolean) {
        manualLoopEnabled = enabled
        updateEffectiveLoopState()
    }

    private fun updateEffectiveLoopState() {
        _playerState.value = _playerState.value.copy(isLooping = manualLoopEnabled || globalLoopEnabled)
    }

    fun stop() {
        autoplayGeneration.invalidate()
        autoplayJob?.cancel()
        autoplayJob = null
        reloadGeneration.invalidate()
        pendingReloadJob?.cancel()
        pendingReloadJob = null
        // A denial reload still extracting must not prepare/play after teardown.
        denialReloads.cancel()
        currentVideoId = null
        releaseAdvanceWakeLock()
        preload.clear()
        currentLocalFilePath = null
        clearedMediaRecoveryState.clear()
        audioOnlyMode.reset()
        pendingInitialLiveEdgeSeek = false
        setVideoTracksDisabled(false)
        updateLivePlaybackMode(isLive = false)
        playbackTracker?.stop()
        player?.stop()
        player?.clearMediaItems()
        qualityManager?.resetForNewVideo()
        _playerState.value =
            _playerState.value.copy(
                isPlaying = false,
                playWhenReady = false,
                isBuffering = false,
                isPrepared = false,
                hasEnded = false,
                currentVideoId = null,
                liveDurationMs = 0L,
            )
    }

    fun getPlayer(): ExoPlayer? = player

    fun getCurrentPosition(): Long = player?.currentPosition ?: 0L

    fun getDuration(): Long = player?.duration ?: 0L

    fun isPlaying(): Boolean = player?.isPlaying ?: false

    fun isPreparedForPlayback(videoId: String): Boolean {
        val p = player ?: return false
        val state = _playerState.value
        return state.currentVideoId == videoId &&
            state.isPrepared &&
            p.currentMediaItem != null &&
            p.playbackState != Player.STATE_IDLE
    }

    fun hasAbandonedPlayback(): Boolean = errorHandler?.hasGivenUp() == true || denialReloads.hasGivenUpOn(currentVideoId)

    private fun resolveSourceVideoAspectRatio(): Float? {
        val innerTubeDimensions =
            innerTubeVideoFormats
                .asSequence()
                .filterNot { it.isAudio }
                .mapNotNull { format ->
                    val width = format.width ?: return@mapNotNull null
                    val height = format.height ?: return@mapNotNull null
                    width to height
                }
        val extractedDimensions =
            availableVideoStreams
                .asSequence()
                .map { stream -> stream.width to stream.height }
        return sourceVideoAspectRatio((innerTubeDimensions + extractedDimensions).asIterable())
    }

    private fun buildAvailableQualityOptions(): List<QualityOption> {
        val directOptions = qualityManager?.buildQualityOptions().orEmpty()
        val autoOptions = directOptions.filter { it.height == 0 }
        val playableOptions = directOptions.filter { it.height != 0 }
        val existingKeys =
            playableOptions
                .map { VideoCodecUtils.streamSizeKey(it.height, it.codecKey) }
                .toHashSet()

        val sabrOptions =
            if (currentSabrInfo != null) {
                innerTubeVideoFormats
                    .filter { !it.isAudio && it.itag > 0 }
                    .groupBy {
                        VideoCodecUtils.streamSizeKey(
                            qualityHeightFromFormat(it),
                            VideoCodecUtils.codecKeyFromMimeType(it.mimeType),
                        )
                    }.values
                    .mapNotNull { formats ->
                        val best = formats.maxByOrNull { it.averageBitrate ?: it.bitrate } ?: return@mapNotNull null
                        val height = qualityHeightFromFormat(best)
                        val codecKey = VideoCodecUtils.codecKeyFromMimeType(best.mimeType)
                        if (VideoCodecUtils.streamSizeKey(height, codecKey) in existingKeys) return@mapNotNull null
                        QualityOption(
                            height = height,
                            label = "${qualityLabelFromFormat(best)} ${VideoCodecUtils.codecLabelFromKey(codecKey)}",
                            bitrate = (best.averageBitrate ?: best.bitrate).toLong(),
                            codecKey = codecKey,
                            streamKey = "$SABR_QUALITY_KEY_PREFIX${best.itag}",
                        )
                    }
            } else {
                emptyList()
            }

        val auto = autoOptions.ifEmpty { listOf(QualityOption(height = 0, label = "Auto", bitrate = 0L)) }
        val sortedOptions =
            (playableOptions + sabrOptions).sortedWith(
                compareByDescending<QualityOption> { it.height }
                    .thenBy { VideoCodecUtils.playbackCodecRank(it.codecKey) }
                    .thenByDescending { it.bitrate },
            )
        return auto + sortedOptions
    }

    private fun switchSabrQuality(option: QualityOption): Boolean {
        val streamKey = option.streamKey ?: return false
        val itag = streamKey.removePrefix(SABR_QUALITY_KEY_PREFIX).toIntOrNull() ?: return false
        val baseSabr = currentSabrInfo ?: return false
        val format = innerTubeVideoFormats.firstOrNull { it.itag == itag && !it.isAudio }
        if (format == null) {
            Log.w(TAG, "No SABR video format found for itag=$itag")
            return false
        }

        // A SABR rung the viewer tapped is a manual pick like any other: record it, or the
        // stall net still thinks this video is Auto and steps the rung down on a stall.
        // The anchor is the matching extracted stream when the ladder has one, so the
        // manager's current stream agrees with the rung actually playing.
        qualityManager?.setManualMode(option.height, userRequested = true, codecKey = option.codecKey)
        availableVideoStreams
            .filter { QualityManager.normalizeQualityHeight(VideoCodecUtils.qualityHeightFromStream(it)) == option.height }
            .minWithOrNull(compareBy { if (VideoCodecUtils.codecKeyFromStream(it) == option.codecKey) 0 else 1 })
            ?.let { qualityManager?.setCurrentStream(it) }

        val position = player?.currentPosition ?: 0L
        val shouldPlay = player?.playWhenReady ?: true
        currentSabrInfo =
            baseSabr.copy(
                videoItag = format.itag,
                videoLmt = format.lastModified ?: 0L,
                videoMimeType = format.mimeType,
                durationMs = format.approxDurationMs?.toLongOrNull() ?: baseSabr.durationMs,
            )

        _playerState.value =
            _playerState.value.copy(
                currentQuality = option.height,
                effectiveQuality = option.height,
                currentQualityKey = streamKey,
                isBuffering = true,
            )

        Log.d(TAG, "Switching SABR quality to ${option.label} (itag=$itag)")
        scope.launch {
            mediaLoader?.releaseSabr()
            // No stop or clear before the new source exists: setMediaSource replaces the
            // item, and a failed load escalates instead of leaving zero media items.
            val loaded = loadMediaInternal(currentVideoStream, currentAudioStream, position)
            if (loaded) {
                player?.playWhenReady = shouldPlay
            }
        }
        return true
    }

    private fun qualityHeightFromFormat(format: PlayerResponse.StreamingData.Format): Int =
        VideoCodecUtils.qualityHeightFromFormat(format.qualityLabel, format.height ?: format.width ?: 0)

    private fun qualityLabelFromFormat(format: PlayerResponse.StreamingData.Format): String =
        format.qualityLabel
            ?.takeIf { it.isNotBlank() }
            ?: VideoCodecUtils.qualityLabelWithFrameRate(qualityHeightFromFormat(format), format.fps ?: 0)

    // ===== Quality & Audio Management =====

    fun switchQualityByHeight(height: Int) =
        if (currentIsLiveStream) {
            switchLiveQuality(height)
        } else {
            qualityManager?.switchQualityByHeight(height, player?.currentPosition ?: 0L, videoId = currentVideoId)
        }

    fun switchQuality(height: Int) = switchQualityByHeight(height)

    fun switchQuality(option: QualityOption): Boolean? {
        if (option.streamKey?.startsWith(SABR_QUALITY_KEY_PREFIX) == true) {
            return switchSabrQuality(option)
        }
        if (currentIsLiveStream) return switchLiveQuality(option.height)
        return qualityManager?.switchQuality(option, player?.currentPosition ?: 0L, videoId = currentVideoId)
    }

    private fun updateLiveQualityOptions(tracks: Tracks) {
        val heightToFps = HashMap<Int, Int>()
        var portrait = false
        tracks.groups
            .asSequence()
            .filter { it.type == C.TRACK_TYPE_VIDEO }
            .forEach { group ->
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    val height = VideoCodecUtils.qualityClass(format.width, format.height).takeIf { it > 0 } ?: continue
                    if (format.height > format.width && format.width > 0) portrait = true
                    val fps = if (format.frameRate > 0f) format.frameRate.toInt() else 0
                    heightToFps[height] = maxOf(heightToFps[height] ?: 0, fps)
                }
            }
        val heights = heightToFps.keys.sortedDescending()
        if (heights.isEmpty() || heights == liveQualityHeights) return
        liveQualityHeights = heights
        liveIsPortrait = portrait

        val options =
            listOf(QualityOption(height = 0, label = "Auto", bitrate = 0L)) +
                heights.map { h ->
                    val label = VideoCodecUtils.qualityLabelWithFrameRate(h, heightToFps[h] ?: 0)
                    QualityOption(height = h, label = label, bitrate = 0L, streamKey = "$LIVE_QUALITY_KEY_PREFIX$h")
                }
        val manualHeight =
            _playerState.value.currentQualityKey
                ?.removePrefix(LIVE_QUALITY_KEY_PREFIX)
                ?.toIntOrNull()
        _playerState.value = _playerState.value.copy(availableQualities = options)

        if (pendingLiveQualityHeight > 0 && manualHeight == null) {
            val target = LiveQualitySelection.snapToOffered(pendingLiveQualityHeight, heights) ?: return
            pendingLiveQualityHeight = 0
            Log.d(TAG, "Applying live quality: ${target}p (portrait=$liveIsPortrait)")
            switchLiveQuality(target, byUser = false)
        }
    }

    private fun applyLiveCodecPreference() {
        val selector = trackSelector ?: return
        selector.setParameters(
            selector
                .buildUponParameters()
                .setPreferredVideoMimeTypes(*VideoCodecUtils.preferredVideoMimeTypes(preferredVideoCodecKey))
                .build(),
        )
    }

    /** Leaves `effectiveQuality` to `onVideoSizeChanged`, which reports the frame actually decoded. */
    private fun switchLiveQuality(
        height: Int,
        byUser: Boolean = true,
    ): Boolean {
        val selector = trackSelector ?: return false
        val builder =
            selector
                .buildUponParameters()
                .setPreferredVideoMimeTypes(*VideoCodecUtils.preferredVideoMimeTypes(preferredVideoCodecKey))
        if (height <= 0) {
            builder
                .resetVideoSizeTo(videoSizeCap)
                .setForceHighestSupportedBitrate(false)
        } else {
            val (maxWidth, maxHeight) = LiveQualitySelection.maxVideoSize(height, liveIsPortrait)
            builder
                .setMinVideoSize(0, 0)
                .setMaxVideoSize(maxWidth, maxHeight)
                .setForceHighestSupportedBitrate(true)
        }
        selector.setParameters(builder.build())
        if (byUser) {
            currentVideoId?.let { liveQualityPick = LiveQualityPick(it, height.coerceAtLeast(0)) }
            // A live tap is a manual request like any other; Auto clears the standing one.
            if (height > 0) qualityManager?.recordManualRequest(height) else qualityManager?.clearManualRequest()
        }
        _playerState.value =
            _playerState.value.copy(
                currentQuality = if (height <= 0) 0 else height,
                currentQualityKey = if (height <= 0) null else "$LIVE_QUALITY_KEY_PREFIX$height",
            )
        return true
    }

    fun switchAudioTrack(index: Int) {
        // A local file's tracks live inside the file, not in a stream list: select inside
        // its audio group instead of reloading the media with another stream URL.
        val localGroup = localAudioTrackGroup
        val selector = trackSelector
        if (currentLocalFilePath != null && localGroup != null && selector != null && index in 0 until localGroup.length) {
            selector.setParameters(
                selector
                    .buildUponParameters()
                    .setOverrideForType(TrackSelectionOverride(localGroup.mediaTrackGroup, index))
                    .build(),
            )
            _playerState.value = _playerState.value.copy(currentAudioTrack = index)
            return
        }
        if (index in availableAudioStreams.indices) {
            currentAudioStream = availableAudioStreams[index]
            val position = player?.currentPosition ?: 0L
            val wasPlaying = player?.isPlaying ?: false
            if (audioOnlyMode.isActive) {
                loadMediaInternal(null, currentAudioStream, audioOnly = true)
            } else {
                loadMediaInternal(currentVideoStream, currentAudioStream)
            }
            player?.seekTo(position)
            if (wasPlaying) player?.play()
            _playerState.value = _playerState.value.copy(currentAudioTrack = index)
        }
    }

    /** Shows the track whose option has [url], or turns captions off for null. */
    fun selectSubtitle(url: String?) {
        subtitleTracks.select(url)
        Log.d(TAG, "Subtitle selected: ${subtitleTracks.selected?.label}")
        publishSubtitles()
        applySubtitleTrackSelection()
    }

    /**
     * Shifts captions by [offsetMs] for the video that is playing: positive shows them later. The
     * track on screen is reloaded so a caption already showing moves too.
     */
    fun setSubtitleOffset(offsetMs: Long) {
        subtitleDelayVideoId = currentVideoId
        subtitleDelay.offsetUs = offsetMs * 1_000L
        publishSubtitles()
        trackSelector?.let { subtitleTracks.refresh(it) }
    }

    /** A new video starts in sync; the same video prepared again keeps its shift. */
    private fun resetSubtitleDelayFor(videoId: String) {
        if (videoId == subtitleDelayVideoId) return
        subtitleDelayVideoId = videoId
        subtitleDelay.offsetUs = 0L
    }

    private fun applySubtitleTrackSelection() {
        val selector = trackSelector ?: return
        subtitleTracks.apply(selector, player?.currentTracks ?: Tracks.EMPTY)
    }

    private fun publishSubtitles() {
        _playerState.value =
            _playerState.value.copy(
                availableSubtitles = subtitleTracks.options,
                selectedSubtitleUrl = subtitleTracks.selected?.url,
                subtitleOffsetMs = subtitleDelay.offsetUs / 1_000L,
            )
    }

    // ===== Audio Features =====

    fun setPlaybackSpeed(speed: Float) = audioFeaturesManager?.setPlaybackSpeed(player, speed)

    fun toggleSkipSilence(isEnabled: Boolean) = audioFeaturesManager?.toggleSkipSilence(isEnabled, appContext)

    fun toggleStableVolume(isEnabled: Boolean) = audioFeaturesManager?.toggleStableVolume(isEnabled, appContext)

    val sponsorSegments: StateFlow<List<SponsorBlockSegment>>
        get() = sponsorBlockHandler?.sponsorSegments ?: MutableStateFlow(emptyList())

    val sponsorBlockOffForVideo: StateFlow<Boolean>
        get() = sponsorBlockHandler?.disabledForCurrentVideo ?: MutableStateFlow(false)

    fun setSponsorBlockOffForVideo(off: Boolean) {
        sponsorBlockHandler?.setDisabledForCurrentVideo(off, getCurrentPosition())
    }

    fun reloadSponsorSegments(videoId: String) = sponsorBlockHandler?.reloadSegments(videoId)

    /** Emits the display label of a subtitle track whose fetch failed and will not be retried. */
    val subtitleLoadFailedEvent: SharedFlow<SubtitleLoadFailure>
        get() = _subtitleLoadFailedEvent

    val skipEvent: SharedFlow<SponsorBlockSegment>
        get() = sponsorBlockHandler?.skipEvent ?: MutableSharedFlow()

    val sbToastEvent: SharedFlow<SponsorBlockSegment>
        get() = sponsorBlockHandler?.toastEvent ?: MutableSharedFlow()

    val sbCategoryActions: Map<String, SponsorBlockAction>
        get() = sponsorBlockHandler?.categoryActions ?: emptyMap()

    // ===== Surface Management =====

    fun attachVideoSurface(
        holder: SurfaceHolder?,
        forceAttach: Boolean = false,
    ): Boolean? {
        val wasSurfaceValid = surfaceManager?.isSurfaceValid() == true
        val previousHolder = surfaceManager?.getSurfaceHolder()
        val surfaceChanged = holder != null && previousHolder != null && holder !== previousHolder
        val attached = surfaceManager?.attachVideoSurface(holder, player, forceAttach)
        if (attached == true) {
            if (!wasSurfaceValid || surfaceChanged) {
                pendingSurfaceFirstFrameStartedAtMs = SystemClock.elapsedRealtime()
                Log.w(
                    "GlideVideoLifecycle",
                    "surfaceAttached video=$currentVideoId pos=${player?.currentPosition} " +
                        "pwr=${player?.playWhenReady} force=$forceAttach changed=$surfaceChanged",
                )
            }
            val p = player
            val reenablesVideo = audioOnlyMode.isActive
            val resyncPausedVideo =
                p != null && (!wasSurfaceValid || surfaceChanged) && !audioOnlyMode.isActive &&
                    p.currentMediaItem != null &&
                    VideoSurfacePolicy.shouldResyncOnSurfaceReattach(
                        playWhenReady = p.playWhenReady,
                        isLive = currentIsLiveStream,
                        playbackState = p.playbackState,
                    )
            if (p != null && currentVideoId != null) {
                if (audioOnlyMode.isActive) {
                    Log.d(TAG, "attachVideoSurface: was in audio-only mode — restoring video stream")
                    restoreVideoOutput()
                } else if (p.currentMediaItem == null) {
                    Log.d(TAG, "attachVideoSurface: no media item — reconstructing media now")
                    if (!reconstructCurrentMedia(playWhenReady = p.playWhenReady)) {
                        onStreamsDenied()
                    }
                } else if (p.playbackState == Player.STATE_IDLE) {
                    Log.d(TAG, "attachVideoSurface: surface back and player IDLE — calling prepare()")
                    p.prepare()
                    if (p.playWhenReady) p.play()
                }
            }
            if (resyncPausedVideo && p != null) {
                resyncAfterSurfaceReattach(p)
            }
            if (
                p != null &&
                VideoSurfacePolicy.shouldWatchFirstFrame(
                    wasSurfaceValid = wasSurfaceValid,
                    reenabledVideo = reenablesVideo,
                    isAudioOnly = audioOnlyMode.isActive,
                    isLive = currentIsLiveStream,
                    surfaceChanged = surfaceChanged,
                )
            ) {
                // Armed even when paused: the watch waits through buffering/paused and
                // only escalates once playback is ready and still has not drawn.
                armSurfaceFirstFrameWatchdog(p)
            }
        }
        return attached
    }

    /**
     * Catches a surface that came back but never drew.
     *
     * While playing, a stale read-ahead corrects itself as the clock advances, so the re-attach
     * above deliberately leaves playback alone. What does not correct itself is a codec whose
     * output surface was swapped and which then renders nothing at all — the picture stays black
     * while the audio keeps going, and only another surface change brings it back (#1064). A first
     * frame normally lands in about a tenth of a second, so silence well past that is evidence of
     * that state rather than a slow device, and the same flush the paused path uses recovers it.
     */
    private fun armSurfaceFirstFrameWatchdog(p: ExoPlayer) {
        surfaceFirstFrameWatchdog?.cancel()
        val attachStartedAtMs = pendingSurfaceFirstFrameStartedAtMs.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
        surfaceFirstFrameWatchdog =
            scope.launch {
                var attemptsSpent = 0
                while (true) {
                    delay(SURFACE_FIRST_FRAME_TIMEOUT_MS)
                    // A first frame, a detach, or a newer attach all end this watch; only
                    // the attach that armed it may be escalated by it. Buffering or paused
                    // is not a failure to draw: wait through it, rearming each check,
                    // until the watch deadline — escalating there would flush a player
                    // that simply has no frame to show yet.
                    val action =
                        VideoSurfacePolicy.firstFrameWatchAction(
                            attachCurrent =
                                pendingSurfaceFirstFrameStartedAtMs != 0L &&
                                    pendingSurfaceFirstFrameStartedAtMs == attachStartedAtMs &&
                                    player === p,
                            surfaceValid = surfaceManager?.isSurfaceValid() == true,
                            playbackState = p.playbackState,
                            playWhenReady = p.playWhenReady,
                            elapsedMs = SystemClock.elapsedRealtime() - attachStartedAtMs,
                        )
                    when (action) {
                        VideoSurfacePolicy.FirstFrameWatchAction.STOP -> return@launch
                        VideoSurfacePolicy.FirstFrameWatchAction.WAIT -> continue
                        VideoSurfacePolicy.FirstFrameWatchAction.ESCALATE -> Unit
                    }
                    when (val escalation = VideoSurfacePolicy.firstFrameEscalation(attemptsSpent)) {
                        VideoSurfacePolicy.FirstFrameEscalation.FLUSH -> {
                            Log.w(
                                "GlideVideoLifecycle",
                                "surfaceFirstFrameTimeout video=$currentVideoId pos=${p.currentPosition} — forcing a flush",
                            )
                            resyncAfterSurfaceReattach(p)
                        }

                        VideoSurfacePolicy.FirstFrameEscalation.FORCE_REATTACH -> {
                            Log.w(
                                "GlideVideoLifecycle",
                                "surfaceFirstFrameTimeout video=$currentVideoId pos=${p.currentPosition} — reattaching surface",
                            )
                            surfaceManager?.reattachSurfaceIfValid(p)
                            resyncAfterSurfaceReattach(p)
                        }

                        VideoSurfacePolicy.FirstFrameEscalation.RELOAD -> {
                            Log.w(
                                "GlideVideoLifecycle",
                                "surfaceFirstFrameTimeout video=$currentVideoId pos=${p.currentPosition} — reloading media",
                            )
                            PlayerDiagnostics.logWarning(
                                TAG,
                                "Surface never drew for $currentVideoId; reloading media",
                            )
                            pendingSurfaceFirstFrameStartedAtMs = 0L
                            escalateRecovery("surface-first-frame")
                            return@launch
                        }

                        VideoSurfacePolicy.FirstFrameEscalation.GIVE_UP -> {
                            return@launch
                        }
                    }
                    attemptsSpent++
                }
            }
    }

    /**
     * Realigns the video codec with the playhead after its surface came back.
     *
     * The seek is one millisecond short of the current position on purpose: a seek that resolves to
     * the position the player already reports never reaches the code that disables the renderers,
     * so the codec keeps decoding from wherever its read-ahead had got to. While paused that can be
     * ten seconds past the playhead, and playback then shows a frozen frame until the clock catches
     * up. Exact seek parameters keep the one-millisecond step from snapping to a sync frame.
     */
    private fun resyncAfterSurfaceReattach(p: ExoPlayer) {
        val position = p.currentPosition
        if (mediaLoader?.getActiveSabrOrchestrator() != null) {
            // A SABR seek tears the session down and rebuilds it, which is far more than a surface
            // swap should cost.
            Log.w("GlideVideoLifecycle", "surfaceReattachResync skipped sabr video=$currentVideoId pos=$position")
            return
        }
        val target = VideoSurfacePolicy.resyncSeekTargetMs(position)
        Log.w(
            "GlideVideoLifecycle",
            "surfaceReattachResync video=$currentVideoId pos=$position target=$target",
        )
        p.setSeekParameters(SeekParameters.EXACT)
        p.seekTo(target)
        p.setSeekParameters(SeekParameters.CLOSEST_SYNC)
    }

    /** True when [holder] is the surface holder currently bound to the player. */
    fun ownsSurfaceHolder(holder: SurfaceHolder?): Boolean = surfaceManager?.ownsHolder(holder) == true

    fun detachVideoSurface(holder: SurfaceHolder? = null) {
        // Only the owning holder's detach clears first-frame and watchdog state; a stale
        // holder disposing after a newer surface attached must not disturb the new picture.
        val detached = surfaceManager?.detachVideoSurface(holder, player, appContext) == true
        if (detached) {
            _firstFrameVideoId.value = null
            surfaceFirstFrameWatchdog?.cancel()
            surfaceFirstFrameWatchdog = null
            pendingSurfaceFirstFrameStartedAtMs = 0L
            Log.w(
                "GlideVideoLifecycle",
                "surfaceDetached video=$currentVideoId pos=${player?.currentPosition} pwr=${player?.playWhenReady}",
            )
        }
    }

    suspend fun awaitSurfaceReady(timeoutMillis: Long = 1000) = surfaceManager?.awaitSurfaceReady(timeoutMillis) ?: false

    fun continueVideoPlaybackInBackground() {
        autoNextLog("continueVideoPlaybackInBackground")
        switchToAudioOnly()
        val p = player
        val current = GlobalPlayerState.currentVideo.value
        val state = _playerState.value
        if (current != null &&
            BackgroundHandoffPolicy.needsServiceLayerReload(
                isSameVideo = state.currentVideoId == current.id,
                hasMediaItem = p?.currentMediaItem != null,
                playbackState = p?.playbackState,
                isPrepared = state.isPrepared,
            )
        ) {
            autoNextLog("continueVideoPlaybackInBackground service-load current=${current.id}")
            playVideoFromServiceLayer(current, reason = "background-handoff-unprepared")
            return
        }
        resumePlaybackIfStalled(p)
    }

    fun handleMemoryPressure(
        trimLevel: Int,
        videoVisible: Boolean,
    ) {
        when (MemoryPressurePolicy.responseTo(trimLevel, videoVisible)) {
            MemoryPressureResponse.NONE -> {}

            MemoryPressureResponse.DROP_PRELOAD -> {
                Log.w(TAG, "Memory pressure level=$trimLevel while video is visible; dropping the preload only")
                preload.clear()
            }

            MemoryPressureResponse.RELEASE_VIDEO -> {
                releaseVideoForMemoryPressure(trimLevel)
            }
        }
    }

    private fun releaseVideoForMemoryPressure(trimLevel: Int) {
        Log.w(TAG, "Critical memory pressure level=$trimLevel; releasing video-heavy player state")
        mediaLoader?.releaseSabr()
        val p = player ?: return
        val shouldKeepPlaying = p.playWhenReady || p.isPlaying
        if (shouldKeepPlaying) {
            switchToAudioOnly()
        } else {
            if (p.mediaItemCount > 0) {
                clearedMediaRecoveryState.capture(
                    videoId = currentVideoId,
                    positionMs = p.currentPosition,
                    playWhenReady = p.playWhenReady,
                    localFilePath = currentLocalFilePath,
                )
            }
            p.stop()
            p.clearMediaItems()
        }
    }

    fun switchToAudioOnly() {
        val p = player ?: return
        autoNextLog("switchToAudioOnly")
        enterAudioOnly(p)
        resumePlaybackIfStalled(p)
        preload.schedule()
    }

    /**
     * Turns video off with a pause on leaving the app, so Play from the notification resumes audio
     * only, as background playback does (#1298). It neither resumes nor preloads: a pause fetches
     * nothing. Coming back to the app restores video as it does after background playback.
     */
    fun parkVideoForBackground() {
        val p = player ?: return
        autoNextLog("parkVideoForBackground")
        enterAudioOnly(p)
    }

    private fun enterAudioOnly(p: ExoPlayer) {
        audioOnlyMode.enter()
        setVideoTracksDisabled(true)
        p.setWakeMode(
            if (currentLocalFilePath != null) androidx.media3.common.C.WAKE_MODE_LOCAL else androidx.media3.common.C.WAKE_MODE_NETWORK,
        )
    }

    fun restoreVideoOutput() {
        val p = player ?: return
        val displayInteractive = isDisplayInteractive()
        val surfaceValid = surfaceManager?.isSurfaceValid() == true
        val canRestore =
            VideoSurfacePolicy.canRestoreVideoOutput(
                sdkInt = Build.VERSION.SDK_INT,
                isDisplayInteractive = displayInteractive,
                isSurfaceValid = surfaceValid,
                isTelevision = isTelevision(),
            )
        if (!audioOnlyMode.restore(canRestore)) {
            autoNextLog(
                "restoreVideoOutput deferred interactive=$displayInteractive surfaceValid=$surfaceValid",
            )
            return
        }
        autoNextLog("restoreVideoOutput")
        setVideoTracksDisabled(false)
        p.setWakeMode(androidx.media3.common.C.WAKE_MODE_LOCAL)
        resumePlaybackIfStalled(p)
    }

    private fun resumePlaybackIfStalled(p: Player?) {
        if (p != null && p.playWhenReady && !p.isPlaying && p.playbackState != Player.STATE_ENDED) {
            p.play()
        }
    }

    fun isInAudioOnlyMode(): Boolean = audioOnlyMode.isActive

    fun isVideoSurfaceRestorePending(): Boolean = audioOnlyMode.restorePending

    fun setSurfaceReady(ready: Boolean) {
        surfaceManager?.setSurfaceReady(ready)
        if (ready) {
            val p = player
            if (p != null && currentVideoId != null) {
                when {
                    p.currentMediaItem == null -> {
                        Log.d(TAG, "setSurfaceReady: no media item yet, reconstructing media")
                        if (!reconstructCurrentMedia(playWhenReady = p.playWhenReady)) {
                            onStreamsDenied()
                        }
                    }

                    p.playbackState == Player.STATE_IDLE -> {
                        Log.d(TAG, "setSurfaceReady: player idle, calling prepare() to recover")
                        p.prepare()
                        if (p.playWhenReady) p.play()
                    }
                }
            }
        }
    }

    // ===== Cache & Background Service =====

    fun getCacheSize(): Long = cacheManager?.getCacheSize() ?: 0L

    suspend fun clearCacheForCurrentVideo() {
        val videoId = currentVideoId ?: return
        Log.d(TAG, "Clearing $videoId from the media cache due to persistent stream errors")
        withContext(Dispatchers.IO) { cacheManager?.clearVideo(videoId) }
    }

    fun startBackgroundService(
        videoId: String,
        title: String,
        channel: String,
        thumbnail: String,
    ) = backgroundServiceManager.startService(appContext, videoId, title, channel, thumbnail)

    fun stopBackgroundService() = backgroundServiceManager.stopService(appContext)

    // ===== Bandwidth & Renderer Info =====

    fun getBandwidthEstimate(): Long = bandwidthMeter?.bitrateEstimate ?: 0L

    fun logBandwidthInfo() {
        val mbps = getBandwidthEstimate() / 1_000_000.0
        Log.d(TAG, "Bandwidth: ${"%.2f".format(mbps)} Mbps")
        // Into the in-app Diagnostics report too, so a stall's cause (throttled link vs
        // thin buffer) can be read off the report instead of guessed.
        val bufferedSec = (player?.totalBufferedDuration?.takeIf { it > 0L } ?: 0L) / 1000.0
        val posSec = (player?.currentPosition?.coerceAtLeast(0L) ?: 0L) / 1000.0
        PlayerDiagnostics.log(
            TAG,
            "rebuffer estimate=${"%.2f".format(mbps)} Mbps buffered=${"%.1f".format(bufferedSec)}s pos=${"%.1f".format(posSec)}s",
        )
    }

    fun isVideoRendererAvailable(): Boolean {
        player?.let { p ->
            if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_BUFFERING) return true
            if (p.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }) return true
            trackSelector?.currentMappedTrackInfo?.let { info ->
                for (i in 0 until info.rendererCount) {
                    if (info.getTrackGroups(i).length > 0 && p.getRendererType(i) == C.TRACK_TYPE_VIDEO) return true
                }
            }
        }
        return false
    }

    // ===== Clear & Release =====

    fun clearCurrentVideo() {
        denialReloads.cancel()
        preload.clear()
        audioOnlyMode.reset()
        setVideoTracksDisabled(false)
        updateLivePlaybackMode(isLive = false)
        mediaLoader?.releaseSabr()
        player?.stop()
        player?.clearMediaItems()
        qualityManager?.resetForNewVideo()
        currentVideoId = null
        currentVideoStream = null
        currentAudioStream = null
        currentLocalFilePath = null
        clearedMediaRecoveryState.clear()
        _playerState.value =
            _playerState.value.copy(
                isPlaying = false,
                currentVideoId = null,
                currentQuality = 0,
                currentQualityKey = null,
                bufferedPercentage = 0f,
                isBuffering = false,
                isPrepared = false,
                hasEnded = false,
                isLive = false,
                isAtLiveEdge = false,
                liveDurationMs = 0L,
            )
    }

    fun clearAll() {
        clearCurrentVideo()
        manualLoopEnabled = false
        autoplayCandidates = emptyList()
        autoplaySourceVideoId = null
        queue.clear()
        _playerState.value =
            _playerState.value.copy(
                hasNext = false,
                hasPrevious = false,
                queueTitle = null,
                queueSize = 0,
                isQueueLooping = false,
                isQueueShuffled = false,
                isLooping = globalLoopEnabled,
            )
    }

    private fun updateLiveEdgeState(player: ExoPlayer) {
        if (!currentIsLiveStream && !player.isCurrentMediaItemLive) return
        val atLiveEdge = isPlayerAtLiveEdge(player)
        if (_playerState.value.isAtLiveEdge != atLiveEdge || !_playerState.value.isLive) {
            _playerState.value =
                _playerState.value.copy(
                    isLive = true,
                    isAtLiveEdge = atLiveEdge,
                )
        }
    }

    private fun isPlayerAtLiveEdge(player: ExoPlayer): Boolean {
        if (!currentIsLiveStream && !player.isCurrentMediaItemLive) return false

        val liveOffset = player.currentLiveOffset
        if (liveOffset != C.TIME_UNSET && liveOffset > 0L) {
            return liveOffset <= PlayerConfig.LIVE_EDGE_GAP_MS + LIVE_EDGE_THRESHOLD_MS
        }

        val timeline = player.currentTimeline
        val windowIndex = player.currentMediaItemIndex
        if (!timeline.isEmpty && windowIndex >= 0 && windowIndex < timeline.windowCount) {
            val window = Timeline.Window()
            timeline.getWindow(windowIndex, window)
            val defaultPosition = window.defaultPositionMs
            if (defaultPosition != C.TIME_UNSET) {
                return player.currentPosition + LIVE_EDGE_THRESHOLD_MS >= defaultPosition
            }
        }

        val duration = player.duration
        return duration > 0L && duration != C.TIME_UNSET &&
            duration - player.currentPosition <= LIVE_EDGE_THRESHOLD_MS
    }

    fun release() {
        Log.d(TAG, "release() called")
        releaseAdvanceWakeLock()
        advanceWakeLock = null
        preload.clear()
        releaseVideoMediaSession()
        reloadGeneration.invalidate()
        autoplayGeneration.invalidate()
        pendingReloadJob?.cancel()
        pendingReloadJob = null
        denialReloads.cancel()
        currentVideoId = null
        surfaceFirstFrameWatchdog?.cancel()
        surfaceFirstFrameWatchdog = null
        mediaLoader?.releaseSabr()
        clearedMediaRecoveryState.clear()
        playbackTracker?.stop()
        audioFeaturesManager?.clearPlayer()
        buildScope.close()
        surfaceManager?.release(player)
        audioSessionAnnouncer?.detach()
        audioSessionAnnouncer = null
        diskReadAhead?.release()
        diskReadAhead = null
        qualityRungWarmer?.cancel()
        qualityRungWarmer = null
        // Persist the measured estimate so the next start seeds the ABR from the real
        // link speed instead of the default.
        val estimateToPersist = bandwidthMeter?.bitrateEstimate ?: 0L
        val persistContext = appContext
        if (estimateToPersist > 0L && persistContext != null) {
            scope.launch {
                runCatching {
                    PlayerPreferences(persistContext).setBandwidthEstimateBps(estimateToPersist)
                }
            }
        }
        player?.release()
        player = null
        trackSelector = null
        appContext = null
        cacheManager?.release()
        cacheManager = null
        _playerState.value = EnhancedPlayerState()
        Log.d(TAG, "Player released")
    }

    // ===== Error Recovery =====

    private fun reloadCurrentStream(
        preservePosition: Long?,
        reason: String,
    ) {
        val video = currentVideoStream
        if (video == null) {
            // No stream to reload is an escalation, not a silent no-op: a SABR-only,
            // manifest-only, or live load still has a session to rebuild from, and a video
            // with nothing held re-extracts.
            Log.w(TAG, "reloadCurrentStream ($reason) with no current stream for $currentVideoId; reconstructing")
            if (!reconstructCurrentMedia(playWhenReady = player?.playWhenReady ?: true, preservePosition = preservePosition)) {
                onStreamsDenied()
            }
            return
        }
        val audio = currentAudioStream ?: availableAudioStreams.firstOrNull()
        val pos = preservePosition ?: player?.currentPosition ?: 0L
        Log.d(TAG, "Reloading ${VideoCodecUtils.qualityHeightFromStream(video)}p at ${pos}ms ($reason)")
        loadMediaInternal(video, audio, pos)
    }

    /**
     * Reloads the current video at its position. The loadable target is proved before the
     * player is touched: stopping and clearing first, then discovering there is no stream to
     * load, is what left SABR-only, manifest-only, and live loads IDLE with zero media items
     * and no watchdog covering them. A video with no target escalates to re-extraction with
     * its media still in place.
     */
    private fun reloadPlaybackManager() {
        val videoId = currentVideoId
        val generation = reloadGeneration.next()
        pendingReloadJob?.cancel()
        val reloadJob =
            scope.launch {
                try {
                    delay(PlayerConfig.ERROR_RETRY_DELAY_MS)
                    if (!reloadGeneration.isCurrent(generation) || currentVideoId != videoId) {
                        Log.w(TAG, "Pending reload for $videoId superseded by $currentVideoId; dropping it")
                        return@launch
                    }

                    val pos = if (currentIsLiveStream) null else player?.currentPosition ?: 0L
                    val playWhenReady = player?.playWhenReady ?: true
                    val target =
                        ReloadTargetPolicy.decide(
                            isManualMode = qualityManager?.isAdaptiveQualityEnabled == false,
                            hasLocalFile = currentLocalFilePath != null,
                            hasCurrentStream = currentVideoStream != null,
                            currentStreamFailed =
                                currentVideoStream?.let { qualityManager?.hasStreamFailed(it.getContent()) } == true,
                            hasWorkingStream = qualityManager?.getWorkingStreams()?.isNotEmpty() == true,
                            hasManifestOrSession = hasManifestOrSession(),
                        )
                    Log.w(TAG, "Reloading $videoId at ${pos}ms via $target")
                    PlayerDiagnostics.logWarning(TAG, "Reloading $videoId at ${pos}ms via $target")
                    when (target) {
                        ReloadTargetPolicy.Target.REEXTRACT -> {
                            onStreamsDenied()
                        }

                        ReloadTargetPolicy.Target.MANUAL_STREAM -> {
                            reloadCurrentStream(pos ?: 0L, "manual-quality-reload")
                        }

                        else -> {
                            if (!reconstructCurrentMedia(playWhenReady = playWhenReady, preservePosition = pos)) {
                                onStreamsDenied()
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Error reloading", e)
                    escalateRecovery("reload-failed")
                } finally {
                    if (reloadGeneration.isCurrent(generation)) {
                        pendingReloadJob = null
                    }
                }
            }
        pendingReloadJob = reloadJob
    }

    /**
     * Climbs one rung of the recovery ladder for a video that stopped without an error worth
     * acting on. A manual pin reloads and rebuilds at its pinned height and never steps
     * down; only Auto re-extracts into a fresh stream choice.
     */
    private fun escalateRecovery(reason: String) {
        val videoId = currentVideoId ?: return
        if (isRebuildingPlayer) return
        // A live reload/rebuild rejoins at the live edge, not at the stalled
        // position the window may already have moved past.
        if (currentIsLiveStream) pendingInitialLiveEdgeSeek = true
        when (val step = recoveryBudget.nextStep()) {
            RecoveryStep.SAME_URL_RELOAD -> {
                Log.w(TAG, "Recovery ($reason) for $videoId: same-URL reload")
                PlayerDiagnostics.logWarning(TAG, "Recovery ($reason) for $videoId: same-URL reload")
                reloadPlaybackManager()
            }

            RecoveryStep.REEXTRACT -> {
                if (qualityManager?.isAdaptiveQualityEnabled == false || currentLocalFilePath != null) {
                    // Re-extraction would re-pick the quality and break a manual pin, and a
                    // local file has nothing to extract; rebuild around the same source.
                    Log.w(TAG, "Recovery ($reason) for $videoId: rebuild instead of re-extract (manual or local)")
                    PlayerDiagnostics.logWarning(TAG, "Recovery ($reason) for $videoId: rebuild instead of re-extract")
                    rebuildPlayerInPlace(reason)
                } else {
                    Log.w(TAG, "Recovery ($reason) for $videoId: re-extracting streams")
                    PlayerDiagnostics.logWarning(TAG, "Recovery ($reason) for $videoId: re-extracting streams")
                    denialReloads.onPlaybackRequested()
                    onStreamsDenied()
                }
            }

            RecoveryStep.REBUILD_PLAYER -> {
                Log.w(TAG, "Recovery ($reason) for $videoId: rebuilding player in place")
                PlayerDiagnostics.logWarning(TAG, "Recovery ($reason) for $videoId: rebuilding player in place")
                rebuildPlayerInPlace(reason)
            }

            RecoveryStep.EXHAUSTED -> {
                // A retryable error, never silence: Play starts the ladder over.
                Log.e(TAG, "Recovery ($reason) for $videoId exhausted; surfacing retryable error")
                PlayerDiagnostics.logError(TAG, "Recovery ($reason) for $videoId exhausted; surfacing retryable error")
                _playerState.value =
                    _playerState.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        error =
                            appContext
                                ?.getString(
                                    io.github.shivytyahoo.glidetube.R.string.error_all_stream_sources_failed,
                                ).orEmpty(),
                        recoveryAttempted = true,
                    )
            }
        }
    }

    /**
     * A load produced no media. Escalates up the ladder instead of leaving the player IDLE
     * in silence; posted so the failing load has unwound, and dropped if another video was
     * chosen meanwhile.
     */
    private fun onLoadProducedNoMedia(preservePosition: Long?) {
        val videoId = currentVideoId ?: return
        if (loadFailureRecoveryPending || isRebuildingPlayer) return
        if (denialReloads.isReloading(videoId)) return
        loadFailureRecoveryPending = true
        mainHandler.post {
            loadFailureRecoveryPending = false
            if (currentVideoId != videoId) return@post
            Log.w(TAG, "Load for $videoId produced no media at ${preservePosition}ms; escalating recovery")
            PlayerDiagnostics.logWarning(TAG, "Load for $videoId produced no media; escalating recovery")
            escalateRecovery("load-produced-no-media")
        }
    }

    /**
     * The wedge watchdog's report: a state with no error and no progress has held past its
     * threshold. Loads already in flight own their outcome and are left alone.
     */
    private fun onWedgedPlayback(wedge: WedgedPlaybackPolicy.Wedge) {
        val videoId = currentVideoId ?: return
        if (_playerState.value.currentVideoId != videoId) return
        if (autoplayJob?.isActive == true || denialReloads.isReloading(videoId) || pendingReloadJob?.isActive == true ||
            RefusedStreamRecovery.isSwapInFlight(videoId)
        ) {
            Log.w(TAG, "Wedged playback $wedge for $videoId while a load is in flight; leaving it to the load")
            return
        }
        Log.w(TAG, "Wedged playback $wedge for $videoId; escalating recovery")
        PlayerDiagnostics.logWarning(TAG, "Wedged playback $wedge for $videoId; escalating recovery")
        when (wedge) {
            WedgedPlaybackPolicy.Wedge.BUFFERING_WITHOUT_INTENT -> {
                // Only an audio-focus loss is restored: a viewer's own pause while buffering
                // must stay paused however long the buffer sits stuck.
                if (lastPlayWhenReadyChangeReason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                    player?.play()
                }
            }

            WedgedPlaybackPolicy.Wedge.FALSE_ENDED -> {
                if (autoplayCountdown.value.isActive) return
                escalateRecovery("false-ended")
            }

            WedgedPlaybackPolicy.Wedge.IDLE_WITH_VIDEO -> {
                if (reloadClearedMediaIfNeeded()) return
                escalateRecovery("idle-with-video")
            }

            WedgedPlaybackPolicy.Wedge.READY_FROZEN -> {
                escalateRecovery("ready-frozen")
            }

            WedgedPlaybackPolicy.Wedge.NONE -> {
                Unit
            }
        }
    }

    /**
     * Decoder failure after the in-place re-prepares are spent: shed the non-visible state
     * that holds decoder and buffer resources (the gapless preload, rung warming), then
     * rebuild the player once and retry the same video at the same position. False when the
     * retry was already spent, so the caller surfaces the decoder error as before.
     */
    private fun shedAndRebuildAfterDecoderFailure(): Boolean {
        if (decoderShedRetryUsed || currentVideoId == null || isRebuildingPlayer) return false
        decoderShedRetryUsed = true
        Log.w(TAG, "Decoder gave up for $currentVideoId; shedding preload and rebuilding player once")
        PlayerDiagnostics.logWarning(TAG, "Decoder gave up for $currentVideoId; shedding preload and rebuilding player")
        preload.clear()
        qualityRungWarmer?.cancel()
        // Posted: releasing the player inside its own error callback is not a safe stack.
        mainHandler.post { rebuildPlayerInPlace("decoder-failure") }
        return true
    }

    /** A retryable error Play can act on, never a silent wedge. */
    private fun publishRetryablePlaybackError() {
        _playerState.value =
            _playerState.value.copy(
                isPlaying = false,
                isBuffering = false,
                playWhenReady = false,
                error =
                    appContext
                        ?.getString(
                            io.github.shivytyahoo.glidetube.R.string.error_all_stream_sources_failed,
                        )
                        ?: "Playback failed. Tap Play to retry.",
                recoveryAttempted = true,
            )
    }

    /**
     * Last-resort recovery: release the wedged player instance and build a new one around the
     * same video, position, surface, queue, and quality state, instead of the singleton
     * staying wedged until the app restarts. The track selector and bandwidth meter are
     * reused, so a manual pin, subtitle choice, and audio-only state carry over.
     */
    private fun rebuildPlayerInPlace(reason: String): Boolean {
        if (isRebuildingPlayer) return false
        val context = appContext
        val oldPlayer = player
        if (context == null || oldPlayer == null) {
            // Silently returning here wedged the video for good: no player, no
            // error, and Play with nothing to act on.
            if (currentVideoId != null) {
                Log.e(TAG, "Player rebuild ($reason) impossible: context=${context != null} player=${oldPlayer != null}")
                PlayerDiagnostics.logError(TAG, "Player rebuild ($reason) impossible; surfacing retryable error")
                publishRetryablePlaybackError()
            }
            return false
        }
        isRebuildingPlayer = true
        try {
            val videoId = currentVideoId
            val positionMs = oldPlayer.currentPosition.coerceAtLeast(0L)
            val playWhenReady = oldPlayer.playWhenReady
            val repeatMode = oldPlayer.repeatMode
            Log.w(TAG, "Rebuilding player in place ($reason) for $videoId at ${positionMs}ms")
            PlayerDiagnostics.logWarning(TAG, "Rebuilding player in place ($reason) for $videoId at ${positionMs}ms")

            reloadGeneration.invalidate()
            surfaceFirstFrameWatchdog?.cancel()
            surfaceFirstFrameWatchdog = null
            pendingSurfaceFirstFrameStartedAtMs = 0L
            // The preloaded next item was appended to the old player's timeline; it does not
            // exist on the new one and must be resolved again.
            preload.clear()
            playbackTracker?.stop()
            releaseVideoMediaSession()
            mediaLoader?.releaseSabr()
            surfaceManager?.onPlayerReplaced(oldPlayer)
            audioSessionAnnouncer?.detach()
            audioSessionAnnouncer = null
            diskReadAhead?.release()
            diskReadAhead = null
            qualityRungWarmer?.cancel()
            qualityRungWarmer = null
            audioFeaturesManager?.clearPlayer()
            oldPlayer.release()
            player = null

            initializePlayer(context)
            val rebuilt = player
            if (rebuilt == null) {
                Log.e(TAG, "Player rebuild ($reason) produced no player for $videoId")
                PlayerDiagnostics.logError(TAG, "Player rebuild ($reason) produced no player; surfacing retryable error")
                publishRetryablePlaybackError()
                return false
            }
            // The sleep timer's end-of-media listener sat on the released player;
            // move it only if it was attached there (a music attachment stays).
            SleepTimerManager.replacePlayer(oldPlayer, rebuilt) { pause() }
            setupPlayerListener()
            startPlaybackTracker()
            initializeVideoMediaSession(context)
            rebuilt.repeatMode = repeatMode
            if (audioOnlyMode.isActive) {
                setVideoTracksDisabled(true)
            }
            _playerState.value =
                _playerState.value.copy(isBuffering = true, error = null, hasEnded = false)
            val loaded =
                videoId != null &&
                    reconstructCurrentMedia(
                        playWhenReady = playWhenReady,
                        preservePosition = if (currentIsLiveStream) null else positionMs.takeIf { it > 0L },
                    )
            if (!loaded && videoId != null) {
                if (qualityManager?.isAdaptiveQualityEnabled == false) {
                    // Re-extraction would re-pick the quality and break the manual pin; a
                    // retryable error keeps the pin and Play starts the ladder over.
                    Log.w(TAG, "Rebuilt player could not reload the pinned stream for $videoId")
                    _playerState.value =
                        _playerState.value.copy(
                            isPlaying = false,
                            isBuffering = false,
                            error =
                                appContext
                                    ?.getString(
                                        io.github.shivytyahoo.glidetube.R.string.error_all_stream_sources_failed,
                                    ).orEmpty(),
                            recoveryAttempted = true,
                        )
                } else {
                    Log.w(TAG, "Rebuilt player has nothing loadable for $videoId; re-extracting")
                    denialReloads.onPlaybackRequested()
                    onStreamsDenied()
                }
            }
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Player rebuild failed ($reason)", e)
            PlayerDiagnostics.logError(TAG, "Player rebuild failed ($reason): ${e.message}")
            _playerState.value =
                _playerState.value.copy(
                    isPlaying = false,
                    isBuffering = false,
                    error =
                        appContext
                            ?.getString(
                                io.github.shivytyahoo.glidetube.R.string.error_all_stream_sources_failed,
                            ).orEmpty(),
                    recoveryAttempted = true,
                )
            return false
        } finally {
            isRebuildingPlayer = false
        }
    }

    private fun attemptQualityDowngrade() {
        val newStream = qualityManager?.attemptQualityDowngrade()
        if (newStream != null) {
            currentVideoStream = newStream
            loadMediaInternal(newStream, currentAudioStream)
        } else {
            _playerState.value =
                _playerState.value.copy(
                    error =
                        appContext
                            ?.getString(io.github.shivytyahoo.glidetube.R.string.error_unable_to_play_quality_options)
                            .orEmpty(),
                    isPlaying = false,
                    isBuffering = false,
                )
            onPlaybackShutdown()
        }
    }

    private fun onPlaybackShutdown() {
        clearAutoplayCountdownInternal()
        preload.clear()
        releaseAdvanceWakeLock()
        errorHandler?.handlePlaybackShutdown(player)
    }

    /**
     * Called by [PlaybackRefocusEffect] when the player is stuck in an unrecoverable state
     * after a screen-off/on cycle (duration still 0 after all poll attempts).
     */
    fun handleRefocusStuck(videoId: String?) {
        val p = player ?: return
        if (isRecoveringStreams(videoId) || hasAbandonedPlayback()) return
        if (reloadClearedMediaIfNeeded()) {
            return
        }
        if (p.playbackState == Player.STATE_IDLE && p.mediaItemCount == 0 && currentVideoId != null) {
            Log.w(TAG, "Refocus: IDLE with no media for $currentVideoId — reconstructing")
            if (reconstructCurrentMedia(playWhenReady = true)) return
            denialReloads.onPlaybackRequested()
            onStreamsDenied()
            return
        }
        errorHandler?.handleRefocusStuck(p, videoId)
    }
}

// Backward compatibility type aliases
typealias EnhancedPlayerState = io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
typealias QualityOption = io.github.shivytyahoo.glidetube.player.state.QualityOption
typealias AudioTrackOption = io.github.shivytyahoo.glidetube.player.state.AudioTrackOption
typealias SubtitleOption = io.github.shivytyahoo.glidetube.player.state.SubtitleOption

/**
 * How long a re-attached surface may stay blank before it is treated as stuck rather than slow. A
 * first frame measured on a real device lands around 120 ms.
 */
private const val SURFACE_FIRST_FRAME_TIMEOUT_MS = 1_200L

/**
 * One-second tracker ticks of sustained smooth playback that earn the recovery ladder back.
 * Long enough that a video limping between stalls does not reset its own budget, short
 * enough that a later, unrelated stall starts from the gentle rung again.
 */
private const val SMOOTH_PLAYBACK_RESET_TICKS = 30
