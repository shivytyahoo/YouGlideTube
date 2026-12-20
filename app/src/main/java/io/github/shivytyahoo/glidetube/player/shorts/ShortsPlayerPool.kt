package io.github.shivytyahoo.glidetube.player.shorts

import android.content.Context
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import dagger.hilt.android.EntryPointAccessors
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.ShortVideo
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.player.analytics.PlaybackAnalyticsLogger
import io.github.shivytyahoo.glidetube.player.audio.AudioEffectsEntryPoint
import io.github.shivytyahoo.glidetube.player.audio.AudioSessionAnnouncer
import io.github.shivytyahoo.glidetube.player.audio.eq.EqualizerAudioProcessor
import io.github.shivytyahoo.glidetube.player.cache.PlayerCacheManager
import io.github.shivytyahoo.glidetube.player.cache.SharedPlayerCacheProvider
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import io.github.shivytyahoo.glidetube.player.config.VideoSizeCap
import io.github.shivytyahoo.glidetube.player.datasource.RefusedStreamLoadErrorPolicy
import io.github.shivytyahoo.glidetube.player.datasource.RefusedStreamRecovery
import io.github.shivytyahoo.glidetube.player.datasource.YouTubeHttpDataSource
import io.github.shivytyahoo.glidetube.player.factory.LoadControlFactory
import io.github.shivytyahoo.glidetube.player.resolver.MediaSourceBuilder
import io.github.shivytyahoo.glidetube.player.state.HdrBadgeState
import io.github.shivytyahoo.glidetube.player.state.HdrBadgeVisibility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ShortsPlayerPool — player pool for instant swipe transitions: 3 players on
 * mobile, 2 on TV.
 *
 * Architecture:
 * - ExoPlayer instances with roles: PREVIOUS, CURRENT, NEXT (mobile) — on TV
 *   the pool is CURRENT plus one neighbour, because a third 8 MB player on a
 *   2 GB box is RAM the feed and the leanback UI need more.
 * - Aggressive buffer settings (2.5s min / 15s max / 500ms playback / 1.5s rebuffer)
 * - REPEAT_MODE_ONE for looping shorts
 * - RESIZE_MODE_ZOOM for full-screen display
 * - Role rotation on swipe: no player creation/destruction, just role reassignment
 * - Pre-loading: NEXT player starts buffering before user swipes
 *
 * Lifecycle:
 * 1. initialize(context) — creates 3 players
 * 2. prepareCurrent(videoUrl, audioUrl) — loads media into CURRENT player
 * 3. prepareNext(videoUrl, audioUrl) — pre-loads NEXT player
 * 4. swipeForward() — rotates: CURRENT→PREVIOUS, NEXT→CURRENT, PREVIOUS→NEXT
 * 5. swipeBackward() — rotates: CURRENT→NEXT, PREVIOUS→CURRENT, NEXT→PREVIOUS
 * 6. release() — destroys all players
 */
@OptIn(UnstableApi::class)
class ShortsPlayerPool private constructor() {
    companion object {
        private const val SESSION_ID = "flow_shorts_session"
        private const val TAG = "ShortsPlayerPool"
        private const val POOL_SIZE = 3
        private const val WATCHDOG_TICK_MS = 1_000L
        private const val FRAME_FROZEN_MS = 2_500L

        @Volatile
        private var instance: ShortsPlayerPool? = null

        fun getInstance(): ShortsPlayerPool =
            instance ?: synchronized(this) {
                instance ?: ShortsPlayerPool().also { instance = it }
            }
    }

    private val players = arrayOfNulls<ExoPlayer>(POOL_SIZE)
    private val playerVideoIds = arrayOfNulls<String>(POOL_SIZE)

    /**
     * How many of the three slots this session uses: 2 on TV, 3 elsewhere.
     * The arrays stay sized for 3 — only the live count changes, so the slot
     * math below reads this instead of [POOL_SIZE].
     */
    private var effectivePoolSize: Int = POOL_SIZE

    /** The live pool size for this session: 2 on TV, 3 on mobile. */
    fun poolSize(): Int = effectivePoolSize

    // Tracks which content index (absolute position in the list) currently owns this player slot
    private val playerOwnerIndices = arrayOfNulls<Int>(POOL_SIZE)

    // Track the last video and audio URLs per slot so we can hot-swap audio/quality
    private val playerVideoUrls = arrayOfNulls<String>(POOL_SIZE)
    private val playerAudioUrls = arrayOfNulls<String?>(POOL_SIZE)

    private val playerVideoManifests = arrayOfNulls<String?>(POOL_SIZE)
    private val playerAudioManifests = arrayOfNulls<String?>(POOL_SIZE)

    // Slots whose player errored and went IDLE. They still own their short, so without this
    // mark a swipe back would "resume" a dead player and the reel would stay frozen.
    private val playerFailed = BooleanArray(POOL_SIZE)

    // Whether the slot's current media has rendered a frame onto a surface since it
    // was prepared/activated. A preloaded reel can reach READY and even play audio
    // with its video decoder bound to the previous page's surface (or none): the
    // picture stays frozen while sound runs, and the stall watchdog never fired
    // because position kept advancing. This flag is what that watchdog reads now.
    private val playerFirstFrameRendered = BooleanArray(POOL_SIZE)

    private val _surfaceReattachGeneration = MutableStateFlow(0)

    /** Bumped when the active reel plays without a rendered frame: the page rebinds its surface. */
    val surfaceReattachGeneration: StateFlow<Int> = _surfaceReattachGeneration.asStateFlow()
    private var watchdogFrameStuckSinceMs = 0L
    private var watchdogReattachGeneration = -1

    private val _playbackErrors = MutableSharedFlow<ShortsPlaybackError>(extraBufferCapacity = 4)

    /** Player failures, attributed to the slot's owner. The pager re-resolves and reloads. */
    val playbackErrors: SharedFlow<ShortsPlaybackError> = _playbackErrors.asSharedFlow()

    private val equalizers = arrayOfNulls<EqualizerAudioProcessor>(POOL_SIZE)
    private val audioSessionAnnouncers = arrayOfNulls<AudioSessionAnnouncer>(POOL_SIZE)
    private var equalizerScope: CoroutineScope? = null

    private var isInitialized = false
    private var dataSourceFactory: DataSource.Factory? = null

    /**
     * One session for the whole pool, re-pointed at the active player on every settle, so headset
     * and Bluetooth buttons reach the reel on screen. A session per page used to be built and torn
     * down on every swipe.
     */
    private var mediaSession: MediaSession? = null

    private var activeIndex: Int = -1
    private var activeVideoId: String? = null

    // Stall watchdog: one recovery per settle. The settle generation moves only when
    // a different reel becomes active, so swiping away and back earns a fresh one.
    private var settleGeneration = 0
    private var watchdogRecoveredGeneration = -1
    private var watchdogJob: kotlinx.coroutines.Job? = null
    private var watchdogStuckSinceMs = 0L
    private var watchdogLastPositionMs = Long.MIN_VALUE
    private var watchdogLastKey: Pair<Int, String?>? = null

    private val _ownershipGeneration = MutableStateFlow(0)
    val ownershipGeneration: StateFlow<Int> = _ownershipGeneration.asStateFlow()

    private fun bumpOwnership() {
        _ownershipGeneration.value += 1
    }

    private var hostToken: Long = 0L
    private var nextHostToken: Long = 1L

    fun acquireHost(): Long = nextHostToken++.also { hostToken = it }

    fun releaseIfHost(token: Long) {
        if (token != hostToken) return
        release()
    }

    /**
     * Reads through the shared media cache once it exists.
     *
     * Without it every loop of a REPEAT_MODE_ONE short and every swipe back re-downloaded the
     * whole file — the main video player has read through [SharedPlayerCacheProvider] all along,
     * and this pool was the one playback path that did not.
     *
     * Null until the cache has been opened, which cannot happen here: [initialize] runs on the main
     * thread and opening the cache touches SQLite and the filesystem.
     */
    @Volatile
    private var cachedDataSourceFactory: DataSource.Factory? = null

    private var poolScope: CoroutineScope? = null
    private var preferredAudioLanguage: String = "original"
    private var shortsPlaybackMode: String = "loop"
    private var basePlaybackSpeed: Float = 1f

    private val preferenceObservers = ShortsPreferenceObservers()

    private val _currentVideoId = MutableStateFlow<String?>(null)
    val currentVideoId: StateFlow<String?> = _currentVideoId.asStateFlow()

    private val _currentVideo = MutableStateFlow<ShortVideo?>(null)
    val currentVideo: StateFlow<ShortVideo?> = _currentVideo.asStateFlow()

    // Lives with the pool singleton, like the manager's scope: release() only clears the badge,
    // so a later Shorts session can show one again without rebuilding the holder.
    private val hdrBadgeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * The HDR badge for the active Short: it shows briefly when an HDR Short starts playing,
     * then hides on its own. The pool never had a badge signal of its own, so this reads the
     * active player's selected video track the same way the watch player does.
     */
    private val hdrBadgeVisibility = HdrBadgeVisibility(hdrBadgeScope)

    /** The badge to render for the active Short, or [HdrBadgeState.NONE] while hidden. */
    val hdrBadgeState: StateFlow<HdrBadgeState> get() = hdrBadgeVisibility.shownBadge

    private var hdrBadgeVideoId: String? = null
    private var hdrBadgePrefJob: kotlinx.coroutines.Job? = null

    fun setCurrentVideo(video: ShortVideo?) {
        _currentVideo.value = video
    }

    fun isPlaying(): Boolean = findActivePlayer()?.isPlaying == true

    /**
     * The playing reel's frame aspect, or null before the first frame reports a size.
     *
     * Measured rather than assumed 9:16: reels are only *mostly* portrait, and handing a
     * Picture-in-Picture window the wrong ratio letterboxes it for the whole session.
     */
    fun activeVideoAspectRatio(): Float? =
        findActivePlayer()
            ?.videoSize
            ?.takeIf { it.width > 0 && it.height > 0 }
            ?.let { it.width.toFloat() / it.height.toFloat() }

    // INITIALIZATION

    /**
     * Creates the pool: 2 players on TV, 3 elsewhere. [tvMode] forces the
     * choice — the TV Shorts screen passes its D-pad flag — and null (the
     * default) detects the form factor from [context], so existing callers
     * need no change.
     */
    fun initialize(
        context: Context,
        tvMode: Boolean? = null,
    ) {
        if (isInitialized) return

        effectivePoolSize = TvMemoryPolicy.shortsPoolSize(tvMode ?: TvMemoryPolicy.isTv(context))
        val appContext = context.applicationContext
        Log.d(TAG, "Initializing $effectivePoolSize-player pool for Shorts")
        // Refused URLs swap to a replacement file mid-playback, as in the main player: a gated
        // Shorts stream used to error the pooled player to IDLE and freeze the reel for good.
        dataSourceFactory =
            RefusedStreamRecovery.wrap(DefaultDataSource.Factory(appContext, YouTubeHttpDataSource.Factory()))
        attachSharedCache(appContext)
        val preferences = PlayerPreferences(appContext)
        preferenceObservers.start(
            preferredAudioLanguage = preferences.preferredAudioLanguage,
            playbackMode = preferences.shortsPlaybackMode,
            playbackSpeed = preferences.shortsPlaybackSpeed,
            onPreferredAudioLanguage = { language ->
                preferredAudioLanguage = language
                updateTrackSelectors(language)
            },
            onPlaybackMode = { mode ->
                shortsPlaybackMode = mode
                Log.d(TAG, "Shorts playback mode changed to: $mode")
            },
            onPlaybackSpeed = { speed ->
                setBasePlaybackSpeed(speed)
            },
        )
        // hdrBadgeScope, not poolScope: poolScope only exists while the shared cache
        // is still opening, so when the cache already existed this observer never ran
        // and the badge ignored the preference for the whole session.
        hdrBadgePrefJob?.cancel()
        hdrBadgePrefJob =
            hdrBadgeScope.launch {
                preferences.showHdrBadge.collect { hdrBadgeVisibility.setEnabled(it) }
            }
        startStallWatchdog()

        val effects = EntryPointAccessors.fromApplication(appContext, AudioEffectsEntryPoint::class.java)
        val equalizerSpec = effects.equalizerRepository().processingSpec
        equalizerScope =
            CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scope ->
                scope.launch { equalizerSpec.collect { spec -> equalizers.forEach { it?.setSpec(spec) } } }
            }

        try {
            for (i in 0 until effectivePoolSize) {
                val equalizer = EqualizerAudioProcessor().also { it.setSpec(equalizerSpec.value) }
                equalizers[i] = equalizer
                players[i] =
                    createShortsPlayer(appContext, equalizer, i).also {
                        audioSessionAnnouncers[i] =
                            AudioSessionAnnouncer(effects.audioSessionRegistry(), AudioEffect.CONTENT_TYPE_MOVIE)
                                .apply { attach(it) }
                    }
                playerOwnerIndices[i] = null
                playerVideoIds[i] = null
            }
            mediaSession = createMediaSession(appContext, players[0]!!)
            isInitialized = true
            Log.d(TAG, "Player pool initialized with $effectivePoolSize players")
        } catch (error: Throwable) {
            release()
            throw error
        }
    }

    /**
     * Points playback at the shared media cache, opening it off the main thread if some other
     * player has not already. Until that completes the pool keeps streaming uncached, so a cold
     * cache delays the benefit rather than the first frame.
     */
    private fun attachSharedCache(appContext: Context) {
        SharedPlayerCacheProvider.existing()?.let {
            cachedDataSourceFactory = buildCachedFactory(appContext, it)
            return
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { poolScope = it }
        scope.launch {
            runCatching {
                PlayerCacheManager.preload(appContext)
                SharedPlayerCacheProvider.existing()
            }.onSuccess { cache ->
                if (cache != null) {
                    cachedDataSourceFactory = buildCachedFactory(appContext, cache)
                    Log.d(TAG, "Shorts playback now reads through the shared media cache")
                }
            }.onFailure { Log.w(TAG, "Shared cache unavailable; Shorts will stream uncached", it) }
        }
    }

    private fun buildCachedFactory(
        appContext: Context,
        cache: Cache,
    ): DataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(
                RefusedStreamRecovery.wrap(DefaultDataSource.Factory(appContext, YouTubeHttpDataSource.Factory())),
            ).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private fun createMediaSession(
        context: Context,
        player: ExoPlayer,
    ): MediaSession? =
        try {
            MediaSession
                .Builder(context, player)
                .setId(SESSION_ID)
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "Shorts MediaSession unavailable; media buttons will not reach the reel", e)
            null
        }

    private fun updateTrackSelectors(language: String) {
        players.filterNotNull().forEach { player ->
            val trackSelector = player.trackSelector as? DefaultTrackSelector
            trackSelector?.let { selector ->
                val builder = selector.buildUponParameters()
                builder.setPreferredAudioLanguage(language.takeUnless { it == "original" || it.isBlank() })
                selector.setParameters(builder)
            }
        }
    }

    private fun createShortsPlayer(
        context: Context,
        equalizer: EqualizerAudioProcessor,
        slot: Int,
    ): ExoPlayer {
        // The device cap is landscape; a Short is portrait, so its axes swap.
        val (maxVideoWidth, maxVideoHeight) = VideoSizeCap.forDevice(context).let { it.maxHeight to it.maxWidth }

        val loadControl = LoadControlFactory.forShorts()

        val trackSelector =
            DefaultTrackSelector(
                context,
                AdaptiveTrackSelection.Factory(),
            ).apply {
                val builder =
                    buildUponParameters()
                        .setPreferredVideoMimeTypes(*PlayerConfig.PREFERRED_VIDEO_MIME_TYPES)
                        .setAllowVideoMixedMimeTypeAdaptiveness(true)
                        .setAllowMultipleAdaptiveSelections(false)
                        .setPreferredAudioMimeTypes(androidx.media3.common.MimeTypes.AUDIO_AAC)
                        .setForceHighestSupportedBitrate(false)
                        .setViewportSizeToPhysicalDisplaySize(context, true)
                        .setMaxVideoSize(maxVideoWidth, maxVideoHeight)

                if (preferredAudioLanguage != "original" && preferredAudioLanguage.isNotEmpty()) {
                    builder.setPreferredAudioLanguage(preferredAudioLanguage)
                }

                setParameters(builder.build())
            }

        // One processor per pooled player: they are all live at once and each keeps its own filter history.
        val renderersFactory =
            object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink =
                    DefaultAudioSink
                        .Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(arrayOf(equalizer))
                        .build()
            }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                .setEnableDecoderFallback(true)
                .experimentalSetEnableMediaCodecVideoRendererPrewarming(true)

        val player =
            ExoPlayer
                .Builder(context, renderersFactory)
                .setTrackSelector(trackSelector)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .setUsage(C.USAGE_MEDIA)
                        .build(),
                    false,
                ).setHandleAudioBecomingNoisy(true)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory!!))
                .build()
        return player
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = false
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                addAnalyticsListener(PlaybackAnalyticsLogger(TAG, videoIdProvider = { playerVideoIds[slot] }))
                addListener(
                    object : Player.Listener {
                        override fun onRenderedFirstFrame() {
                            playerFirstFrameRendered[slot] = true
                            ShortsStartupTrace.onFirstFrame(playerVideoIds[slot])
                        }

                        override fun onPositionDiscontinuity(
                            oldPosition: Player.PositionInfo,
                            newPosition: Player.PositionInfo,
                            reason: Int,
                        ) {
                            // Loop restart: audio wraps to zero but the video decoder
                            // can stay on the last frame. Mark the slot frameless so
                            // the frame watchdog watches the replay, and seek to zero
                            // explicitly to flush the decoder onto the surface.
                            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
                                player.repeatMode == Player.REPEAT_MODE_ONE
                            ) {
                                playerFirstFrameRendered[slot] = false
                                Log.w(TAG, "Shorts loop restart: ${playerVideoIds[slot]} flushing decoder to frame zero")
                                player.seekTo(0L)
                            }
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            ShortsStartupTrace.onState(
                                playerVideoIds[slot],
                                when (playbackState) {
                                    Player.STATE_IDLE -> "IDLE"
                                    Player.STATE_BUFFERING -> "BUFFERING"
                                    Player.STATE_READY -> "READY"
                                    else -> "ENDED"
                                },
                            )
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            // Attribute to the slot's owner, not the visible reel: a preloaded
                            // neighbour can error while another short is on screen, and recovery
                            // must reload the short that actually failed.
                            val ownerIndex = playerOwnerIndices[slot]
                            val ownerVideoId = playerVideoIds[slot]
                            ShortsStartupTrace.onState(ownerVideoId, "ERROR ${error.errorCodeName}: ${error.message}")
                            if (ownerIndex == null || ownerVideoId == null) return
                            playerFailed[slot] = true
                            _playbackErrors.tryEmit(
                                ShortsPlaybackError(
                                    index = ownerIndex,
                                    videoId = ownerVideoId,
                                    errorCode = error.errorCode,
                                    positionMs = player.currentPosition.coerceAtLeast(0L),
                                ),
                            )
                        }

                        override fun onTracksChanged(tracks: Tracks) {
                            refreshShortsHdrBadge(player)
                        }

                        override fun onVideoSizeChanged(videoSize: VideoSize) {
                            refreshShortsHdrBadge(player)
                        }

                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            if (player === findActivePlayer()) hdrBadgeVisibility.onPlayingChanged(isPlaying)
                        }
                    },
                )
            }
    }

    /**
     * Re-reads the badge off the active Short's selected video track, the same way the watch
     * player does. A preloaded neighbour reporting its own tracks is ignored: only the player
     * on screen may show a badge.
     */
    private fun refreshShortsHdrBadge(changedPlayer: ExoPlayer) {
        if (changedPlayer !== findActivePlayer()) return
        hdrBadgeVisibility.onBadgeStateChanged(
            HdrBadgeState.fromFormat(changedPlayer.videoFormat),
            changedPlayer.isPlaying,
        )
    }

    // PLAYER ACCESS

    /**
     * The player a page should bind its `PlayerView` to.
     *
     * Deliberately returns the slot before any media is loaded: the surface has to be attached to
     * the ExoPlayer instance ahead of [prepare] or the first frame arrives with nowhere to go. It
     * refuses only when the slot currently belongs to a *different* index, which is what used to
     * hand a mid-fling page the still-playing previous short.
     *
     * Callers must re-read this when [ownershipGeneration] changes.
     */
    fun playerForAttach(
        index: Int,
        videoId: String,
    ): ExoPlayer? {
        if (!isInitialized || index < 0) return null
        val slot = ShortsSlotRules.slotFor(index, effectivePoolSize)
        if (!ShortsSlotRules.canAttach(playerOwnerIndices[slot], playerVideoIds[slot], index, videoId)) return null
        return players[slot]
    }

    /**
     * The player that actually holds this index's media, or null while the slot is unprepared or
     * owned by someone else. Everything that reads playback state or issues a command uses this, so
     * a control can never land on a short the user is not looking at.
     */
    fun ownedPlayer(
        index: Int,
        videoId: String?,
    ): ExoPlayer? {
        if (!isInitialized || index < 0 || videoId == null) return null
        val slot = ShortsSlotRules.slotFor(index, effectivePoolSize)
        if (!ShortsSlotRules.isOwnedBy(playerOwnerIndices[slot], playerVideoIds[slot], index, videoId)) return null
        return players[slot]
    }

    fun getVideoUrlForIndex(
        index: Int,
        videoId: String,
    ): String? {
        if (ownedPlayer(index, videoId) == null) return null
        return playerVideoUrls[ShortsSlotRules.slotFor(index, effectivePoolSize)]
    }

    // MEDIA LOADING

    /**
     * Prepare the player for a specific index with video + audio streams.
     * @param index The absolute list position of the video
     * @param shouldPlay If true, starts playback immediately (for current item). If false, just buffers (for next/prev).
     */
    fun prepare(
        index: Int,
        videoId: String,
        videoUrl: String,
        audioUrl: String?,
        shouldPlay: Boolean,
        videoDashManifest: String? = null,
        audioDashManifest: String? = null,
        startPositionMs: Long = 0L,
    ) {
        if (!isInitialized || index < 0) return
        val slot = index % effectivePoolSize
        val player = players[slot] ?: return

        val isSameVideo = playerVideoIds[slot] == videoId && playerOwnerIndices[slot] == index
        val urlsChanged =
            playerVideoUrls[slot] != videoUrl ||
                playerAudioUrls[slot] != audioUrl ||
                playerVideoManifests[slot] != videoDashManifest ||
                playerAudioManifests[slot] != audioDashManifest
        val reloadSameVideo =
            isSameVideo &&
                ShortsRecoveryPolicy.shouldReloadSameVideo(
                    failed = playerFailed[slot],
                    hasPlayerError = player.playerError != null,
                    isIdle = player.playbackState == Player.STATE_IDLE,
                    urlsChanged = urlsChanged,
                )

        if (isSameVideo && !reloadSameVideo) {
            if (shouldPlay && !player.isPlaying) {
                Log.d(TAG, "Player at index $index (slot $slot) already prepared. Resuming.")
                activatePlayer(index, videoId)
            }
            return
        }

        // A reload of the same short resumes where it froze; a new short starts at the top
        // unless the caller asked for a position.
        val effectiveStartMs =
            when {
                startPositionMs > 0L -> startPositionMs
                isSameVideo -> player.currentPosition.coerceAtLeast(0L)
                else -> 0L
            }

        Log.d(TAG, "Preparing player at index $index (slot $slot) for video $videoId. AutoPlay: $shouldPlay")

        // Stop any previous playback in this slot
        player.stop()
        player.clearMediaItems()

        // Update ownership
        playerOwnerIndices[slot] = index
        playerVideoIds[slot] = videoId
        playerVideoUrls[slot] = videoUrl
        playerAudioUrls[slot] = audioUrl
        playerVideoManifests[slot] = videoDashManifest
        playerAudioManifests[slot] = audioDashManifest
        playerFailed[slot] = false
        playerFirstFrameRendered[slot] = false
        RefusedStreamRecovery.register(videoId, listOf(videoUrl, audioUrl))
        bumpOwnership()

        // Load media
        if (shouldPlay) ShortsStartupTrace.onPrepared(videoId)
        preparePlayerInternal(player, videoUrl, audioUrl, videoDashManifest, audioDashManifest)
        if (effectiveStartMs > 0L) player.seekTo(effectiveStartMs)

        // Set playback state
        player.setPlaybackSpeed(basePlaybackSpeed)
        player.playWhenReady = shouldPlay
        // Set repeat mode based on playback preference: "loop" → REPEAT_MODE_ONE, "auto_next" → REPEAT_MODE_OFF
        player.repeatMode = if (shortsPlaybackMode == "loop") Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

        if (shouldPlay) {
            _currentVideoId.value = videoId

            player.setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
        } else {
            player.setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                false,
            )
        }
    }

    /**
     * Activates the player holding [videoId] at [index] (play) and pauses all others.
     * Call this when a page settles.
     */
    fun activatePlayer(
        index: Int,
        videoId: String,
    ) {
        if (!isInitialized) return
        val activeSlot = index % effectivePoolSize

        if (activeIndex != index || activeVideoId != videoId) settleGeneration++
        activeIndex = index
        activeVideoId = videoId

        for (i in 0 until effectivePoolSize) {
            val player = players[i] ?: continue
            val isTarget = (i == activeSlot)

            if (isTarget) {
                if (ShortsSlotRules.isOwnedBy(playerOwnerIndices[i], playerVideoIds[i], index, videoId)) {
                    // Preload handoff: a reel that buffered (or rendered its first
                    // frame) before this page's surface attached can play audio over
                    // a frozen picture. A same-position seek flushes the decoder
                    // onto the surface now attached, without moving playback.
                    if (!playerFirstFrameRendered[i] && player.playbackState == Player.STATE_READY) {
                        player.seekTo(player.currentPosition.coerceAtLeast(0L))
                    }
                    player.playWhenReady = true
                    player.setPlaybackSpeed(basePlaybackSpeed)
                    player.setAudioAttributes(
                        AudioAttributes
                            .Builder()
                            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                            .setUsage(C.USAGE_MEDIA)
                            .build(),
                        true,
                    )
                    _currentVideoId.value = playerVideoIds[i]
                } else {
                    // The slot still holds another short until prepare() swaps it; it must not play meanwhile.
                    player.playWhenReady = false
                    _currentVideoId.value = null
                }
            } else {
                player.playWhenReady = false
            }
        }
        players[activeSlot]?.let { active ->
            mediaSession?.takeIf { it.player !== active }?.setPlayer(active)
        }
        // A new Short starts with no badge; the settled player's own track reports decide
        // whether one shows, briefly, once it is playing.
        if (hdrBadgeVideoId != videoId) {
            hdrBadgeVideoId = videoId
            hdrBadgeVisibility.onVideoChanged()
        }
        findActivePlayer()?.let { refreshShortsHdrBadge(it) }
    }

    /**
     * Notices the active reel stopped without an error — buffering forever or READY
     * with a frozen position — and hands it to the same re-resolve/reload path a
     * player error takes, once per settle. Without this a wedged reel stayed frozen
     * until the viewer swiped away and back.
     */
    private fun startStallWatchdog() {
        watchdogJob?.cancel()
        watchdogStuckSinceMs = 0L
        watchdogLastPositionMs = Long.MIN_VALUE
        watchdogLastKey = null
        watchdogJob =
            hdrBadgeScope.launch {
                while (true) {
                    kotlinx.coroutines.delay(WATCHDOG_TICK_MS)
                    if (!isInitialized) continue
                    val player = findActivePlayer() ?: continue
                    val videoId = activeVideoId ?: continue
                    val key = activeIndex to videoId
                    val positionMs = player.currentPosition.coerceAtLeast(0L)
                    val nowMs = android.os.SystemClock.elapsedRealtime()
                    // Frozen picture, live audio: playing and advancing, but no frame
                    // has rendered since this reel settled. First ask the page to
                    // rebind its surface; if that does not produce a frame, fall
                    // through to the same re-resolve/reload recovery as a stall.
                    val slot = ShortsSlotRules.slotFor(activeIndex, effectivePoolSize)
                    val frameFrozen =
                        player.playWhenReady &&
                            player.playbackState == Player.STATE_READY &&
                            !playerFirstFrameRendered[slot]
                    if (!frameFrozen || key != watchdogLastKey) {
                        watchdogFrameStuckSinceMs = if (frameFrozen) nowMs else 0L
                    } else if (watchdogFrameStuckSinceMs == 0L) {
                        watchdogFrameStuckSinceMs = nowMs
                    }
                    if (frameFrozen && nowMs - watchdogFrameStuckSinceMs >= FRAME_FROZEN_MS) {
                        if (watchdogReattachGeneration != settleGeneration) {
                            watchdogReattachGeneration = settleGeneration
                            watchdogFrameStuckSinceMs = nowMs
                            Log.w(TAG, "Shorts frame watchdog: $videoId playing without a rendered frame; rebinding surface")
                            _surfaceReattachGeneration.value += 1
                            // Flush the decoder onto the rebound surface.
                            player.seekTo(positionMs)
                            continue
                        }
                        if (watchdogRecoveredGeneration != settleGeneration &&
                            !RefusedStreamRecovery.isSwapInFlight(videoId)
                        ) {
                            watchdogRecoveredGeneration = settleGeneration
                            playerFailed[slot] = true
                            Log.w(TAG, "Shorts frame watchdog: $videoId still frameless after rebind; re-resolving")
                            _playbackErrors.tryEmit(
                                ShortsPlaybackError(
                                    index = activeIndex,
                                    videoId = videoId,
                                    errorCode = PlaybackException.ERROR_CODE_TIMEOUT,
                                    positionMs = positionMs,
                                ),
                            )
                            continue
                        }
                    }
                    val stuck =
                        player.playWhenReady &&
                            !player.isPlaying &&
                            (
                                player.playbackState == Player.STATE_BUFFERING ||
                                    player.playbackState == Player.STATE_READY
                            )
                    if (!stuck || key != watchdogLastKey || positionMs != watchdogLastPositionMs) {
                        watchdogLastKey = key
                        watchdogLastPositionMs = positionMs
                        watchdogStuckSinceMs = if (stuck) nowMs else 0L
                        continue
                    }
                    if (watchdogStuckSinceMs == 0L) watchdogStuckSinceMs = nowMs
                    val generation = settleGeneration
                    if (!ShortsRecoveryPolicy.isStalled(
                            playbackState = player.playbackState,
                            playWhenReady = player.playWhenReady,
                            isPlaying = player.isPlaying,
                            stuckForMs = nowMs - watchdogStuckSinceMs,
                            swapInFlight = RefusedStreamRecovery.isSwapInFlight(videoId),
                            alreadyRecoveredThisSettle = watchdogRecoveredGeneration == generation,
                        )
                    ) {
                        continue
                    }
                    watchdogRecoveredGeneration = generation
                    // Mark failed so the recovery prepare reloads the slot instead of
                    // resuming the wedged player.
                    playerFailed[slot] = true
                    Log.w(TAG, "Shorts stall watchdog: $videoId stuck at ${positionMs}ms state=${player.playbackState}; re-resolving")
                    _playbackErrors.tryEmit(
                        ShortsPlaybackError(
                            index = activeIndex,
                            videoId = videoId,
                            errorCode = PlaybackException.ERROR_CODE_TIMEOUT,
                            positionMs = positionMs,
                        ),
                    )
                }
            }
    }

    fun releaseUnusedPlayers(currentIndex: Int) {
        if (!isInitialized) return

        var released = false
        for (i in 0 until effectivePoolSize) {
            val ownerIndex = playerOwnerIndices[i] ?: continue
            if (ShortsSlotRules.shouldRelease(ownerIndex, currentIndex)) {
                Log.d(TAG, "Releasing stale player slot $i (owned by index $ownerIndex, current is $currentIndex)")
                players[i]?.stop()
                players[i]?.clearMediaItems()
                playerVideoIds[i]?.let { ShortsStartupTrace.forget(it) }
                playerOwnerIndices[i] = null
                playerVideoIds[i] = null
                playerVideoUrls[i] = null
                playerAudioUrls[i] = null
                playerVideoManifests[i] = null
                playerAudioManifests[i] = null
                playerFailed[i] = false
                playerFirstFrameRendered[i] = false
                released = true
            }
        }
        if (released) bumpOwnership()
    }

    /**
     * Hot-swap the audio track for an already-prepared player slot, keeping the same video URL.
     * Used for the Shorts audio track selector.
     */
    fun reloadWithAudioUrl(
        index: Int,
        videoId: String,
        newAudioUrl: String?,
        newAudioDashManifest: String? = null,
    ) {
        if (!isInitialized || index < 0) return
        val slot = index % effectivePoolSize
        val player = players[slot] ?: return
        if (playerOwnerIndices[slot] != index || playerVideoIds[slot] != videoId) return

        val videoUrl = playerVideoUrls[slot] ?: return
        val wasPlaying = player.isPlaying || player.playWhenReady

        player.stop()
        player.clearMediaItems()
        playerAudioUrls[slot] = newAudioUrl
        playerAudioManifests[slot] = newAudioDashManifest
        playerFailed[slot] = false
        playerFirstFrameRendered[slot] = false
        RefusedStreamRecovery.register(videoId, listOf(videoUrl, newAudioUrl))

        preparePlayerInternal(player, videoUrl, newAudioUrl, playerVideoManifests[slot], newAudioDashManifest)
        player.setPlaybackSpeed(basePlaybackSpeed)
        player.playWhenReady = wasPlaying
        player.repeatMode = if (shortsPlaybackMode == "loop") Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    /**
     * Hot-swap the video quality (URL) for an already-prepared player slot.
     * Used for the Shorts quality selector.
     */
    fun reloadWithVideoUrl(
        index: Int,
        videoId: String,
        newVideoUrl: String,
        newVideoDashManifest: String? = null,
    ) {
        if (!isInitialized || index < 0) return
        val slot = index % effectivePoolSize
        val player = players[slot] ?: return
        if (playerOwnerIndices[slot] != index || playerVideoIds[slot] != videoId) return

        val wasPlaying = player.isPlaying || player.playWhenReady
        val position = player.currentPosition

        player.stop()
        player.clearMediaItems()
        playerVideoUrls[slot] = newVideoUrl
        playerVideoManifests[slot] = newVideoDashManifest
        playerFailed[slot] = false
        playerFirstFrameRendered[slot] = false

        val audioUrl = playerAudioUrls[slot]
        RefusedStreamRecovery.register(videoId, listOf(newVideoUrl, audioUrl))
        preparePlayerInternal(player, newVideoUrl, audioUrl, newVideoDashManifest, playerAudioManifests[slot])
        player.setPlaybackSpeed(basePlaybackSpeed)
        player.playWhenReady = wasPlaying
        player.seekTo(position)
        player.repeatMode = if (shortsPlaybackMode == "loop") Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    private fun preparePlayerInternal(
        player: ExoPlayer,
        videoUrl: String,
        audioUrl: String?,
        videoDashManifest: String?,
        audioDashManifest: String?,
    ) {
        val factory = cachedDataSourceFactory ?: dataSourceFactory ?: return

        if (audioUrl != null && audioUrl != videoUrl) {
            val videoSource = mediaSourceFor(factory, videoUrl, videoDashManifest)
            val audioSource = mediaSourceFor(factory, audioUrl, audioDashManifest)
            val mergingSource = MergingMediaSource(true, true, videoSource, audioSource)
            player.setMediaSource(mergingSource)
        } else {
            player.setMediaSource(mediaSourceFor(factory, videoUrl, videoDashManifest))
        }

        player.prepare()
        player.setPlaybackSpeed(basePlaybackSpeed)
    }

    private fun mediaSourceFor(
        factory: DataSource.Factory,
        url: String,
        dashManifest: String?,
    ): MediaSource {
        if (dashManifest != null) {
            runCatching {
                return MediaSourceBuilder.buildDashSource(factory, dashManifest, Uri.parse(url))
            }.onFailure { Log.w(TAG, "Generated DASH manifest rejected, falling back to progressive: ${it.message}") }
        }
        return ProgressiveMediaSource
            .Factory(factory)
            .setLoadErrorHandlingPolicy(RefusedStreamLoadErrorPolicy())
            .createMediaSource(MediaItem.fromUri(url))
    }

    /**
     * Warms the first [maxBytes] of a stream into the shared cache, so a swipe onto it
     * starts from disk instead of the network. No-op while the cache is not attached.
     * Works for DASH reels too: the generated manifest's segments are byte ranges of the
     * same URL, which the player reads through this same cache. Callers resolve first
     * (which the stream cache reuses at prepare time), so the warmed URL is the same one
     * playback will read.
     */
    suspend fun warmAhead(
        videoId: String,
        videoUrl: String,
        maxBytes: Long = 8_000_000L,
    ) {
        // Registered before warming so a refusal here demotes the client and swaps to a
        // replacement instead of warming nothing and leaving the reel to freeze on arrival.
        RefusedStreamRecovery.register(videoId, listOf(videoUrl))
        val dataSource =
            (cachedDataSourceFactory as? CacheDataSource.Factory)?.createDataSource() ?: return
        runCatching {
            withContext(Dispatchers.IO) {
                CacheWriter(
                    dataSource,
                    DataSpec(Uri.parse(videoUrl), 0, maxBytes),
                    null,
                    null,
                ).cache()
            }
        }.onFailure { Log.d(TAG, "Ahead warm failed: ${it.javaClass.simpleName}") }
    }

    // PLAYBACK CONTROL

    /**
     * The player for [activeIndex], or null when the active page's media has not loaded yet.
     *
     * Returning null is the point: a command issued during that window is dropped rather than
     * applied to whichever slot happened to still hold the previous short's id.
     */
    private fun findActivePlayer(): ExoPlayer? = ownedPlayer(activeIndex, activeVideoId)

    /**
     * A tap on a frozen reel asks the pager to re-resolve and reload it. Setting playWhenReady
     * on an errored IDLE player plays nothing, so the tap used to do nothing at all.
     */
    private fun requestActiveRecoveryIfFailed(): Boolean {
        val player = findActivePlayer() ?: return false
        val slot = ShortsSlotRules.slotFor(activeIndex, effectivePoolSize)
        if (!playerFailed[slot] && player.playerError == null) return false
        val videoId = activeVideoId ?: return false
        _playbackErrors.tryEmit(
            ShortsPlaybackError(
                index = activeIndex,
                videoId = videoId,
                errorCode =
                    player.playerError?.errorCode
                        ?: PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                positionMs = player.currentPosition.coerceAtLeast(0L),
            ),
        )
        return true
    }

    fun play() {
        if (requestActiveRecoveryIfFailed()) return
        findActivePlayer()?.let { player ->
            player.setPlaybackSpeed(basePlaybackSpeed)
            player.playWhenReady = true
        }
    }

    fun pause() {
        findActivePlayer()?.playWhenReady = false
    }

    fun togglePlayPause() {
        if (requestActiveRecoveryIfFailed()) return
        val player = findActivePlayer() ?: return
        player.playWhenReady = !player.playWhenReady
    }

    fun playbackPosition(): Long = findActivePlayer()?.currentPosition ?: 0L

    fun playbackDuration(): Long = findActivePlayer()?.duration?.coerceAtLeast(0L) ?: 0L

    fun seekTo(positionMs: Long) {
        findActivePlayer()?.seekTo(positionMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        findActivePlayer()?.setPlaybackSpeed(speed)
    }

    fun resetPlaybackSpeed() {
        findActivePlayer()?.setPlaybackSpeed(basePlaybackSpeed)
    }

    fun setBasePlaybackSpeed(speed: Float) {
        basePlaybackSpeed = speed
        findActivePlayer()?.setPlaybackSpeed(speed)
    }

    /** Pause ALL players */
    fun pauseAll() {
        for (i in 0 until effectivePoolSize) {
            players[i]?.playWhenReady = false
        }
    }

    /**
     * Release all players and reset state.
     * Call when leaving the Shorts screen.
     */
    fun release() {
        Log.d(TAG, "Releasing player pool")
        preferenceObservers.stop()
        hdrBadgeVisibility.onVideoChanged()
        watchdogJob?.cancel()
        watchdogJob = null
        hdrBadgePrefJob?.cancel()
        hdrBadgePrefJob = null
        poolScope?.cancel()
        poolScope = null
        cachedDataSourceFactory = null
        mediaSession?.release()
        mediaSession = null
        equalizerScope?.cancel()
        equalizerScope = null
        for (i in 0 until effectivePoolSize) {
            audioSessionAnnouncers[i]?.detach()
            audioSessionAnnouncers[i] = null
            equalizers[i] = null
            players[i]?.stop()
            players[i]?.release()
            players[i] = null
            playerVideoIds[i] = null
            playerOwnerIndices[i] = null
            playerVideoUrls[i] = null
            playerAudioUrls[i] = null
            playerVideoManifests[i] = null
            playerAudioManifests[i] = null
            playerFailed[i] = false
            playerFirstFrameRendered[i] = false
        }
        dataSourceFactory = null
        effectivePoolSize = POOL_SIZE
        isInitialized = false
        activeIndex = -1
        activeVideoId = null
        hdrBadgeVideoId = null
        _currentVideoId.value = null
        _currentVideo.value = null
        bumpOwnership()
    }

    fun isReady(): Boolean = isInitialized && players[0] != null
}
