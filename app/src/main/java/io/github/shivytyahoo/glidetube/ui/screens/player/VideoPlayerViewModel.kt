package io.github.shivytyahoo.glidetube.ui.screens.player

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.shivytyahoo.glidetube.data.engagement.FeedInvalidationBus
import io.github.shivytyahoo.glidetube.data.engagement.VideoEngagementUseCase
import io.github.shivytyahoo.glidetube.data.local.*
import io.github.shivytyahoo.glidetube.data.localmedia.LocalMediaDetails
import io.github.shivytyahoo.glidetube.data.localmedia.LocalMediaIds
import io.github.shivytyahoo.glidetube.data.model.Comment
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.repository.SponsorBlockRepository
import io.github.shivytyahoo.glidetube.data.repository.YouTubeRepository
import io.github.shivytyahoo.glidetube.data.transcript.TranscriptRepository
import io.github.shivytyahoo.glidetube.data.video.AutoDownloadTrigger
import io.github.shivytyahoo.glidetube.data.video.VideoDownloadManager
import io.github.shivytyahoo.glidetube.data.video.VideoQueueStore
import io.github.shivytyahoo.glidetube.di.IoDispatcher
import io.github.shivytyahoo.glidetube.di.NetworkIoDispatcher
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.innertube.pages.VideoCommentSort
import io.github.shivytyahoo.glidetube.innertube.pages.VideoDescriptionPage
import io.github.shivytyahoo.glidetube.player.EnhancedMusicPlayerManager
import io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.player.LifecyclePlaybackPreferences
import io.github.shivytyahoo.glidetube.player.MiniPlayerExpansionState
import io.github.shivytyahoo.glidetube.player.preview.FeedPreviewController
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import io.github.shivytyahoo.glidetube.player.stream.InnerTubeVideoStreamExtractor
import io.github.shivytyahoo.glidetube.player.stream.PlaybackLoadResolver
import io.github.shivytyahoo.glidetube.player.stream.PlaybackMethod
import io.github.shivytyahoo.glidetube.player.stream.ResetYouTubeSession
import io.github.shivytyahoo.glidetube.player.stream.UpcomingPremiereProbe
import io.github.shivytyahoo.glidetube.ui.screens.player.state.*
import io.github.shivytyahoo.glidetube.utils.NetworkState
import io.github.shivytyahoo.glidetube.utils.ShivLog
import io.github.shivytyahoo.glidetube.utils.withoutAiDisclosed
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.schabi.newpipe.extractor.stream.*
import javax.inject.Inject

private const val QUEUE_SAVE_DEBOUNCE_MS = 1_000L

/**
 * Owns the player screen's state and every session entry point the UI calls: what plays, what the
 * player reports back, and what the surrounding controllers are armed with.
 *
 * The state has two writers by responsibility: this class writes what an entry point and the
 * player's own state changes land on, [PlaybackSessionApplier] writes what a resolved load lands on.
 * Both hold the one flow constructed here and gate on the same load token.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class VideoPlayerViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val repository: YouTubeRepository,
        private val transcriptRepository: TranscriptRepository,
        private val viewHistory: SessionHistory,
        private val engagement: VideoEngagementUseCase,
        private val videoDownloadManager: VideoDownloadManager,
        private val offlineSubtitleStore: io.github.shivytyahoo.glidetube.data.video.OfflineSubtitleStore,
        private val autoDownload: AutoDownloadTrigger,
        private val playerPreferences: PlayerPreferences,
        private val videoQueueStore: VideoQueueStore,
        private val watchLaterCleanup: WatchLaterCleanup,
        private val localSubtitles: io.github.shivytyahoo.glidetube.data.localmedia.LocalSubtitles,
        private val sponsorBlockRepository: SponsorBlockRepository,
        private val liveChatRepository: io.github.shivytyahoo.glidetube.data.repository.LiveChatRepository,
        private val accountSessionManager: io.github.shivytyahoo.glidetube.data.account.AccountSessionManager,
        private val homeFeedCacheRepository: HomeFeedCacheRepository,
        private val playerManager: EnhancedPlayerManager,
        private val upcomingPremiereProbe: UpcomingPremiereProbe,
        private val playbackResolver: PlaybackLoadResolver,
        private val localMediaDetails: LocalMediaDetails,
        private val lifecyclePlayback: LifecyclePlaybackPreferences,
        private val resetYouTubeSession: ResetYouTubeSession,
        @NetworkIoDispatcher private val networkDispatcher: CoroutineDispatcher,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(VideoPlayerUiState())
        val uiState: StateFlow<VideoPlayerUiState> = _uiState.asStateFlow()

        /**
         * The Up Next list as it loaded, before the AI Filter cut it: the raw list is not
         * retained anywhere else, so without this the filter could not give a video back on
         * off. Keyed by video id; a new video loads its own list, so a stale stash never
         * applies.
         */
        private var unfilteredRelatedVideos: Pair<String, List<Video>>? = null

        private val collaborators: PlayerCollaborators =
            PlayerCollaborators(
                context = context,
                repository = repository,
                transcriptRepository = transcriptRepository,
                viewHistory = viewHistory,
                engagement = engagement,
                playerPreferences = playerPreferences,
                videoDownloadManager = videoDownloadManager,
                offlineSubtitleStore = offlineSubtitleStore,
                localSubtitles = localSubtitles,
                sponsorBlockRepository = sponsorBlockRepository,
                liveChatRepository = liveChatRepository,
                accountSessionManager = accountSessionManager,
                homeFeedCacheRepository = homeFeedCacheRepository,
                playerManager = playerManager,
                upcomingPremiereProbe = upcomingPremiereProbe,
                uiState = _uiState,
                scope = viewModelScope,
                networkDispatcher = networkDispatcher,
                ioDispatcher = ioDispatcher,
                isLoadCurrent = { loads.isCurrent(it) },
                currentLoadToken = { loads.token },
                shortsEnabled = { loads.shortsEnabled },
                originalTitles = { loads.originalTitles },
                exclusions = { loads.exclusions },
                aiFilterEnabled = { loads.aiFilterEnabled },
            )

        private val comments = collaborators.comments
        private val descriptions = collaborators.descriptions
        private val transcripts = collaborators.transcripts
        private val watchSessions = collaborators.watchSessions
        private val liveChat = collaborators.liveChat
        private val engagementState = collaborators.engagementState
        private val upcomingPremiere = collaborators.upcomingPremiere
        private val sessionApplier = collaborators.sessionApplier

        val commentsState: StateFlow<List<Comment>> = comments.comments
        val isLoadingComments: StateFlow<Boolean> = comments.isLoading
        val hasMoreComments: StateFlow<Boolean> = comments.hasMore
        val isLoadingMoreComments: StateFlow<Boolean> = comments.isLoadingMore
        val commentSortOptions: StateFlow<List<VideoCommentSort>> = comments.sortOptions
        val commentTotalText: StateFlow<String?> = comments.totalText
        val createCommentParams: StateFlow<String?> = comments.createCommentParams
        val descriptionState: StateFlow<VideoDescriptionPage?> = descriptions.description
        val transcriptState: StateFlow<TranscriptState> = transcripts.state

        private var clearedUnplayableVideoId: String? = null

        private val recovery =
            PlaybackRecoveryController(
                context = context,
                uiState = _uiState,
                playerManager = playerManager,
                playerPreferences = playerPreferences,
                scope = viewModelScope,
                cancelLoad = { loads.cancel(invalidateToken = true) },
            )

        private val settings =
            PlaybackSettingsController(
                uiState = _uiState,
                playerManager = playerManager,
                playerPreferences = playerPreferences,
                scope = viewModelScope,
            )

        private val presence =
            PlaybackPresenceController(
                uiState = _uiState,
                playerManager = playerManager,
                playerPreferences = playerPreferences,
                viewHistory = viewHistory,
                scope = viewModelScope,
                ioDispatcher = ioDispatcher,
                resumePlayback = ::playVideo,
                savedQueue = videoQueueStore::load,
                resumeQueue = { videos, index, title -> playPlaylist(videos, index, title) },
            )

        private val loads: PlaybackLoadController =
            PlaybackLoadController(
                context = context,
                uiState = _uiState,
                resolver = playbackResolver,
                playerManager = playerManager,
                playerPreferences = playerPreferences,
                viewHistory = viewHistory,
                localMediaDetails = localMediaDetails,
                collaborators = collaborators,
                autoDownload = autoDownload,
                recovery = recovery,
                presence = presence,
                scope = viewModelScope,
                networkDispatcher = networkDispatcher,
                ioDispatcher = ioDispatcher,
            )

        val canGoPrevious: StateFlow<Boolean> = loads.canGoPrevious

        private val _expandPlayerRequest = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val expandPlayerRequest: SharedFlow<Unit> = _expandPlayerRequest.asSharedFlow()

        private fun isLocalMediaId(id: String?): Boolean = LocalMediaIds.isLocal(id)

        fun stopLiveChat() = liveChat.stop()

        fun sendLiveChatMessage(
            text: String,
            onResult: (Boolean) -> Unit,
        ) = liveChat.sendMessage(text, onResult)

        fun deleteLiveChatMessage(
            message: io.github.shivytyahoo.glidetube.data.model.LiveChatMessage,
            onResult: (Boolean) -> Unit,
        ) = liveChat.deleteMessage(message, onResult)

        fun setLiveChatPanelVisible(visible: Boolean) = liveChat.setPanelVisible(visible)

        fun setAutoplayHold(hold: Boolean) = playerManager.setAutoplayHold(hold)

        override fun onCleared() {
            super.onCleared()
            watchSessions.finalizeActiveSession()
            stopLiveChat()
        }

        val downloadedVideoIds =
            videoDownloadManager.downloadedVideos
                .map { list -> list.map { it.video.id }.toSet() }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

        /**
         * Detect whether the device is currently on Wi-Fi.
         * Used to select the correct quality preference (Wi-Fi vs cellular).
         */
        private fun detectIsWifi(): Boolean = NetworkState.isOnUnmeteredNetwork(context)

        init {
            loads.start()

            // The first value is the empty queue of a fresh process; saving it would erase the one to restore.
            combine(playerManager.queueVideos, playerManager.currentQueueIndexState, ::Pair)
                .drop(1)
                .debounce(QUEUE_SAVE_DEBOUNCE_MS)
                .onEach { (videos, index) -> videoQueueStore.save(videos, index, playerManager.playerState.value.queueTitle) }
                .launchIn(viewModelScope)

            playerPreferences.liveChatEnabled.onEach(liveChat::setEnabled).launchIn(viewModelScope)

            // The AI Filter on the Up Next list already on screen: on, the current list drops
            // its disclosed videos in place and the raw list is stashed; off, the stash comes
            // back for the video still on screen. A new video loads its own list, filtered at
            // load time, so a stale stash never applies.
            playerPreferences.aiFilterEnabled
                .onEach { enabled ->
                    val current = _uiState.value
                    val videoId = current.cachedVideo?.id ?: return@onEach
                    if (enabled) {
                        val raw = current.relatedVideos
                        if (raw.any { it.isAiDisclosed }) {
                            unfilteredRelatedVideos = videoId to raw
                            _uiState.value = current.copy(relatedVideos = raw.withoutAiDisclosed(true))
                        }
                    } else {
                        val (stashedId, stashed) = unfilteredRelatedVideos ?: return@onEach
                        if (stashedId == videoId) {
                            unfilteredRelatedVideos = null
                            _uiState.value = current.copy(relatedVideos = stashed)
                        }
                    }
                }.launchIn(viewModelScope)

            combine(liveChat.messages, liveChat.isLoading, liveChat.isAvailable, ::Triple)
                .onEach { (messages, isLoading, isAvailable) ->
                    _uiState.update { it.applyLiveChat(messages, isLoading, isAvailable) }
                }.launchIn(viewModelScope)

            recovery.collectPlayerEvents()

            playerManager.playerState
                .onEach(::onPlayerStateChanged)
                .launchIn(viewModelScope)

            playerManager.playbackCompletedEvent
                .onEach { completion ->
                    watchSessions.markCompleted(completion)
                    watchLaterCleanup.onFinished(completion.videoId)
                }.launchIn(viewModelScope)

            presence.restoreLastWatchedSession()

            FeedInvalidationBus.events
                .onEach { event -> _uiState.update { it.applyFeedInvalidation(event) } }
                .launchIn(viewModelScope)

            settings.collectAutoplayPreference()
            upcomingPremiere.collectReminderState()
        }

        private suspend fun onPlayerStateChanged(playerState: EnhancedPlayerState) {
            _uiState.update { it.mirrorPlayerState(playerState) }
            handleServerWatchTimeState(playerState)

            // A video that prepares successfully is not unplayable, whatever a past failure said.
            playerState.currentVideoId
                ?.takeIf { playerState.isPrepared && it != clearedUnplayableVideoId }
                ?.let { preparedVideoId ->
                    clearedUnplayableVideoId = preparedVideoId
                    playerPreferences.clearVideoUnplayable(preparedVideoId)
                }

            val videoId = _uiState.value.foreignVideoIdNeedingLoad(playerState) ?: return
            GlobalPlayerState.currentVideo.value?.takeIf { it.id == videoId }?.let { currentVideo ->
                _uiState.update { it.resetForVideo(currentVideo) }
                presence.armNotificationFor(currentVideo)
                watchSessions.saveHistoryEntry(currentVideo)
            }
            loadVideoInfo(videoId, isWifi = detectIsWifi(), forceRefresh = true)
        }

        fun resumeRestoredSession(stayMini: Boolean = false) = presence.resumeRestoredSession(stayMini)

        fun dismissContinueWatching() = presence.dismissContinueWatching()

        fun ensureNotificationServiceRunning() = presence.ensureNotificationServiceRunning()

        fun clearResumedInMiniPlayer() = presence.clearResumedInMiniPlayer()

        fun toggleUpcomingReminder() = upcomingPremiere.toggleReminder()

        fun syncWithCurrentPlayerVideo(video: Video) = loads.syncWith(video)

        /**
         * Plays a video by immediately caching metadata and triggering stream load.
         * This ensures the UI shows video info immediately while streams are fetched.
         * [userOpened] is false when the video only follows another (next, previous), which keeps playing.
         * [startPositionMs] opens it at that time instead of where the viewer left it.
         */
        fun playVideo(
            video: Video,
            userOpened: Boolean = true,
            startPositionMs: Long? = null,
        ) {
            // Every player entry silences the feed preview first: the player
            // opens as a sheet over the feed, so no lifecycle or dispose
            // would stop it, and its audio would collide with the player's.
            FeedPreviewController.stop()
            val isMiniPlayerCollapsed =
                GlobalPlayerState.miniPlayerExpansionState.value == MiniPlayerExpansionState.COLLAPSED
            if (_uiState.value.shouldReopenInsteadOfPlaying(video.id, playerManager.playerState.value, isMiniPlayerCollapsed)) {
                startPositionMs?.let(playerManager::seekTo)
                presence.showVideoPlayer()
                _expandPlayerRequest.tryEmit(Unit)
                return
            }

            loads.nextToken()
            takeOverPlayback()
            armStartPaused(video.id, userOpened)

            _uiState.value = _uiState.value.startPlaybackOf(video)
            GlobalPlayerState.setCurrentVideo(video)
            GlobalPlayerState.setExplicitBackgroundPlaybackActive(false)
            watchSessions.saveHistoryEntry(video)
            presence.armNotificationFor(video)
            if (upcomingPremiere.applyCountdown(video)) {
                return
            }
            loadVideoInfo(video.id, isWifi = detectIsWifi(), forceRefresh = true, resumePositionOverrideMs = startPositionMs)
        }

        fun playLocalVideo(
            video: Video,
            contentUri: String,
        ) {
            takeOverPlayback()
            armStartPaused(video.id, userOpened = true)
            loads.prepareDeviceFile(video, contentUri)
        }

        private fun armStartPaused(
            videoId: String,
            userOpened: Boolean,
        ) {
            playerManager.armStartPaused(videoId.takeIf { userOpened && lifecyclePlayback.settings.startVideosPaused })
        }

        /** Drops the load, the queue and the music player so this screen owns playback outright. */
        private fun takeOverPlayback() {
            loads.cancel()
            recovery.onPlaybackRequested()
            playerManager.pause()
            playerManager.clearAll()
            EnhancedMusicPlayerManager.stop()
            EnhancedMusicPlayerManager.clearCurrentTrack()
        }

        fun clearVideo() {
            loads.nextToken()
            loads.cancel()
            recovery.onPlaybackRequested()
            playerManager.stop()
            playerManager.stopBackgroundService()
            playerManager.clearAll()
            GlobalPlayerState.setCurrentVideo(null)
            GlobalPlayerState.setExplicitBackgroundPlaybackActive(false)
            GlobalPlayerState.hideMiniPlayer()

            _uiState.update { it.clearedForNoVideo() }

            loads.clearHistory()

            comments.clear()
            descriptions.clear()
            transcripts.clear()
        }

        fun startBackgroundPlayback() = presence.startBackgroundPlayback()

        fun resetDismissState() = presence.resetDismissState()

        fun showVideoPlayer() = presence.showVideoPlayer()

        fun resetSessionAndRetry() =
            viewModelScope.launch {
                resetYouTubeSession()
                retryLoadVideo()
            }

        fun retryLoadVideo() {
            val videoId = _uiState.value.cachedVideo?.id ?: return
            Log.d("VideoPlayerViewModel", "Retrying video load for $videoId")
            if (upcomingPremiere.applyCountdown(_uiState.value.cachedVideo ?: return)) {
                return
            }
            val deviceFileUri = LocalMediaIds.videoUri(videoId)
            if (deviceFileUri != null) {
                playLocalVideo(_uiState.value.cachedVideo ?: return, deviceFileUri.toString())
                return
            }
            recovery.onPlaybackRequested()
            playerManager.clearCurrentVideo()
            _uiState.update { it.copy(error = null, errorHint = null, errorOffersSessionReset = false, isLoading = true) }
            loadVideoInfo(videoId, isWifi = detectIsWifi(), forceRefresh = true)
        }

        fun ensurePlaybackPrepared(videoId: String) = loads.ensurePrepared(videoId)

        /** [shuffle] turns the queue's shuffle on or off for this list; null keeps the current setting. */
        fun playPlaylist(
            videos: List<Video>,
            startIndex: Int,
            title: String? = null,
            shuffle: Boolean? = null,
        ) {
            if (videos.isEmpty()) return
            FeedPreviewController.stop()
            val startVideo = videos.getOrNull(startIndex) ?: videos.first()

            EnhancedMusicPlayerManager.stop()
            EnhancedMusicPlayerManager.clearCurrentTrack()

            playerManager.armStartPaused(null)
            playerManager.setQueue(videos, startIndex, title, shuffle)

            _uiState.update { it.resetForVideo(startVideo).copy(queueTitle = title) }
            watchSessions.saveHistoryEntry(startVideo)
            presence.armNotificationFor(startVideo)
            if (upcomingPremiere.applyCountdown(startVideo, preserveQueueTitle = title)) {
                return
            }
            loadVideoInfo(startVideo.id, isWifi = detectIsWifi(), forceRefresh = true)
        }

        fun playNext() {
            val handledByPlayer = playerManager.playNext(loadStreamsInPlayer = false)
            if (!handledByPlayer) {
                // The queue is over: advance to the next related video this session has
                // not played yet, instead of replaying the first related video.
                playerManager.playNextUnplayedCandidate()
            }
        }

        fun playPrevious() {
            val handledByPlayer = playerManager.playPrevious(loadStreamsInPlayer = false)
            if (!handledByPlayer) {
                loads.previousVideoId()?.let { prevId ->
                    val prevVideo = blankVideo(prevId, cached = null)
                    playVideo(prevVideo, userOpened = false)
                    GlobalPlayerState.setCurrentVideo(prevVideo)
                }
            }
        }

        /**
         * Fetches the next page of Up Next for the video on screen: TV calls it eagerly
         * and as the rail nears its end, the phone list calls it near its end so Up Next
         * pages endlessly there too. Safe to call before the first page lands — the
         * loader drops the call until the watch response carries a token, and drops
         * repeats while a page is in flight or the lane is exhausted. The TV window
         * slides inside its memory cap; the phone retains every page it scrolled.
         */
        fun loadMoreRelated() {
            val videoId = _uiState.value.cachedVideo?.id ?: return
            val maxRetained =
                if (io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
                        .isTv(context)
                ) {
                    io.github.shivytyahoo.glidetube.player.TvMemoryPolicy.TV_UP_NEXT_MAX
                } else {
                    Int.MAX_VALUE
                }
            collaborators.secondaryMetadata.loadMoreRelated(videoId, loads.token, maxRetained)
        }

        fun loadMoreRelatedTv() = loadMoreRelated()

        /** TV Up Next browsing anchor: appends land freely, head trimming stays behind it. */
        fun setTvUpNextProtectedHeadCount(count: Int) {
            collaborators.secondaryMetadata.setMoreRelatedProtectedHeadCount(count)
        }

        /** Loads [videoId]'s streams; see [PlaybackLoadController.load]. */
        fun loadVideoInfo(
            videoId: String,
            isWifi: Boolean = true,
            forceRefresh: Boolean = false,
            escalateToSabr: Boolean = false,
            resumePositionOverrideMs: Long? = null,
        ) = loads.load(videoId, isWifi, forceRefresh, escalateToSabr, resumePositionOverrideMs)

        /**
         * Applies a playback-method pick from the player sheet: saves the preference, drops
         * the video's cached streams so the old method's URLs are never replayed, and reloads
         * the current video at its position. A pick while nothing is playing only saves the
         * preference; a live stream or a local file is not reloaded — live always uses Auto,
         * and a file has no streams to re-extract.
         */
        fun setPlaybackMethod(method: PlaybackMethod) {
            viewModelScope.launch {
                if (playerPreferences.playbackMethod.first() == method) return@launch
                playerPreferences.setPlaybackMethod(method)
                val videoId =
                    playerManager.playerState.value.currentVideoId
                        ?: _uiState.value.cachedVideo?.id
                        ?: return@launch
                if (_uiState.value.isLive || _uiState.value.localFilePath != null) return@launch
                InnerTubeVideoStreamExtractor.clearCachedExtractions(videoId)
                loads.cancel()
                loadVideoInfo(
                    videoId,
                    isWifi = detectIsWifi(),
                    forceRefresh = true,
                    resumePositionOverrideMs = playerManager.getCurrentPosition().takeIf { it > 0L },
                )
            }
        }

        fun switchQuality(quality: VideoQuality) = settings.switchQuality(quality)

        fun savePlaybackPosition(
            videoId: String,
            position: Long,
            duration: Long,
            title: String,
            thumbnailUrl: String,
            channelName: String = "",
            channelId: String = "",
            isShort: Boolean = false,
        ) {
            if (!positionBelongsTo(videoId, playerManager.playerState.value.currentVideoId)) return
            watchSessions.savePlaybackPosition(
                videoId = videoId,
                positionMs = position,
                durationMs = duration,
                title = title,
                thumbnailUrl = thumbnailUrl,
                channelName = channelName,
                channelId = channelId,
                isShort = isShort,
                isLocal = isLocalMediaId(videoId),
            )
            viewModelScope.launch { watchLaterCleanup.onProgress(videoId, position, duration) }
        }

        // The server-history progress beacons (YouTube.js MediaInfo.updateWatchTime):
        // the playback beacon alone (204) did not put plays in the account history
        // on device (0.3.48), so the session's watchtime URL also gets the current
        // position — on the progress loop's cadence, and a final one when playback
        // pauses, ends, or the session changes. Only the first and the final ping
        // per session reach the log, so a long watch does not flood the ring.
        private var lastWatchSession: ServerWatchSession? = null
        private var lastWatchPositionMs: Long = 0L
        private var lastPlayerWasPlaying: Boolean = false
        private var watchTimeFirstLogged: Boolean = false

        fun reportServerWatchTime(
            videoId: String,
            positionMs: Long,
        ) {
            val session = _uiState.value.serverWatchSession
            if (session == null || session.videoId != videoId || !YouTube.isSignedIn()) return
            viewModelScope.launch {
                // Read at record time, not arm time: a mid-play Deep Glide toggle takes
                // effect on the next tick, and a hidden stretch never arms a final ping.
                if (playerPreferences.isWatchHistorySavingBlocked()) return@launch
                lastWatchSession = session
                lastWatchPositionMs = positionMs
                val result =
                    YouTube.pingWatchTime(
                        url = session.watchtimeUrl,
                        cpn = session.cpn,
                        positionSec = positionMs / 1000.0,
                        client = session.client,
                    )
                val status = result.getOrNull()
                if (!watchTimeFirstLogged || status == null || status !in 200..299) {
                    watchTimeFirstLogged = true
                    ShivLog.i(
                        "serverWatchTime id=${videoId.take(12)} cmt=${positionMs / 1000} " +
                            "status=${status ?: result.exceptionOrNull()?.message?.take(120)}",
                    )
                }
            }
        }

        private fun sendFinalServerWatchTime(session: ServerWatchSession) {
            if (lastWatchPositionMs <= 0L) return
            val positionMs = lastWatchPositionMs
            viewModelScope.launch {
                if (playerPreferences.isWatchHistorySavingBlocked()) return@launch
                val result =
                    YouTube.pingWatchTime(
                        url = session.watchtimeUrl,
                        cpn = session.cpn,
                        positionSec = positionMs / 1000.0,
                        client = session.client,
                    )
                ShivLog.i(
                    "serverWatchTime id=${session.videoId.take(12)} cmt=${positionMs / 1000} final=true " +
                        "status=${result.getOrNull() ?: result.exceptionOrNull()?.message?.take(120)}",
                )
            }
        }

        private fun handleServerWatchTimeState(playerState: EnhancedPlayerState) {
            val session = _uiState.value.serverWatchSession
            if (session == null) {
                lastWatchSession?.let { sendFinalServerWatchTime(it) }
                lastWatchSession = null
            } else if (lastWatchSession?.videoId != session.videoId) {
                lastWatchSession?.let { sendFinalServerWatchTime(it) }
                lastWatchSession = session
                watchTimeFirstLogged = false
                // A fresh session has no position yet: never let the pause edge
                // below finalize it with the previous video's position.
                lastPlayerWasPlaying = playerState.isPlaying
                return
            }
            if (lastPlayerWasPlaying && !playerState.isPlaying) {
                lastWatchSession?.let { sendFinalServerWatchTime(it) }
                lastWatchSession = null
            }
            lastPlayerWasPlaying = playerState.isPlaying
        }

        /** The app is going to the background: the recap gets the open session's progress so far. */
        fun checkpointWatchSession() = watchSessions.checkpoint()

        /** Live streams keep no history row; their watching time goes to the recap only. */
        fun trackLivePlayback(
            video: Video,
            position: Long,
        ) = watchSessions.trackLive(video, position)

        /** A SponsorBlock segment the player just skipped. (The recap ledger that totalled these is gone.) */
        fun onSponsorSegmentSkipped(
            category: String,
            skippedMs: Long,
        ) = Unit

        fun reloadSponsorSegments(videoId: String) = playerManager.reloadSponsorSegments(videoId)

        fun toggleSubscription(
            channelId: String,
            channelName: String,
            channelThumbnail: String,
        ) = engagementState.toggleSubscription(channelId, channelName, channelThumbnail)

        fun setNotificationEnabled(
            channelId: String,
            enabled: Boolean,
        ) = engagementState.setNotificationEnabled(channelId, enabled)

        fun likeVideo(
            videoId: String,
            title: String,
            thumbnail: String,
            channelName: String,
            channelId: String = "",
        ) = engagementState.like(videoId, title, thumbnail, channelName, channelId)

        fun dislikeVideo(videoId: String) = engagementState.dislike(videoId)

        fun removeLikeState(videoId: String) = engagementState.removeLike(videoId)

        fun loadSubscriptionAndLikeState(
            channelId: String,
            videoId: String,
        ) = engagementState.observe(channelId, videoId)

        fun toggleAutoplay(enabled: Boolean) = settings.toggleAutoplay(enabled)

        /** Adds a subtitle file to the device file or download that is playing; false when unreadable. */
        suspend fun addSubtitleFile(uri: android.net.Uri): Boolean = sessionApplier.addSubtitleFile(uri)

        suspend fun subtitleFolder(): android.net.Uri? = sessionApplier.subtitleFolder()

        /** Shifts the captions by [offsetMs]: positive shows them later. */
        fun setSubtitleOffset(offsetMs: Long) {
            viewModelScope.launch { sessionApplier.setSubtitleOffset(offsetMs) }
        }

        fun toggleLoop(enabled: Boolean) = settings.toggleLoop(enabled)

        fun loadTranscript(trackUrl: String?) = transcripts.load(trackUrl)

        fun loadDescription(videoId: String) {
            if (isLocalMediaId(videoId)) {
                descriptions.clear()
                return
            }
            descriptions.load(videoId)
        }

        fun loadComments(videoId: String) {
            if (isLocalMediaId(videoId)) {
                comments.clear()
                return
            }
            comments.load(videoId)
        }

        fun loadMoreComments(videoId: String) = comments.loadMore(videoId)

        fun postComment(
            text: String,
            onResult: (Boolean) -> Unit,
        ) = comments.postComment(text, onResult)

        fun postCommentReply(
            comment: Comment,
            text: String,
            onResult: (Boolean) -> Unit,
        ) = comments.postReply(comment, text, onResult)

        fun editComment(
            comment: Comment,
            text: String,
            onResult: (Boolean) -> Unit,
        ) = comments.editComment(comment, text, onResult)

        fun deleteComment(
            comment: Comment,
            onResult: (Boolean) -> Unit,
        ) = comments.deleteComment(comment, onResult)

        fun toggleCommentLike(comment: Comment) = comments.toggleLike(comment)

        fun toggleCommentDislike(comment: Comment) = comments.toggleDislike(comment)

        fun selectCommentSort(
            videoId: String,
            sort: VideoCommentSort,
        ) = comments.selectSort(videoId, sort)

        fun loadCommentReplies(comment: Comment) {
            val videoId = _uiState.value.cachedVideo?.id ?: return
            comments.loadReplies(videoId, comment)
        }

        fun loadMoreCommentReplies(comment: Comment) {
            val videoId = _uiState.value.cachedVideo?.id ?: return
            comments.loadMoreReplies(videoId, comment)
        }

        fun toggleSkipSilence(isEnabled: Boolean) = settings.toggleSkipSilence(isEnabled)

        fun toggleStableVolume(isEnabled: Boolean) = settings.toggleStableVolume(isEnabled)
    }
