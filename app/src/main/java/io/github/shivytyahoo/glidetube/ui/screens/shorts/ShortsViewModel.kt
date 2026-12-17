package io.github.shivytyahoo.glidetube.ui.screens.shorts

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.comments.CommentsPager
import io.github.shivytyahoo.glidetube.data.engagement.FeedInvalidationBus
import io.github.shivytyahoo.glidetube.data.engagement.InteractionType
import io.github.shivytyahoo.glidetube.data.engagement.SessionExclusions
import io.github.shivytyahoo.glidetube.data.engagement.VideoEngagementUseCase
import io.github.shivytyahoo.glidetube.data.feed.FeedPrefetchQueue
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.Comment
import io.github.shivytyahoo.glidetube.data.model.ShortLinkedVideo
import io.github.shivytyahoo.glidetube.data.model.ShortVideo
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.model.toVideo
import io.github.shivytyahoo.glidetube.data.repository.YouTubeRepository
import io.github.shivytyahoo.glidetube.data.shorts.ShortAudioTrack
import io.github.shivytyahoo.glidetube.data.shorts.ShortDetails
import io.github.shivytyahoo.glidetube.data.shorts.ShortPlaybackStreams
import io.github.shivytyahoo.glidetube.data.shorts.ShortVideoQuality
import io.github.shivytyahoo.glidetube.data.shorts.ShortWatchClassifier
import io.github.shivytyahoo.glidetube.data.shorts.ShortsFeedRepository
import io.github.shivytyahoo.glidetube.data.shorts.ShortsMetadataRepository
import io.github.shivytyahoo.glidetube.data.shorts.ShortsStreamResolver
import io.github.shivytyahoo.glidetube.data.shorts.ShortsWatchHistory
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueChange
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueController
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueLoaderFactory
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.data.shorts.queue.openAtVideoId
import io.github.shivytyahoo.glidetube.innertube.models.response.PlayerResponse
import io.github.shivytyahoo.glidetube.innertube.pages.VideoCommentSort
import io.github.shivytyahoo.glidetube.innertube.pages.reel.ReelOverlay
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.player.stream.StreamSizeEstimator
import io.github.shivytyahoo.glidetube.utils.MemoryPressureShed
import io.github.shivytyahoo.glidetube.utils.OriginalTextPolicy
import io.github.shivytyahoo.glidetube.utils.PerformanceDispatcher
import io.github.shivytyahoo.glidetube.utils.hasAiDisclosure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ShortsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val repository: YouTubeRepository,
        private val feed: ShortsFeedRepository,
        private val streams: ShortsStreamResolver,
        private val metadata: ShortsMetadataRepository,
        private val engagement: VideoEngagementUseCase,
        private val youTubePlaylists: io.github.shivytyahoo.glidetube.data.repository.YouTubePlaylistRepository,
        private val watchHistory: ShortsWatchHistory,
        private val queueFactory: ShortsQueueLoaderFactory,
        private val playerPreferences: PlayerPreferences,
        private val sessionExclusions: SessionExclusions,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(ShortsUiState())
        val uiState: StateFlow<ShortsUiState> = _uiState.asStateFlow()

        private var queue: ShortsQueueController? = null

        /** Window head drops already handed to the prefetch queue's target. */
        private var headDroppedAccounted = 0
        private var loadedSource: ShortsQueueSource? = null
        private var loadJob: Job? = null

        /**
         * Watch pages already asked for: a reel with no description page must not refetch
         * on every settle. Bounded oldest-first — a marathon session forgets its earliest
         * reels instead of retaining an id per reel ever settled on.
         */
        private val descriptionLoadAttempted = LinkedHashSet<String>()

        /**
         * AI-disclosed shorts the filter dropped from this queue, kept so turning the filter off
         * puts them back: the queue itself forgets a removed id (seenIds), so the stash is the
         * only way back without refetching the source.
         */
        private val aiDroppedShorts = LinkedHashMap<String, ShortVideo>()

        /**
         * Whether this session pages like a TV: detected from the form factor,
         * and the TV Shorts screen may also set it explicitly through
         * [setTvMode] with its D-pad flag. On TV the queue pages 4 reels
         * ahead instead of 12, so the pager never holds a dozen resolved
         * streams on a 2 GB box.
         */
        private var tvMode: Boolean = TvMemoryPolicy.isTv(context)

        private var prefetch =
            FeedPrefetchQueue(
                prefetchAheadItemCount = TvMemoryPolicy.shortsPrefetchAhead(tvMode),
                triggerRemainingItems = TvMemoryPolicy.shortsPrefetchTrigger(tvMode),
            )

        /**
         * Lets the screen state the mode outright — the TV Shorts screen
         * passes its D-pad paging flag. Rebuilding the queue drops any
         * in-flight target, which the next viewport report re-arms.
         */
        fun setTvMode(enabled: Boolean) {
            if (enabled == tvMode) return
            tvMode = enabled
            queue?.setRetentionBounds(TvMemoryPolicy.shortsQueueMax(tvMode), TvMemoryPolicy.shortsSeenMax(tvMode))
            publishQueue()
            prefetch =
                FeedPrefetchQueue(
                    prefetchAheadItemCount = TvMemoryPolicy.shortsPrefetchAhead(tvMode),
                    triggerRemainingItems = TvMemoryPolicy.shortsPrefetchTrigger(tvMode),
                )
        }

        /** Whether this session pages with the TV numbers (4 ahead, trigger 2). */
        fun isTvMode(): Boolean = tvMode

        private val comments =
            CommentsPager(
                repository = repository,
                scope = viewModelScope,
                fetchTimeoutMs = COMMENTS_FETCH_TIMEOUT_MS,
                prefetchPages = TvMemoryPolicy.commentsPrefetchPages(context),
                maxRetainedComments = TvMemoryPolicy.commentsMaxRetained(context),
            )

        val commentsState: StateFlow<List<Comment>> = comments.comments
        val isLoadingComments: StateFlow<Boolean> = comments.isLoading
        val commentSortOptions: StateFlow<List<VideoCommentSort>> = comments.sortOptions
        val commentTotalText: StateFlow<String?> = comments.totalText

        /** The Shorts comments sheet reads through this pager but never offered posting. */
        val createCommentParams: StateFlow<String?> = comments.createCommentParams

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

        /** The last comment whose vote found no endpoint; the screen turns it into a prompt. */
        val voteUnavailable: StateFlow<Comment?> = comments.voteUnavailable

        fun clearVoteUnavailable() = comments.clearVoteUnavailable()

        private val _snackbarMessage = MutableStateFlow<String?>(null)
        val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

        fun clearSnackbar() {
            _snackbarMessage.value = null
        }

        /** Shorts "saved" on the rail means saved to the account's Watch later. */
        private val savedShortIds = MutableStateFlow<Set<String>>(emptySet())

        fun isShortSavedState(videoId: String): StateFlow<Boolean> =
            savedShortIds
                .map { it.contains(videoId) }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = savedShortIds.value.contains(videoId),
                )

        fun toggleSaveShort(short: ShortVideo) {
            val videoId = short.id
            val saved = videoId in savedShortIds.value
            savedShortIds.value = if (saved) savedShortIds.value - videoId else savedShortIds.value + videoId
            viewModelScope.launch {
                val ok =
                    if (saved) {
                        youTubePlaylists.removeVideo(io.github.shivytyahoo.glidetube.data.account.AccountPlaylistIds.WATCH_LATER, videoId)
                    } else {
                        youTubePlaylists.addVideo(io.github.shivytyahoo.glidetube.data.account.AccountPlaylistIds.WATCH_LATER, videoId)
                    }
                if (!ok) {
                    savedShortIds.value = if (saved) savedShortIds.value + videoId else savedShortIds.value - videoId
                }
            }
        }

        init {
            // Foreground memory pressure sheds the attempt ids and the AI-filter stash;
            // the queue and the reel on screen are never touched.
            MemoryPressureShed.register(SHORTS_SHED_ID) {
                synchronized(descriptionLoadAttempted) { descriptionLoadAttempted.clear() }
                synchronized(aiDroppedShorts) { aiDroppedShorts.clear() }
            }
            viewModelScope.launch {
                if (io.github.shivytyahoo.glidetube.innertube.YouTube
                        .isSignedIn()
                ) {
                    savedShortIds.value =
                        youTubePlaylists
                            .complete(io.github.shivytyahoo.glidetube.data.account.AccountPlaylistIds.WATCH_LATER)
                            ?.videos
                            .orEmpty()
                            .map { it.id }
                            .toSet()
                }
            }
            viewModelScope.launch {
                FeedInvalidationBus.events.collect { event ->
                    if (event is FeedInvalidationBus.Event.ChannelBlocked) dropChannel(event.channelId)
                    if (event is FeedInvalidationBus.Event.AccountChanged) {
                        loadedSource?.let { retry(it) }
                    }
                }
            }
            // The AI Filter, live on the queue: on, every queued short already known to be
            // AI-disclosed leaves (stashed for off); off, the stash comes back at the tail.
            viewModelScope.launch {
                playerPreferences.aiFilterEnabled.collect { enabled ->
                    if (enabled) {
                        if (dropAiDisclosedShorts()) publishQueue()
                    } else {
                        if (restoreAiDisclosedShorts()) publishQueue()
                    }
                }
            }
        }

        override fun onCleared() {
            MemoryPressureShed.unregister(SHORTS_SHED_ID)
            super.onCleared()
        }

        /** Mirrors the controller's state into [uiState], the single thing the screen observes. */
        private fun publishQueue() {
            val controller = queue ?: return
            val dropped = controller.headDroppedTotal - headDroppedAccounted
            if (dropped > 0) {
                headDroppedAccounted = controller.headDroppedTotal
                prefetch.onHeadDropped(dropped)
            }
            _uiState.value =
                _uiState.value.copy(
                    shorts = controller.items.value,
                    currentIndex = controller.currentIndex.value,
                    isLoadingMore = controller.isLoadingMore.value,
                )
        }

        /**
         * `WhileSubscribed` matters here: the page calls this from `remember(video.id)`, so a
         * hand-rolled `launch { collect { } }` left one permanent Room observer per short scrolled
         * past — a few hundred of them after a long session, every one waking on every write.
         */
        fun isVideoLikedState(videoId: String): StateFlow<Boolean> =
            engagement
                .likeState(videoId)
                .map { it == "LIKED" }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = false,
                )

        fun isChannelSubscribedState(channelId: String): StateFlow<Boolean> =
            engagement
                .subscriptionState(channelId)
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = false,
                )

        /**
         * Opens the queue for [source]. Every surface funnels through here; which loader that needs,
         * and whether the algorithmic feed follows it, is [ShortsQueueLoaderFactory]'s decision.
         *
         * Idempotent for the same source: re-entering the screen must not refetch or reset the
         * position. A different source rebuilds, because a reused back stack entry hands this
         * ViewModel a new source rather than a new ViewModel.
         */
        fun load(source: ShortsQueueSource) {
            if (source == loadedSource && (queue != null || _uiState.value.isLoading)) return
            loadJob?.cancel()
            loadedSource = source

            val resolved = queueFactory.resolve(source)
            val controller = queueFactory.create(resolved)
            controller.setRetentionBounds(TvMemoryPolicy.shortsQueueMax(tvMode), TvMemoryPolicy.shortsSeenMax(tvMode))
            queue = controller
            headDroppedAccounted = 0
            _uiState.value = ShortsUiState(isLoading = true)

            // Resolving the tapped short's streams starts now rather than after the queue loads, so
            // playback is not gated on whichever network call the source happens to need.
            resolved.openAtVideoId?.let { prefetchPlaybackStreams(listOf(it)) }

            loadJob =
                viewModelScope.launch(PerformanceDispatcher.networkIO) {
                    try {
                        controller.loadInitial(resolved.openAtVideoId)
                        // A queue built from a list response can already know a reel is
                        // AI-disclosed (Video.isAiDisclosed); those leave before first paint.
                        if (playerPreferences.aiFilterEnabled.first()) dropAiDisclosedShorts()
                        _uiState.value = _uiState.value.copy(isLoading = false)
                        publishQueue()

                        val items = controller.items.value
                        val at = controller.currentIndex.value
                        prefetchPlaybackStreams(listOfNotNull(items.getOrNull(at)?.id, items.getOrNull(at + 1)?.id))
                        onScreenVisible()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Error loading shorts queue", e)
                        queue = null
                        _uiState.value =
                            _uiState.value.copy(
                                isLoading = false,
                                error = e.message ?: context.getString(R.string.error_failed_to_load_shorts),
                            )
                    }
                }
        }

        fun retry(source: ShortsQueueSource) {
            queue = null
            loadedSource = null
            _uiState.value = _uiState.value.copy(error = null)
            load(source)
        }

        fun loadMoreShorts() {
            val controller = queue ?: return
            if (!controller.hasMore || controller.isLoadingMore.value) return

            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                _uiState.value = _uiState.value.copy(isLoadingMore = true)
                val before = controller.items.value.size
                try {
                    controller.loadMore()
                    if (playerPreferences.aiFilterEnabled.first()) dropAiDisclosedShorts()
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading more shorts", e)
                } finally {
                    _uiState.value = _uiState.value.copy(isLoadingMore = false)
                    publishQueue()
                }
                val after = controller.items.value.size
                if (after > before && prefetch.currentRequest(after) != null) loadMoreShorts()
            }
        }

        private fun prefetchPlaybackStreams(videoIds: List<String>) {
            if (videoIds.isEmpty()) return
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                val targetHeight =
                    shortsTargetHeight(
                        isWifi = isOnWifi(context),
                        wifiQuality = playerPreferences.shortsQualityWifi.first(),
                        cellularQuality = playerPreferences.shortsQualityCellular.first(),
                    )
                val preferredLang = playerPreferences.preferredAudioLanguage.first()
                videoIds.forEach { id ->
                    launch { runCatching { getPlaybackStreams(id, targetHeight, preferredLang) } }
                }
            }
        }

        /**
         * The pager's single report of where the user is. Also the only place that decides to page
         * ahead.
         */
        fun updateCurrentIndex(index: Int) {
            val controller = queue ?: return
            controller.setCurrentIndex(index)
            _uiState.value = _uiState.value.copy(currentIndex = controller.currentIndex.value)

            prefetch
                .onViewportChanged(currentItemCount = controller.items.value.size, lastVisibleItemIndex = index)
                ?.let { loadMoreShorts() }
        }

        /** A reel counts as seen once it has actually been on screen for a moment, never when fetched. */
        fun onReelShown(videoId: String) {
            viewModelScope.launch(PerformanceDispatcher.diskIO) { feed.recordShown(videoId) }
        }

        /**
         * Streams for [videoId]; the `/player` response that carries them also names the reel, so
         * the queue learns its title, channel and view count from the same request.
         */
        suspend fun getPlaybackStreams(
            videoId: String,
            targetHeight: Int,
            preferredAudioLanguage: String,
        ): ShortPlaybackStreams? {
            val resolved = streams.resolve(videoId, targetHeight, preferredAudioLanguage) ?: return null
            resolved.details?.let { applyDetails(videoId, it) }
            return resolved
        }

        /** Drops [videoId]'s cached streams after a refusal, so recovery re-extracts fresh URLs. */
        fun invalidatePlaybackStreams(videoId: String) = streams.invalidate(videoId)

        suspend fun availableQualities(videoId: String): List<ShortVideoQuality> = streams.availableQualities(videoId)

        suspend fun availableAudioTracks(videoId: String): List<ShortAudioTrack> = streams.availableAudioTracks(videoId)

        suspend fun downloadFormats(
            videoId: String,
        ): Pair<List<PlayerResponse.StreamingData.Format>, List<PlayerResponse.StreamingData.Format>> = streams.downloadFormats(videoId)

        /** Total download size per `(resolution, codec)` pair. Pure: nothing here goes to the network. */
        suspend fun streamSizesFor(
            videoId: String,
            videoFormats: List<PlayerResponse.StreamingData.Format>,
            audioFormats: List<PlayerResponse.StreamingData.Format>,
        ): Map<String, Long> = StreamSizeEstimator.fromInnerTubeFormats(videoFormats, audioFormats, streams.durationMs(videoId) ?: 0L)

        /** Counts, avatar, timestamp and sound for the reel on screen — one overlay request, cached. */
        fun loadShortDetails(videoId: String) {
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                val overlay = runCatching { metadata.overlayFor(videoId) }.getOrNull() ?: return@launch
                val preferOriginal = playerPreferences.originalTitles.first()
                enrich(videoId) { it.withOverlay(overlay, preferOriginal) }
            }
        }

        /** The description sheet needs the watch page: description, absolute date, exact counts. */
        fun loadShortDescription(videoId: String) {
            val firstAttempt =
                synchronized(descriptionLoadAttempted) {
                    val added = descriptionLoadAttempted.add(videoId)
                    val max = if (tvMode) TV_MAX_DESCRIPTION_ATTEMPTS else MOBILE_MAX_DESCRIPTION_ATTEMPTS
                    while (descriptionLoadAttempted.size > max) {
                        descriptionLoadAttempted.remove(descriptionLoadAttempted.first())
                    }
                    added
                }
            if (!firstAttempt) return
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                val existing = _uiState.value.shorts.firstOrNull { it.id == videoId } ?: return@launch
                if (existing.description.isNotBlank() && existing.descriptionPage != null) return@launch
                val enriched = runCatching { repository.enrichFromWatchMetadata(existing.toVideo()) }.getOrNull()
                val page = runCatching { repository.getVideoDescription(videoId) }.getOrNull()
                if (enriched == null && page == null) return@launch
                enrich(videoId) { short ->
                    short.copy(
                        description = enriched?.description?.takeIf { it.isNotBlank() } ?: short.description,
                        uploadDate = enriched?.uploadDate?.takeIf { it.isNotBlank() } ?: short.uploadDate,
                        likeCount = enriched?.likeCount?.takeIf { it > 0 } ?: short.likeCount,
                        viewCount = enriched?.viewCount?.takeIf { it > 0 } ?: short.viewCount,
                        channelThumbnailUrl = enriched?.channelThumbnailUrl?.takeIf { it.isNotBlank() } ?: short.channelThumbnailUrl,
                        descriptionPage = page ?: short.descriptionPage,
                    )
                }
                // The description is the reel's AI signal, and it only arrives once the reel
                // settles: a disclosed reel leaves the queue here, and the pager slides onto
                // the next one. The reel may show briefly before its description lands.
                if (playerPreferences.aiFilterEnabled.first()) {
                    val disclosed = _uiState.value.shorts.firstOrNull { it.id == videoId }
                    if (disclosed?.hasAiDisclosure() == true) {
                        stashAiDropped(disclosed)
                        if (queue?.remove(videoId) != ShortsQueueChange.None) publishQueue()
                    }
                }
            }
        }

        /**
         * A sequence reel is an id until `/player` names it, so blocked channels and topics are
         * judged here as well as at page assembly; a reel that fails leaves the queue instead.
         */
        private suspend fun applyDetails(
            videoId: String,
            details: ShortDetails,
        ) {
            val dropped =
                feed.isBlocked(details.channelId, details.title, details.channelName) &&
                    (queue?.dropFiltered(videoId) ?: ShortsQueueChange.None) != ShortsQueueChange.None
            if (dropped) {
                publishQueue()
                return
            }
            val preferOriginal = playerPreferences.originalTitles.first()
            enrich(videoId) { short ->
                short.copy(
                    title = OriginalTextPolicy.streamTitle(details.title, short.title, preferOriginal).orEmpty(),
                    channelName = details.channelName.ifBlank { short.channelName },
                    channelId = details.channelId.ifBlank { short.channelId },
                    viewCount = details.viewCount ?: short.viewCount,
                    durationMs = details.durationMs ?: short.durationMs,
                )
            }
        }

        /** The overlay is translated like any list, `/player` is not, and the switch picks one (#1230). */
        private fun ShortVideo.withOverlay(
            overlay: ReelOverlay,
            preferOriginal: Boolean,
        ): ShortVideo =
            copy(
                title = OriginalTextPolicy.streamTitle(title, overlay.title, preferOriginal).orEmpty(),
                channelName = channelName.ifBlank { overlay.channelName.orEmpty() },
                channelId = channelId.ifBlank { overlay.channelId.orEmpty() },
                channelThumbnailUrl = overlay.channelAvatarUrl ?: channelThumbnailUrl,
                likeCount = overlay.likeCount ?: likeCount,
                commentCount = overlay.commentCount ?: commentCount,
                uploadDate = uploadDate.ifBlank { overlay.relativeTimestamp.orEmpty() },
                soundTitle = overlay.soundTitle ?: soundTitle,
                soundThumbnailUrl = overlay.soundThumbnailUrl ?: soundThumbnailUrl,
                soundTarget = overlay.soundTarget ?: soundTarget,
                soundVideoIds = overlay.soundVideoIds.ifEmpty { soundVideoIds },
                soundAudioVideoId = overlay.soundAudioVideoId ?: soundAudioVideoId,
                linkedVideo =
                    overlay.companionVideoId?.let { ShortLinkedVideo(it, overlay.companionVideoTitle) } ?: linkedVideo,
            )

        private fun enrich(
            videoId: String,
            transform: (ShortVideo) -> ShortVideo,
        ) {
            val existing = _uiState.value.shorts.firstOrNull { it.id == videoId } ?: return
            val enriched = transform(existing)
            if (enriched == existing) return
            if (queue?.applyEnrichment(listOf(enriched)) != ShortsQueueChange.None) publishQueue()
        }

        /**
         * Liking a short carries no learning signal: the deliberate "more like this" action is
         * what feeds the engine, and firing on the like too would double-count it.
         */
        suspend fun toggleLike(short: ShortVideo) {
            val video = short.toVideo()
            // The rail shows short.likeCount, which only moves when the reel is
            // enriched: without this the icon toggles but the number freezes.
            if (engagement.likeState(video.id).first() == "LIKED") {
                engagement.removeLike(video.id)
                enrich(video.id) { it.copy(likeCount = (it.likeCount - 1).coerceAtLeast(0)) }
            } else {
                engagement.like(video) {
                    enrich(video.id) { it.copy(likeCount = it.likeCount + 1) }
                }
            }
        }

        suspend fun toggleSubscription(
            channelId: String,
            channelName: String,
            channelThumbnail: String,
        ) = engagement.toggleSubscription(channelId, channelName, channelThumbnail)

        fun recordShortProgress(
            short: ShortVideo,
            positionMs: Long,
            durationMs: Long,
        ) {
            viewModelScope.launch(PerformanceDispatcher.diskIO) {
                val safeDuration =
                    when {
                        durationMs > 0L -> durationMs
                        short.durationMs >= 1_000L -> short.durationMs
                        else -> DEFAULT_REEL_DURATION_MS
                    }
                watchHistory.save(short, positionMs.coerceAtLeast(1_000L).coerceAtMost(safeDuration), safeDuration)
            }
        }

        /**
         * Terminal signal for a short the user swiped away from before the watch threshold fired.
         * Early abandonment emits SKIPPED — the engine's main source of negative watch evidence.
         */
        fun recordShortAbandoned(
            short: ShortVideo,
            positionMs: Long,
            durationMs: Long,
        ) {
            viewModelScope.launch(PerformanceDispatcher.diskIO) {
                val video = short.toVideo()
                val signal = ShortWatchClassifier.classifyAbandon(positionMs, durationMs, video.duration)
                recordShortView(
                    video,
                    positionMs,
                    counted =
                        signal?.interaction != InteractionType.SKIPPED && positionMs >= ShortWatchClassifier.MIN_SHORT_WATCH_MS,
                )
                signal ?: return@launch
            }
        }

        fun recordShortWatched(
            short: ShortVideo,
            positionMs: Long,
            durationMs: Long,
        ) {
            viewModelScope.launch(PerformanceDispatcher.diskIO) {
                val video = short.toVideo()
                val signal = ShortWatchClassifier.classify(positionMs, durationMs, video.duration)
                recordShortView(video, signal.position, counted = signal.interaction == InteractionType.WATCHED)
                watchHistory.save(short, signal.position, signal.safeDuration)
            }
        }

        private fun recordShortView(
            video: Video,
            watchedMs: Long,
            counted: Boolean,
        ) = Unit

        fun loadComments(videoId: String) = comments.load(videoId)

        fun selectCommentSort(
            videoId: String,
            sort: VideoCommentSort,
        ) = comments.selectSort(videoId, sort)

        fun loadCommentReplies(comment: Comment) {
            val currentShort = _uiState.value.shorts.getOrNull(_uiState.value.currentIndex) ?: return
            comments.loadReplies(currentShort.id, comment)
        }

        /** Opens a related chain from [short] and interleaves its first page right after the current reel. */
        fun wantMoreLikeThis(short: ShortVideo) {
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                try {
                    val page = feed.chainFrom(short)
                    if (queue?.mergeDiscovery(page) != ShortsQueueChange.None) publishQueue()
                    _snackbarMessage.value = context.getString(R.string.shorts_showing_more_like_this)
                } catch (e: Exception) {
                    Log.e(TAG, "Error signaling want more", e)
                }
            }
        }

        /** A reel the user stayed on becomes a weak seed for the chains that follow this session. */
        fun onReelDwelled(short: ShortVideo) = feed.noteDwell(short)

        fun onScreenVisible() {
            prefetch
                .onVisible(currentItemCount = queue?.items?.value?.size ?: 0, feedReady = queue != null)
                ?.let { loadMoreShorts() }
        }

        fun onScreenHidden() = prefetch.onHidden()

        /** "Don't show this channel": the same permanent block the Home feed's sheet applies. */
        fun blockChannel(short: ShortVideo) {
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                try {
                    // A handle in place of the channel id would block a key no feed matches.
                    val metadata = if (short.channelId.startsWith("UC")) null else repository.getLiveWatchMetadata(short.id)
                    val channelId = metadata?.channelId.orEmpty().ifBlank { short.channelId }
                    check(channelId.isNotBlank()) { context.getString(R.string.channel_metadata_unavailable) }
                    val channelName = metadata?.channelName.orEmpty().ifBlank { short.channelName }
                    sessionExclusions.blockChannel(channelId, channelName)
                    dropChannel(channelId)
                    FeedInvalidationBus.emit(FeedInvalidationBus.Event.ChannelBlocked(channelId, short.id))
                    _snackbarMessage.value = context.getString(R.string.channel_blocked_toast, channelName)
                } catch (e: Exception) {
                    Log.e(TAG, "Error blocking channel", e)
                    _snackbarMessage.value = context.getString(R.string.quick_actions_error_template, e.message)
                }
            }
        }

        private fun dropChannel(channelId: String) {
            feed.evictChannel(channelId)
            if (queue?.removeChannel(channelId) != ShortsQueueChange.None) publishQueue()
        }

        /**
         * Drops every queued short already known to be AI-disclosed — from its list response
         * or its loaded description — stashing each for filter-off. The anchor is not spared:
         * the order is that AI-disclosed content must not show at all.
         */
        private fun dropAiDisclosedShorts(): Boolean {
            val controller = queue ?: return false
            val disclosed = controller.items.value.filter { it.hasAiDisclosure() }
            if (disclosed.isEmpty()) return false
            disclosed.forEach { stashAiDropped(it) }
            var changed = false
            disclosed.forEach { if (controller.remove(it.id) != ShortsQueueChange.None) changed = true }
            return changed
        }

        /** Stashes a dropped AI-disclosed short for filter-off, oldest out past the cap. */
        private fun stashAiDropped(short: ShortVideo) {
            synchronized(aiDroppedShorts) {
                aiDroppedShorts.remove(short.id)
                aiDroppedShorts[short.id] = short
                val max = if (tvMode) TV_MAX_AI_DROPPED else MOBILE_MAX_AI_DROPPED
                while (aiDroppedShorts.size > max) {
                    aiDroppedShorts.remove(aiDroppedShorts.keys.first())
                }
            }
        }

        /** Puts the stashed AI-disclosed shorts back at the tail of the queue. */
        private fun restoreAiDisclosedShorts(): Boolean {
            if (aiDroppedShorts.isEmpty()) return false
            val controller = queue ?: return false
            val restored = controller.reinsert(aiDroppedShorts.values.toList()) != ShortsQueueChange.None
            aiDroppedShorts.clear()
            return restored
        }

        fun notInterested(short: ShortVideo) {
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                try {
                    val video = short.toVideo()
                    sessionExclusions.markNotInterested(video)
                    FeedInvalidationBus.emit(FeedInvalidationBus.Event.NotInterested(video.id, video.channelId))

                    queue?.remove(short.id)
                    publishQueue()

                    _snackbarMessage.value = context.getString(R.string.shorts_showing_less_like_this)
                } catch (e: Exception) {
                    Log.e(TAG, "Error marking not interested", e)
                }
            }
        }

        companion object {
            private const val TAG = "ShortsViewModel"

            private const val COMMENTS_FETCH_TIMEOUT_MS = 10_000L

            private const val DEFAULT_REEL_DURATION_MS = 60_000L
            private const val SHORTS_SHED_ID = "shorts-retained-state"
            private const val TV_MAX_DESCRIPTION_ATTEMPTS = 200
            private const val MOBILE_MAX_DESCRIPTION_ATTEMPTS = 1_000
            private const val TV_MAX_AI_DROPPED = 60
            private const val MOBILE_MAX_AI_DROPPED = 200
        }
    }

data class ShortsUiState(
    val shorts: List<ShortVideo> = emptyList(),
    val currentIndex: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
)
