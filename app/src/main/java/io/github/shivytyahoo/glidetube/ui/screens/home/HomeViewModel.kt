package io.github.shivytyahoo.glidetube.ui.screens.home

import android.content.Context
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.engagement.FeedExclusions
import io.github.shivytyahoo.glidetube.data.engagement.FeedInvalidationBus
import io.github.shivytyahoo.glidetube.data.feed.FeedPrefetchQueue
import io.github.shivytyahoo.glidetube.data.feed.FeedPrefetchRequest
import io.github.shivytyahoo.glidetube.data.local.CachedHomeVideo
import io.github.shivytyahoo.glidetube.data.local.GuestTasteStore
import io.github.shivytyahoo.glidetube.data.local.HomeFeedCacheFilters
import io.github.shivytyahoo.glidetube.data.local.HomeFeedCacheRepository
import io.github.shivytyahoo.glidetube.data.local.LocalDataManager
import io.github.shivytyahoo.glidetube.data.local.SessionHistory
import io.github.shivytyahoo.glidetube.data.local.VideoHistoryEntry
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.model.toVideo
import io.github.shivytyahoo.glidetube.data.repository.YouTubeRepository
import io.github.shivytyahoo.glidetube.data.repository.needsChannelMetadata
import io.github.shivytyahoo.glidetube.data.shorts.ShortsFeedRepository
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.innertube.pages.ServerFeedPage
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItemOwner
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.ChipFeedContext
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.HomeChipFeeds
import io.github.shivytyahoo.glidetube.ui.screens.home.chips.HomeChipsState
import io.github.shivytyahoo.glidetube.utils.MemoryPressureShed
import io.github.shivytyahoo.glidetube.utils.PerformanceDispatcher
import io.github.shivytyahoo.glidetube.utils.ShivLog
import io.github.shivytyahoo.glidetube.utils.ThumbnailUrlResolver
import io.github.shivytyahoo.glidetube.utils.traced
import io.github.shivytyahoo.glidetube.utils.withoutAiDisclosed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/** Cards a load-more attempt found but did not show yet, with why each is there. */
private class HeldPage(
    val videos: List<Video>,
    val origins: Map<String, HomeCardOrigin>,
)

private class PrefetchAttempt(
    val outcome: LoadMoreOutcome,
    val held: HeldPage? = null,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val repository: YouTubeRepository,
        private val accountSubscriptions: io.github.shivytyahoo.glidetube.data.account.AccountSubscriptions,
        private val shortsRepository: ShortsFeedRepository,
        private val playerPreferences: io.github.shivytyahoo.glidetube.data.local.PlayerPreferences,
        private val shortsQueueHandoff: io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueHandoff,
        private val persistentHomeFeedCache: HomeFeedCacheRepository,
        private val sessionExclusions: io.github.shivytyahoo.glidetube.data.engagement.SessionExclusions,
        private val viewHistory: SessionHistory,
        private val chipFeeds: HomeChipFeeds,
        private val searchHistory: io.github.shivytyahoo.glidetube.data.local.SearchHistoryRepository,
        private val guestFeed: GuestHomeFeed,
        private val tasteStore: GuestTasteStore,
        private val localDataManager: LocalDataManager,
        savedStateHandle: SavedStateHandle,
        @ApplicationContext private val appContext: Context,
    ) : ViewModel() {
        fun shortsShelfSource(
            shelf: List<io.github.shivytyahoo.glidetube.data.model.Video>,
            tapped: io.github.shivytyahoo.glidetube.data.model.Video,
        ) = shortsQueueHandoff.sourceForShelf(shelf, tapped)

        companion object {
            private const val TAG = "HomeViewModel"
            private const val UI_STATE_SUBSCRIPTION_TIMEOUT_MS = 5_000L
            private const val MAX_RELATED_SEEDS = 4
            private const val MIN_PAGE_SIZE = 8
            private const val LOAD_MORE_GRAPH_SEEDS = 3

            private const val GUEST_FALLBACK_QUERY_POOL = 10
            private const val GUEST_FALLBACK_MAX_VIDEOS = 24
            private const val GUEST_FALLBACK_PAGE_SIZE = 12
            private const val GUEST_FALLBACK_TIMEOUT_MS = 15_000L

            // A view is settled — its position will not move again — once finished, or
            // five minutes old, or superseded by a newer entry.
            private const val SETTLED_VIEW_STALE_MS = 5 * 60 * 1000L

            // Saved rows of each source ranked again on load-more; the best of them fill the page.
            private const val RESERVE_RERANK_PER_SOURCE = 16
            private const val MAX_SAVED_SEEDS = 5
            private const val SAVED_RELATED_SLOTS = 8

            // Never-dry load-more: fallback related pass seeded from feed + saved interests.
            private const val LOAD_MORE_FALLBACK_SEEDS = 4
            private const val FEED_SEED_POOL = 30
            private const val LATE_SUBS_MAX = 8
            private const val LATE_SUBS_PER_CHANNEL = 5

            // Before the grid reports its viewport the first screen is still in view; never shift it.
            private const val LATE_SUBS_MIN_INDEX = 5
            private const val SNAPSHOT_FEED_DEBOUNCE_MS = 2_000L

            // Trace section the Home refresh benchmark reads (#1301).
            private const val TRACE_WAVE1 = "home.wave1"

            // Next pages of earlier searches a short load-more page may fetch.
            private const val DEEPER_SEARCH_PAGES = 2
            private const val SEARCH_TIMEOUT_MS = 6_000L
            private const val SERVER_FEED_TIMEOUT_MS = 20_000L
            private const val STALE_LOAD_MS = 30_000L
            private const val TV_PREFETCH_AHEAD_VIDEO_COUNT = 12
            private const val TV_PREFETCH_TRIGGER_REMAINING_VIDEOS = 5

            // Channel-metadata enrichment of a freshly loaded page: how many
            // cards a batch covers, and how many fetches run at once.
            private const val ENRICH_BATCH_LIMIT = 10
            private const val ENRICH_PARALLELISM = 4
            private const val TV_ENRICH_BATCH_LIMIT = 4
            private const val TV_ENRICH_PARALLELISM = 2
            private const val HOME_SHED_ID = "home-chip-feeds"
        }

        private val channelMetadataEnrichmentInFlight =
            java.util.concurrent.ConcurrentHashMap
                .newKeySet<String>()

        private val _uiState = MutableStateFlow(HomeUiState())

        // The AI Filter re-derives what the screen sees from the unfiltered lists below, so
        // flipping it hides or restores AI-disclosed cards in memory: the raw feed, the
        // caches and the load-more state never lose a hidden video to the toggle.
        val uiState: StateFlow<HomeUiState> =
            combine(_uiState, playerPreferences.aiFilterEnabled) { state, aiFilter ->
                val unique = state.withUniqueLazyContent()
                if (!aiFilter) {
                    unique
                } else {
                    unique.copy(
                        videos = unique.videos.withoutAiDisclosed(true),
                        shorts = unique.shorts.withoutAiDisclosed(true),
                        shelves =
                            unique.shelves.mapNotNull { shelf ->
                                shelf
                                    .copy(videos = shelf.videos.withoutAiDisclosed(true))
                                    .takeIf { it.videos.isNotEmpty() }
                            },
                    )
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(UI_STATE_SUBSCRIPTION_TIMEOUT_MS),
                initialValue = _uiState.value.withUniqueLazyContent(),
            )

        private var isInitialized = false

        // A TV's SoC works far harder per card than a phone's: page in smaller steps there.
        private val isTvDevice =
            io.github.shivytyahoo.glidetube.platform.DeviceFormFactorDetector
                .detect(appContext) == io.github.shivytyahoo.glidetube.platform.DeviceFormFactor.TV

        private val homePrefetchQueue =
            FeedPrefetchQueue(
                prefetchAheadItemCount =
                    if (isTvDevice) {
                        TV_PREFETCH_AHEAD_VIDEO_COUNT
                    } else {
                        HOME_PREFETCH_AHEAD_VIDEO_COUNT
                    },
                triggerRemainingItems = if (isTvDevice) TV_PREFETCH_TRIGGER_REMAINING_VIDEOS else HOME_PREFETCH_TRIGGER_REMAINING_VIDEOS,
            )
        private val homePrefetchWorkerLock = Any()
        private var homePrefetchJob: Job? = null

        private var subsBacklog: List<Video> = emptyList()

        private var wave2Job: Job? = null

        @Volatile private var feedLoadStartedMs = 0L
        private var feedJob: Job? = null
        private var subsTopUpJob: Job? = null
        private var neighbourJob: Job? = null
        private var visibleMetadataJob: Job? = null

        // The guest feed's seed pool: spent by load-more, rebuilt on every load so a refresh
        // starts from a different point instead of the same list.
        private var guestSeedRotation = 0
        private var guestFallbackPool: GuestFallbackPool? = null
        private var isGuestFallbackFeed = false
        private var isGuestEngineFeed = false

        /** The latest local watch history; the guest feed's seeds. */
        @Volatile
        private var latestHistory: List<VideoHistoryEntry> = emptyList()

        // Changes with every feed load, so work cancelled by leaving Home can tell it from a reload.
        @Volatile
        private var feedGeneration = 0

        /** The Settings opt-in for local menus while signed in; read by applyLocalFeatures. */
        @Volatile
        private var localFeaturesOptIn = false

        // The server feed's next-page token; null when the server has no page loaded or left.
        @Volatile
        private var serverContinuation: String? = null

        private val refreshFailureEvents = Channel<Unit>(Channel.CONFLATED)

        /** A refresh that failed while the old feed stayed on screen. */
        internal val refreshFailures: Flow<Unit> = refreshFailureEvents.receiveAsFlow()

        @Volatile
        private var lastVisibleVideoIndex = -1
        private var savedInterestJob: Job? = null

        private val watchedVideoIds = MutableStateFlow<Set<String>>(emptySet())
        private val watchedShortIds = MutableStateFlow<Set<String>>(emptySet())

        /** The chips above the feed and what the selected one shows. */
        internal val chips: StateFlow<HomeChipsState> = chipFeeds.state

        fun selectChip(key: String) = chipFeeds.select(key)

        fun refreshSelectedChip() = chipFeeds.refreshSelected()

        fun retryChipLoadMore() = chipFeeds.retryLoadMore()

        fun onChipViewportChanged(lastVisibleVideoIndex: Int) = chipFeeds.loadMoreIfNearEnd(lastVisibleVideoIndex)

        fun enrichChipVideo(video: Video) = chipFeeds.enrichVisible(video)

        /**
         * Discover/Live/More show for guests, and for signed-in users who opt in (Settings).
         * The feed itself never changes: signed in, it stays the server feed.
         */
        private fun applyLocalFeatures() {
            val enabled = !YouTube.isSignedIn() || localFeaturesOptIn
            _uiState.update { if (it.showLocalFeatures == enabled) it else it.copy(showLocalFeatures = enabled) }
            chipFeeds.setLocalFeaturesEnabled(enabled)
        }

        init {
            chipFeeds.attach(
                scope = viewModelScope,
                savedState = savedStateHandle,
                context = ChipFeedContext(::cacheFilters, ::feedExclusions) { watchedVideoIds.value },
                isTv = isTvDevice,
            )
            // Foreground memory pressure sheds the chip cache and its attempt ids; the
            // visible feed and the selected chip's published list stay untouched.
            MemoryPressureShed.register(HOME_SHED_ID) { critical -> chipFeeds.shedRetainedState(critical) }
            // A content country or language change must reload the feed: the new
            // locale applies to the next request, but the visible feed is the old
            // locale's until it is re-fetched. The first emission is the stored
            // locale, not a change, so it is dropped.
            viewModelScope.launch {
                combine(
                    playerPreferences.contentLanguage,
                    playerPreferences.trendingRegion,
                ) { language, region -> language to region }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { refreshFeed() }
            }
            // The opt-in for local menus while signed in: the chips follow it live, no restart.
            viewModelScope.launch {
                playerPreferences.showLocalFeaturesWhenSignedIn.collect { enabled ->
                    localFeaturesOptIn = enabled
                    applyLocalFeatures()
                }
            }
            // The AI Filter reaches the chip feeds through the same live handoff: the chip
            // cache keeps the raw pages, so a flip re-publishes from it instead of refetching.
            viewModelScope.launch {
                playerPreferences.aiFilterEnabled.collect { enabled ->
                    chipFeeds.setAiFilterEnabled(enabled)
                }
            }
            if (HomeFeedCache.isFresh()) {
                _uiState.update {
                    it.copy(
                        videos = HomeFeedCache.videos,
                        shorts = HomeFeedCache.shorts,
                        isLoading = false,
                        isFlowFeed = true,
                        lastRefreshTime = HomeFeedCache.timestamp,
                    )
                }
            } else {
                hydratePersistentHomeFeed()
                loadFlowFeed(forceRefresh = true)
            }
        }

        fun initialize(context: Context) {
            if (isInitialized) return
            isInitialized = true

            viewModelScope.launch(PerformanceDispatcher.diskIO) {
                combine(
                    viewHistory.getVideoHistoryFlow(),
                    playerPreferences.hideWatchedVideosFromHome,
                    playerPreferences.watchedThreshold,
                    playerPreferences.continueWatchingEnabled,
                    playerPreferences.hideWatchedShorts,
                ) { history, hideWatched, threshold, continueWatchingEnabled, hideWatchedShorts ->
                    latestHistory = history
                    filterHomeHistory(
                        history = history,
                        hideWatchedVideos = hideWatched,
                        watchedThreshold = threshold,
                        continueWatchingEnabled = continueWatchingEnabled,
                        hideWatchedShorts = hideWatchedShorts,
                    )
                }.collect { result ->
                    watchedVideoIds.value = result.watchedVideoIds
                    watchedShortIds.value = result.watchedShortIds
                    _uiState.update { state ->
                        val videos = state.videos.filterWatched(result.watchedVideoIds)
                        val shorts = state.shorts.filterWatched(result.watchedShortIds)
                        if (videos != state.videos || shorts != state.shorts) {
                            HomeFeedCache.update(videos, shorts)
                        }
                        state.copy(
                            videos = videos,
                            shorts = shorts,
                            continueWatchingVideos = result.continueWatchingVideos,
                        )
                    }
                    // The taste learns here, lazily, from the history that already exists:
                    // no player file is touched, and nothing is learned while history is off.
                    // Signed in, nothing local is built: the server feed is the feed, so the
                    // taste is never learned and the greeting stays empty.
                    if (!YouTube.isSignedIn()) {
                        learnSettledViews(latestHistory)
                        val watchedTodayMs = localDataManager.watchLedger.first()[LocalDate.now()] ?: 0L
                        val minutesToday = (watchedTodayMs / 60_000).toInt()
                        val words = tasteStore.interests()
                        _uiState.update { state ->
                            if (state.todayWatchedMinutes == minutesToday && state.interests == words) {
                                state
                            } else {
                                state.copy(todayWatchedMinutes = minutesToday, interests = words)
                            }
                        }
                    }
                }
            }

            viewModelScope.launch {
                FeedInvalidationBus.events.collect { event ->
                    when (event) {
                        is FeedInvalidationBus.Event.ChannelBlocked -> {
                            dropChannelFromFeed(event.channelId, event.videoId)
                        }

                        is FeedInvalidationBus.Event.ChannelUnsubscribed -> {
                            dropChannelFromFeed(event.channelId)
                        }

                        is FeedInvalidationBus.Event.NotInterested -> {
                            HomeFeedCache.filterOut(videoId = event.videoId)
                            subsBacklog = subsBacklog.filter { it.id != event.videoId && it.channelId != event.channelId }
                            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                                persistentHomeFeedCache.deleteVideo(event.videoId)
                            }
                            _uiState.update { state ->
                                state.copy(
                                    videos = state.videos.filter { it.id != event.videoId },
                                    shorts = state.shorts.filter { it.id != event.videoId },
                                )
                            }
                            // Full clear — topic signals changed, discovery queries will differ
                            shortsRepository.clearCaches()
                        }

                        is FeedInvalidationBus.Event.AccountChanged -> {
                            reloadFeed()
                        }

                        is FeedInvalidationBus.Event.MarkedWatched -> {
                            HomeFeedCache.filterOut(videoId = event.videoId)
                            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                                persistentHomeFeedCache.deleteVideo(event.videoId)
                            }
                            _uiState.update { state ->
                                state.copy(
                                    videos = state.videos.filter { it.id != event.videoId },
                                    shorts = state.shorts.filter { it.id != event.videoId },
                                )
                            }
                        }
                    }
                }
            }

            viewModelScope.launch {
                playerPreferences.homeSubscriptionsEnabled
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { reloadFeed() }
            }

            viewModelScope.launch {
                playerPreferences.effectiveHomeShortsShelfEnabled.distinctUntilChanged().collect { enabled ->
                    if (!enabled) {
                        _uiState.update { it.copy(shorts = emptyList()) }
                    } else if (_uiState.value.shorts.isEmpty() && !_uiState.value.isLoading) {
                        reloadFeed()
                    }
                }
            }
        }

        override fun onCleared() {
            MemoryPressureShed.unregister(HOME_SHED_ID)
            super.onCleared()
        }

        fun onHomeVisible() {
            val state = _uiState.value
            startHomePrefetch(
                homePrefetchQueue.onVisible(
                    currentItemCount = state.videos.size,
                    feedReady = state.isReadyForPrefetch(),
                ),
            )
        }

        fun onHomeHidden() {
            homePrefetchQueue.onHidden()
            synchronized(homePrefetchWorkerLock) {
                homePrefetchJob?.cancel()
            }

            wave2Job?.cancel()
            savedInterestJob?.cancel()
            _uiState.update { it.copy(isLoadingMore = false) }
        }

        fun onHomeViewportChanged(lastVisibleVideoIndex: Int) {
            this.lastVisibleVideoIndex = lastVisibleVideoIndex
            trimRetainedFeedIfTv(lastVisibleVideoIndex)
            val state = _uiState.value
            if (!state.isReadyForPrefetch()) return
            startHomePrefetch(
                homePrefetchQueue.onViewportChanged(
                    currentItemCount = state.videos.size,
                    lastVisibleItemIndex = lastVisibleVideoIndex,
                ),
            )
        }

        /**
         * The TV feed cap: an endless feed is an unbounded list, and on a
         * 2 GB TV that list is RAM the player needs. Rows far above the
         * viewport are dropped once the feed passes
         * [TvMemoryPolicy.TV_MAX_RETAINED_VIDEOS]; the look-back rows stay so
         * scrolling back still works, and load-more refetches the tail.
         */
        private fun trimRetainedFeedIfTv(lastVisibleVideoIndex: Int) {
            if (!isTvDevice) return
            val current = _uiState.value
            val trimmed = TvMemoryPolicy.trimFeedForTv(current.videos, lastVisibleVideoIndex)
            if (trimmed === current.videos) return
            // Rows left the head: the viewport index and the prefetch target are absolute
            // counts, so both move down or the next viewport report trims the wrong rows
            // and the queue re-arms against a target the window can never reach.
            val droppedFromHead = current.videos.indexOfFirst { it.id == trimmed.firstOrNull()?.id }.coerceAtLeast(0)
            val keptIds = trimmed.mapTo(HashSet()) { it.id }
            var applied = false
            _uiState.update { state ->
                if (state.videos === current.videos) {
                    applied = true
                    HomeFeedCache.update(trimmed, state.shorts)
                    state.copy(
                        videos = trimmed,
                        origins = state.origins.filterKeys { it in keptIds },
                    )
                } else {
                    applied = false
                    state
                }
            }
            if (applied && droppedFromHead > 0) {
                this.lastVisibleVideoIndex = (lastVisibleVideoIndex - droppedFromHead).coerceAtLeast(0)
                homePrefetchQueue.onHeadDropped(droppedFromHead)
            }
        }

        private fun HomeUiState.isReadyForPrefetch(): Boolean = videos.isNotEmpty() && !isLoading && isFlowFeed && hasMorePages

        private fun startHomePrefetch(request: FeedPrefetchRequest?) {
            request ?: return
            val worker =
                synchronized(homePrefetchWorkerLock) {
                    if (homePrefetchJob?.isCompleted == false) return
                    viewModelScope
                        .launch(
                            context = PerformanceDispatcher.networkIO,
                            start = CoroutineStart.LAZY,
                        ) {
                            drainHomePrefetchQueue(request.generation)
                        }.also { homePrefetchJob = it }
                }
            worker.start()
        }

        private suspend fun drainHomePrefetchQueue(generation: Int) {
            var pagesLoaded = 0
            var attempt = 0
            var held: HeldPage? = null
            var allowRestart = true
            try {
                wave2Job?.takeIf { it.isActive }?.join()
                while (pagesLoaded < HOME_PREFETCH_MAX_PAGES_PER_RUN) {
                    val state = _uiState.value
                    val request = homePrefetchQueue.currentRequest(state.videos.size) ?: break
                    if (request.generation != generation || !state.hasMorePages) break

                    _uiState.update { it.copy(isLoadingMore = true, loadMoreFailed = false) }
                    attempt++
                    val result = loadNextPrefetchPage(generation, held, lastAttempt = attempt >= HOME_PREFETCH_EMPTY_PAGE_RETRIES)
                    held = result.held
                    if (!homePrefetchQueue.isCurrent(generation)) break

                    // A page that appended nothing leaves the feed at the same length, so the
                    // viewport index cannot change and nothing would re-arm this queue. Retry a
                    // few times — each attempt rotates queries and seeds — before giving up.
                    when (val step = nextLoadMoreStep(result.outcome, attempt)) {
                        LoadMoreStep.DONE -> {
                            pagesLoaded++
                        }

                        LoadMoreStep.RETRY -> {
                            if (result.outcome == LoadMoreOutcome.EXHAUSTED) delay(HOME_PREFETCH_EMPTY_PAGE_BACKOFF_MS * attempt)
                        }

                        LoadMoreStep.END_FEED, LoadMoreStep.STOP_FAILED -> {
                            _uiState.update {
                                if (step == LoadMoreStep.END_FEED) it.copy(hasMorePages = false) else it.copy(loadMoreFailed = true)
                            }
                            Log.w(TAG, "Load-more stopped: $step after $attempt attempts at ${state.videos.size} cards")
                            allowRestart = false
                            break
                        }
                    }
                }
                if (pagesLoaded >= HOME_PREFETCH_MAX_PAGES_PER_RUN) {
                    allowRestart = false
                }
            } catch (cancellation: CancellationException) {
                allowRestart = false
                throw cancellation
            } finally {
                val workerJob = currentCoroutineContext()[Job]
                val ownsLoadingState =
                    synchronized(homePrefetchWorkerLock) {
                        if (homePrefetchJob === workerJob) {
                            homePrefetchJob = null
                            true
                        } else {
                            false
                        }
                    }
                if (ownsLoadingState) {
                    _uiState.update { it.copy(isLoadingMore = false) }
                    if (allowRestart) {
                        startHomePrefetch(homePrefetchQueue.currentRequest(_uiState.value.videos.size))
                    }
                }
            }
        }

        /** The viewer's retry after a load-more that failed; the next scroll retries too. */
        fun retryLoadMore() {
            _uiState.update { it.copy(loadMoreFailed = false) }
            startHomePrefetch(homePrefetchQueue.currentRequest(_uiState.value.videos.size))
        }

        private fun resetHomePrefetch() {
            homePrefetchQueue.reset()
            guestFallbackPool = null
            isGuestFallbackFeed = false
            isGuestEngineFeed = false
            synchronized(homePrefetchWorkerLock) {
                homePrefetchJob?.cancel()
            }
            _uiState.update { it.copy(isLoadingMore = false, loadMoreFailed = false) }
        }

        fun removeContinueWatchingEntry(videoId: String) {
            viewModelScope.launch {
                viewHistory.clearVideoHistory(videoId)
            }
        }

        private fun dropChannelFromFeed(
            channelId: String,
            videoId: String? = null,
        ) {
            HomeFeedCache.filterOut(channelId = channelId, videoId = videoId)
            subsBacklog = subsBacklog.filter { it.channelId != channelId }
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                persistentHomeFeedCache.deleteChannel(channelId)
                videoId?.let { persistentHomeFeedCache.deleteVideo(it) }
            }
            _uiState.update { state ->
                state.copy(
                    videos = state.videos.filter { it.id != videoId && it.channelId != channelId },
                    shorts = state.shorts.filter { it.id != videoId && it.channelId != channelId },
                )
            }
            // Targeted eviction — preserves other channel caches in discovery engine
            shortsRepository.evictChannel(channelId)
        }

        private suspend fun subscriptionScope(): HomeSubscriptionScope =
            HomeSubscriptionScope.of(
                subscriptions = accountSubscriptions.ids.value,
                showOnHome = playerPreferences.homeSubscriptionsEnabled.first(),
            )

        private suspend fun feedExclusions(): FeedExclusions = sessionExclusions.snapshot().hidingChannels(subscriptionScope().hidden)

        private suspend fun cacheFilters(): HomeFeedCacheFilters =
            HomeFeedCacheFilters(watchedVideoIds = watchedVideoIds.value, exclusions = feedExclusions())

        private fun hydratePersistentHomeFeed() {
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                // One-time: the retired local engine's cached feed must never pose as
                // the server feed. Wipe both home caches once, on the first run of
                // the server-feed build, before anything can hydrate from them.
                val migrations =
                    appContext.getSharedPreferences(
                        "glidetube_migrations",
                        android.content.Context.MODE_PRIVATE,
                    )
                if (!migrations.getBoolean("server_feed_v1", false)) {
                    runCatching { persistentHomeFeedCache.clearAll() }
                    HomeFeedCache.clear()
                    migrations.edit().putBoolean("server_feed_v1", true).apply()
                }
                val cached =
                    runCatching {
                        persistentHomeFeedCache.loadLastFeed(cacheFilters())
                    }.getOrElse { emptyList() }
                if (cached.isEmpty()) return@launch

                // Shown before any network call: the collaboration avatars fill in after (#1301).
                var shownIds = emptyList<String>()
                _uiState.update { state ->
                    if (state.videos.isNotEmpty()) return@update state
                    val videos = cached.filterWatched(watchedVideoIds.value)
                    shownIds = videos.map { it.id }
                    HomeFeedCache.update(videos, state.shorts)
                    state.copy(
                        videos = videos,
                        isFlowFeed = true,
                        error = null,
                        lastRefreshTime = System.currentTimeMillis(),
                    )
                }
                if (shownIds.isEmpty()) return@launch
                val hydratedCached = repository.enrichLikelyCollabAvatarStacks(cached, limit = 8)
                if (hydratedCached != cached) {
                    val hydratedById = hydratedCached.associateBy { it.id }
                    _uiState.update { state ->
                        if (state.videos.map { it.id } != shownIds) return@update state
                        state.copy(videos = state.videos.map { hydratedById[it.id] ?: it })
                    }
                }
                enrichVisibleChannelMetadata(hydratedCached)?.let {
                    persistentHomeFeedCache.saveLastFeed(it)
                }
            }
        }

        /**
         * A refresh must show new videos, not the same list again: the videos the previous
         * feed showed are dropped, and the continuation pages top the list back up so the
         * refreshed feed stays full. When the filtered list would come back empty, the
         * server's own list is kept instead — a refresh never blanks the feed.
         */
        private suspend fun refreshServerPage(
            firstPage: ServerFeedPage,
            previousIds: Set<String>,
        ): ServerFeedPage {
            if (previousIds.isEmpty() || firstPage.videos.isEmpty()) return firstPage
            val seen = previousIds.toMutableSet()
            val videos = firstPage.videos.filterNot { it.id in seen }.toMutableList()
            if (videos.size == firstPage.videos.size) return firstPage
            var continuation = firstPage.continuation
            var extraFetches = 0
            while (videos.size < firstPage.videos.size && continuation != null && extraFetches < 2) {
                extraFetches++
                val next =
                    withTimeoutOrNull(SERVER_FEED_TIMEOUT_MS) {
                        YouTube.serverHome(continuation = continuation).getOrNull()
                    } ?: break
                continuation = next.continuation
                videos += next.videos.filterNot { it.id in seen }.onEach { seen += it.id }
            }
            if (videos.isEmpty()) return firstPage
            return firstPage.copy(videos = videos, continuation = continuation)
        }

        /**
         * Coming back to a home load that has been running far past its budget
         * (the app was backgrounded mid-stall, so its timeouts never landed)
         * restarts it instead of leaving the spinner parked on a dead request.
         */
        fun restartStaleLoadOnResume() {
            val started = feedLoadStartedMs
            if (!_uiState.value.isLoading || started == 0L) return
            if (System.currentTimeMillis() - started < STALE_LOAD_MS) return
            ShivLog.i("home load stale on resume, restarting")
            loadFlowFeed(forceRefresh = true)
        }

        fun loadFlowFeed(forceRefresh: Boolean = false) {
            if (_uiState.value.isLoading && !forceRefresh) return

            wave2Job?.cancel()
            feedJob?.cancel()
            subsTopUpJob?.cancel()
            visibleMetadataJob?.cancel()
            feedGeneration++
            resetHomePrefetch()
            serverContinuation = null
            val signedIn = YouTube.isSignedIn()
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    isGuest = !signedIn,
                    // Signed in, the server feed is the feed: drop any local taste a guest
                    // session left behind instead of showing it under the server feed.
                    todayWatchedMinutes = if (signedIn) 0 else it.todayWatchedMinutes,
                    interests = if (signedIn) emptyList() else it.interests,
                    shelves = if (signedIn) emptyList() else it.shelves,
                )
            }
            // Sign-in state can change between loads; the menus follow it.
            applyLocalFeatures()

            feedLoadStartedMs = System.currentTimeMillis()
            YouTube.homeFeedLoading = true
            feedJob =
                viewModelScope.launch(PerformanceDispatcher.networkIO) {
                    val loadStartMs = System.currentTimeMillis()
                    // A refresh must not show the same list again: the videos on screen now are
                    // excluded from the next guest feed, and the seed rotation moves its start.
                    val previousFeedIds = _uiState.value.videos.mapTo(HashSet()) { it.id }
                    ShivLog.i("home load start signedIn=${YouTube.isSignedIn()}")
                    var page =
                        withTimeoutOrNull(SERVER_FEED_TIMEOUT_MS) {
                            YouTube.serverHome().getOrNull()
                        }
                    // A guest browse that parsed fine but came back empty is the
                    // history nudge, not a walled visitor: YouTube personalises
                    // the WEB home from the visitor's server-side watch history,
                    // and guests record none (both history beacons require
                    // sign-in), so every fresh visitor gets the same empty grid.
                    // No retry or re-roll can fill it — verified live against
                    // youtubei across fresh visitors, clients and regions — so
                    // an empty guest page goes straight to the fallback below
                    // instead of burning the re-roll budget and ~7s of retries.
                    // A failed load (page == null) still retries, and a signed-in
                    // empty page still retries: that one can be a cold start.
                    val signedIn = YouTube.isSignedIn()
                    var attempt = 0
                    // One retry: each attempt already carries a 15 s call budget, so a
                    // second retry only stacks another stall in front of the viewer.
                    while (
                        (page == null || (signedIn && page.videos.isEmpty() && page.shorts.isEmpty())) &&
                        attempt < 1
                    ) {
                        attempt++
                        delay(1500L)
                        page =
                            withTimeoutOrNull(SERVER_FEED_TIMEOUT_MS) {
                                YouTube.serverHome().getOrNull()
                            }
                        ShivLog.i("home load retry $attempt page=${if (page == null) "null" else "ok"} videos=${page?.videos?.size ?: -1}")
                    }
                    ShivLog.i(
                        "home load end page=${if (page == null) "null" else "ok"} " +
                            "videos=${page?.videos?.size ?: -1} after ${System.currentTimeMillis() - loadStartMs}ms",
                    )
                    if (page == null || (page.videos.isEmpty() && page.shorts.isEmpty())) {
                        if (!YouTube.isSignedIn()) {
                            // The server browse serves no feed to this visitor, so the feed is
                            // built on the device instead, from what was watched and searched
                            // here: related videos, liked channels, keyword searches. It works
                            // from the first open — starter topics seed it until the taste
                            // learns — and improves as more is watched. The playlist pool
                            // below stays as the last resort.
                            learnFromRecentSearches()
                            val engineFeed =
                                withTimeoutOrNull(GUEST_FALLBACK_TIMEOUT_MS) {
                                    guestFeed.buildGuestFeed(
                                        n = GUEST_FALLBACK_MAX_VIDEOS,
                                        skip = previousFeedIds,
                                        history = latestHistory,
                                        filters = { cacheFilters() },
                                        lightMode = isTvDevice,
                                    )
                                }
                            val engineVideos =
                                engineFeed?.videos.orEmpty().filterWatched(watchedVideoIds.value)
                            if (engineVideos.isNotEmpty()) {
                                isGuestEngineFeed = true
                                ShivLog.i("home guest engine videos=${engineVideos.size} shelves=${engineFeed?.shelves?.size ?: 0}")
                                _uiState.update { state ->
                                    state.copy(
                                        videos = engineVideos,
                                        shorts = emptyList(),
                                        isLoading = false,
                                        isRefreshing = false,
                                        error = null,
                                        isFlowFeed = true,
                                        hasMorePages = true,
                                        lastRefreshTime = System.currentTimeMillis(),
                                        origins = engineFeed?.origins.orEmpty(),
                                        shelves = engineFeed?.shelves.orEmpty(),
                                    )
                                }
                                HomeFeedCache.update(engineVideos, emptyList())
                                runCatching { persistentHomeFeedCache.saveLastFeed(engineVideos) }
                                return@launch
                            }
                            // The engine found nothing to rank, so the feed is seeded instead:
                            // the session's searches first, then the trending chart. The pool
                            // stays for load-more, so scrolling never ends at the first 24 videos.
                            val pool =
                                GuestFallbackPool(
                                    repository = repository,
                                    queries = guestFallbackQueries(),
                                    excludeIds = previousFeedIds,
                                    rotation = guestSeedRotation,
                                    chartSupplier = { trendingChartVideos() },
                                )
                            guestSeedRotation++
                            val fallback =
                                withTimeoutOrNull(GUEST_FALLBACK_TIMEOUT_MS) {
                                    pool.nextPage(GUEST_FALLBACK_MAX_VIDEOS)
                                }?.filterWatched(watchedVideoIds.value).orEmpty()
                            if (fallback.isNotEmpty()) {
                                guestFallbackPool = pool
                                isGuestFallbackFeed = true
                                ShivLog.i("home guest fallback videos=${fallback.size}")
                                _uiState.update { state ->
                                    state.copy(
                                        videos = fallback,
                                        shorts = emptyList(),
                                        isLoading = false,
                                        isRefreshing = false,
                                        error = null,
                                        isFlowFeed = true,
                                        hasMorePages = pool.hasMore,
                                        lastRefreshTime = System.currentTimeMillis(),
                                        origins = emptyMap(),
                                        shelves = emptyList(),
                                    )
                                }
                                HomeFeedCache.update(fallback, emptyList())
                                runCatching { persistentHomeFeedCache.saveLastFeed(fallback) }
                                return@launch
                            }
                        }
                        // A hydrated disk feed outranks the landing: after a restart the
                        // guest shell is empty again, but the last feed on disk is still
                        // the user's own, so keep showing it instead of blanking home.
                        if (!YouTube.isSignedIn() && _uiState.value.videos.isNotEmpty()) {
                            _uiState.update { state ->
                                state.copy(
                                    isLoading = false,
                                    isRefreshing = false,
                                    error = null,
                                    hasMorePages = false,
                                )
                            }
                            return@launch
                        }
                        // An empty load is a failure whoever is watching: whatever is on
                        // screen is a stale cache, and the person must be told it failed
                        // instead of being shown a sign-in prompt. Signed out, the feed
                        // still comes from the same anonymous browse as the desktop app,
                        // so there is no sign-in landing to fall back to.
                        _uiState.update { state ->
                            state.copy(
                                isLoading = false,
                                isRefreshing = false,
                                error = "Could not load your feed",
                            )
                        }
                        return@launch
                    }
                    val feedPage = refreshServerPage(checkNotNull(page), previousFeedIds)
                    serverContinuation = feedPage.continuation
                    chipFeeds.onServerChips(feedPage.chips)
                    val videos = feedPage.videos.filterWatched(watchedVideoIds.value)
                    val shorts = TvMemoryPolicy.capShorts(feedPage.shorts.filterWatched(watchedShortIds.value), isTvDevice)
                    _uiState.update { state ->
                        state.copy(
                            videos = videos,
                            shorts = shorts,
                            isLoading = false,
                            isRefreshing = false,
                            isFlowFeed = true,
                            hasMorePages = feedPage.continuation != null,
                            error = null,
                            lastRefreshTime = System.currentTimeMillis(),
                            origins = emptyMap(),
                            shelves = emptyList(),
                        )
                    }
                    HomeFeedCache.update(videos, shorts)
                    runCatching { persistentHomeFeedCache.saveLastFeed(videos) }
                }
            feedJob?.invokeOnCompletion {
                YouTube.homeFeedLoading = false
                feedLoadStartedMs = 0L
            }
        }

        /**
         * The guest feed's search seeds: this session's own searches, the closest thing to what
         * the official app learns from watching. Only within the session — search history does
         * not persist — and only while the viewer left history on; otherwise the chart seeds it.
         */
        private suspend fun guestFallbackQueries(): List<String> =
            runCatching { searchHistory.getRecentSearches(GUEST_FALLBACK_QUERY_POOL) }
                .getOrElse { emptyList() }
                .map { it.query }
                .filter { it.isNotBlank() }
                .distinct()

        /**
         * The taste learns lazily from the persisted local history: a view counts once it is
         * settled — finished, or old enough that its position will not move again, or
         * superseded by a newer entry — and never twice for the same position. The player
         * itself is untouched, and nothing is learned while history is off.
         */
        private suspend fun learnSettledViews(history: List<VideoHistoryEntry>) {
            if (playerPreferences.isWatchHistorySavingBlocked()) return
            val now = System.currentTimeMillis()
            for ((index, entry) in history.withIndex()) {
                val positionMs = entry.position
                val durationMs = entry.duration
                val finished = durationMs > 0 && positionMs >= durationMs * 95 / 100
                val stale = now - entry.timestamp > SETTLED_VIEW_STALE_MS
                val superseded = index > 0
                if ((finished || stale || superseded) && !tasteStore.isLearned(entry.videoId, positionMs)) {
                    tasteStore.learnWatch(
                        video = entry.toResumeVideo(),
                        watchedSec = positionMs / 1000.0,
                        lengthSec = durationMs / 1000.0,
                    )
                }
            }
        }

        /** This session's searches teach the taste its keywords; deduped in the store. */
        private suspend fun learnFromRecentSearches() {
            if (playerPreferences.isWatchHistorySavingBlocked()) return
            for (query in guestFallbackQueries()) {
                tasteStore.learnSearch(query)
            }
        }

        /** A country's trending music videos: YouTube Music's charts page names the chart playlist. */
        private suspend fun trendingChartVideos(): List<Video> {
            val region = runCatching { playerPreferences.trendingRegion.first() }.getOrElse { "US" }
            return YouTube
                .musicVideoChart(region)
                .getOrNull()
                ?.entries
                .orEmpty()
        }

        // Wave 2: the discovery queries wave 1 did not have time for, merged in after paint.

        /**
         * One load-more attempt. Cards [held] from the run's earlier attempts start the page, and a
         * page too small to show is handed back held unless this is the [lastAttempt].
         */
        private suspend fun loadNextPrefetchPage(
            generation: Int,
            held: HeldPage?,
            lastAttempt: Boolean,
        ): PrefetchAttempt {
            // A guest feed has no server continuation: its next page comes from the engine,
            // then from the seed pool.
            if (serverContinuation == null) {
                if (isGuestEngineFeed) {
                    val page =
                        withTimeoutOrNull(GUEST_FALLBACK_TIMEOUT_MS) {
                            guestFeed.buildGuestFeed(
                                n = GUEST_FALLBACK_PAGE_SIZE,
                                skip = _uiState.value.videos.mapTo(HashSet()) { it.id },
                                history = latestHistory,
                                filters = { cacheFilters() },
                                lightMode = isTvDevice,
                            )
                        }
                    val videos = page?.videos.orEmpty().filterWatched(watchedVideoIds.value)
                    if (videos.isNotEmpty()) {
                        return finishPrefetchPage(
                            (held?.videos.orEmpty() + videos).distinctBy { it.id },
                            HeldPage(emptyList(), held?.origins.orEmpty() + page?.origins.orEmpty()),
                            generation,
                            lastAttempt,
                        )
                    }
                    // The engine has nothing new left, but the seed pool still might:
                    // fall through to it instead of ending the feed here.
                    isGuestEngineFeed = false
                    if (guestFallbackPool == null) {
                        guestFallbackPool =
                            GuestFallbackPool(
                                repository = repository,
                                queries = guestFallbackQueries(),
                                excludeIds = _uiState.value.videos.mapTo(HashSet()) { it.id },
                                rotation = guestSeedRotation,
                                chartSupplier = { trendingChartVideos() },
                            )
                        guestSeedRotation++
                        isGuestFallbackFeed = true
                    }
                }
                val pool =
                    guestFallbackPool.takeIf { isGuestFallbackFeed }
                        ?: return PrefetchAttempt(LoadMoreOutcome.EXHAUSTED)
                val page = pool.nextPage(GUEST_FALLBACK_PAGE_SIZE).filterWatched(watchedVideoIds.value)
                return finishPrefetchPage(
                    (held?.videos.orEmpty() + page).distinctBy { it.id },
                    held,
                    generation,
                    lastAttempt,
                )
            }
            val token = serverContinuation ?: return PrefetchAttempt(LoadMoreOutcome.EXHAUSTED)
            val page =
                withTimeoutOrNull(SERVER_FEED_TIMEOUT_MS) {
                    YouTube.serverHome(continuation = token).getOrNull()
                }
                    ?: return PrefetchAttempt(LoadMoreOutcome.FAILED)
            serverContinuation = page.continuation
            if (page.shorts.isNotEmpty()) {
                _uiState.update { state ->
                    val existing = state.shorts.mapTo(HashSet()) { it.id }
                    val fresh =
                        page.shorts
                            .filterWatched(watchedShortIds.value)
                            .filterNot { it.id in existing }
                    if (fresh.isEmpty()) {
                        state
                    } else {
                        // Every feed page brings more reels; the shelf slides inside its
                        // cap instead of retaining the whole session's Shorts.
                        state.copy(shorts = TvMemoryPolicy.capShorts(state.shorts + fresh, isTvDevice))
                    }
                }
            }
            // A held page and its successor can carry the same video; the grid keys by id.
            return finishPrefetchPage(
                (held?.videos.orEmpty() + page.videos).distinctBy { it.id },
                held,
                generation,
                lastAttempt,
            )
        }

        private suspend fun finishPrefetchPage(
            videos: List<Video>,
            held: HeldPage?,
            generation: Int,
            lastAttempt: Boolean,
        ): PrefetchAttempt =
            when (val outcome = loadMoreOutcome(videos.size, lastAttempt, false)) {
                LoadMoreOutcome.APPENDED -> {
                    val appended = appendLoadMorePage(videos, generation, held?.origins.orEmpty())
                    appended?.let { persistentHomeFeedCache.saveLastFeed(it) }
                    PrefetchAttempt(
                        if (appended != null) LoadMoreOutcome.APPENDED else LoadMoreOutcome.EXHAUSTED,
                    )
                }

                LoadMoreOutcome.HELD -> {
                    PrefetchAttempt(outcome, HeldPage(videos, held?.origins.orEmpty()))
                }

                else -> {
                    PrefetchAttempt(outcome)
                }
            }

        private suspend fun appendLoadMorePage(
            page: List<Video>,
            generation: Int,
            origins: Map<String, HomeCardOrigin>,
        ): List<Video>? {
            if (page.isEmpty() || !homePrefetchQueue.isCurrent(generation)) return null
            val exclusions = feedExclusions()
            var updatedSnapshot: List<Video>? = null
            var retainedPage = emptyList<Video>()
            var droppedFromHead = 0
            _uiState.update { state ->
                retainedPage = emptyList()
                droppedFromHead = 0
                if (!homePrefetchQueue.isCurrent(generation)) return@update state
                val existingVideoIds = state.videos.mapTo(HashSet()) { it.id }
                val appendedPage =
                    page
                        .filterWatched(watchedVideoIds.value)
                        .filterNot { it.id in existingVideoIds || exclusions.hidesFromRecommendations(it) }
                if (appendedPage.isEmpty()) return@update state
                // The page joins exactly as YouTube sent it: no local re-ordering of any kind.
                // On TV the retained window slides forward over it — the new tail stays and
                // the same count leaves the head — so a full window still grows the feed the
                // viewer is scrolling into. Mobile keeps the whole list, as before.
                val updated =
                    if (isTvDevice) {
                        TvMemoryPolicy.appendFeedForTv(state.videos, appendedPage)
                    } else {
                        state.videos + appendedPage
                    }
                // Accounted after the update lands: the update lambda may run more
                // than once under contention, and the target must move only once.
                droppedFromHead = state.videos.size + appendedPage.size - updated.size
                val keptIds = updated.mapTo(HashSet()) { it.id }
                // Progress is what actually stayed in the window, not what the page carried:
                // a page the window could not keep must read as exhausted, not appended.
                retainedPage = appendedPage.filter { it.id in keptIds }
                updatedSnapshot = updated
                HomeFeedCache.update(updated, state.shorts)
                val appendedIds = appendedPage.mapTo(HashSet()) { it.id }
                state.copy(
                    videos = updated,
                    hasMorePages = true,
                    origins = (state.origins + origins.filterKeys { it in appendedIds }).filterKeys { it in keptIds },
                )
            }
            if (retainedPage.isEmpty()) return null
            if (droppedFromHead > 0) {
                homePrefetchQueue.onHeadDropped(droppedFromHead)
                if (lastVisibleVideoIndex >= 0) {
                    lastVisibleVideoIndex = (lastVisibleVideoIndex - droppedFromHead).coerceAtLeast(0)
                }
            }
            Log.d(TAG, "Load-more appended ${retainedPage.size} cards")
            return enrichVisibleChannelMetadata(retainedPage) ?: updatedSnapshot
        }

        private suspend fun enrichVisibleChannelMetadata(videos: List<Video>): List<Video>? {
            // On TV the batch is smaller and less parallel: the page just loaded
            // is the only enrichment that runs there, and avatars otherwise come
            // from the feed payload.
            val enriched =
                repository.enrichMissingChannelMetadata(
                    videos,
                    limit = if (isTvDevice) TV_ENRICH_BATCH_LIMIT else ENRICH_BATCH_LIMIT,
                    parallelism = if (isTvDevice) TV_ENRICH_PARALLELISM else ENRICH_PARALLELISM,
                )
            if (enriched == videos) return null

            val originalById = videos.associateBy { it.id }
            val updates =
                enriched
                    .filter { enrichedVideo -> originalById[enrichedVideo.id] != enrichedVideo }
                    .associateBy { it.id }
            var updatedSnapshot: List<Video>? = null
            _uiState.update { state ->
                val updated = state.videos.withEnrichmentUpdates(updates)
                if (updated == state.videos) return@update state
                updatedSnapshot = updated
                HomeFeedCache.update(updated, state.shorts)
                state.copy(videos = updated)
            }
            return updatedSnapshot
        }

        /**
         * Applies enrichment by index instead of mapping the whole list: a
         * per-card enrichment used to copy every row and compare every card,
         * so a long feed paid the full list on every single avatar.
         */
        private fun List<Video>.withEnrichmentUpdates(updates: Map<String, Video>): List<Video> {
            if (updates.isEmpty()) return this
            val indexById = HashMap<String, Int>(size)
            forEachIndexed { index, video -> indexById[video.id] = index }
            var result: MutableList<Video>? = null
            for ((id, enriched) in updates) {
                val index = indexById[id] ?: continue
                val current = result?.get(index) ?: this[index]
                if (current == enriched) continue
                if (result == null) result = toMutableList()
                result[index] = current.withChannelMetadataFrom(enriched)
            }
            return result ?: this
        }

        fun enrichChannelMetadataIfMissing(video: Video) {
            // On TV there is no per-card enrichment at all: every composed card
            // used to fire its own fetch, and the feed payload already carries
            // the avatar. The load-more batch above is the only TV enrichment.
            if (isTvDevice) return
            val videoId = video.id
            if (!video.needsChannelMetadata() || !channelMetadataEnrichmentInFlight.add(videoId)) return

            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                try {
                    val enriched =
                        repository
                            .enrichMissingChannelMetadata(listOf(video), limit = 1)
                            .firstOrNull()
                            ?: return@launch
                    if (enriched == video) return@launch

                    _uiState.update { state ->
                        val updated = state.videos.withEnrichmentUpdates(mapOf(videoId to enriched))
                        if (updated == state.videos) {
                            state
                        } else {
                            HomeFeedCache.update(updated, state.shorts)
                            state.copy(videos = updated)
                        }
                    }
                } finally {
                    channelMetadataEnrichmentInFlight.remove(videoId)
                }
            }
        }

        /**
         * The viewer's refresh. A load already running is the refresh: the indicator stays until it
         * lands, and repeated pulls cannot stack pipelines (#1171).
         */
        fun refreshFeed() {
            if (feedJob?.isActive == true) {
                _uiState.update { it.copy(isRefreshing = true) }
                return
            }
            reloadFeed()
        }

        /** Starts over, replacing a load already running: a changed setting must apply to the next feed. */
        private fun reloadFeed() {
            resetHomePrefetch()
            wave2Job?.cancel()
            HomeFeedCache.clear()
            _uiState.update { it.copy(isRefreshing = true) }
            loadFlowFeed(forceRefresh = true)
        }

        fun retry() {
            resetHomePrefetch()
            wave2Job?.cancel()
            loadFlowFeed(forceRefresh = true)
        }

        private fun addUnique(
            video: Video?,
            targetList: MutableList<Video>,
            channelCounts: MutableMap<String, Int>,
            usedVideoIds: MutableSet<String>,
            maxPerChannel: Int = 2,
        ): Boolean = addUniqueVideo(video, targetList, channelCounts, usedVideoIds, maxPerChannel)

        fun recordShelfImpressions(visibleIds: List<String>) = Unit

        fun recordImpressions(visibleKeys: List<String>) = Unit
    }
