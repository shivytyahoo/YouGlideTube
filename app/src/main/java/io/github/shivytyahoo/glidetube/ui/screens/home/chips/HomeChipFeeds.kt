package io.github.shivytyahoo.glidetube.ui.screens.home.chips

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import io.github.shivytyahoo.glidetube.data.engagement.FeedExclusions
import io.github.shivytyahoo.glidetube.data.local.HomeFeedCacheFilters
import io.github.shivytyahoo.glidetube.data.local.HomeFeedCacheRepository
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.repository.YouTubeRepository
import io.github.shivytyahoo.glidetube.data.repository.needsChannelMetadata
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.innertube.pages.ServerChip
import io.github.shivytyahoo.glidetube.innertube.pages.ServerFeedPage
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.ui.screens.home.GuestHomeFeed
import io.github.shivytyahoo.glidetube.ui.screens.home.HOME_PREFETCH_TRIGGER_REMAINING_VIDEOS
import io.github.shivytyahoo.glidetube.ui.screens.home.filterValid
import io.github.shivytyahoo.glidetube.ui.screens.home.filterWatched
import io.github.shivytyahoo.glidetube.utils.PerformanceDispatcher
import io.github.shivytyahoo.glidetube.utils.withoutAiDisclosed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/** What a chip load needs from the Home feed it sits on. */
internal class ChipFeedContext(
    val filters: suspend () -> HomeFeedCacheFilters,
    val exclusions: suspend () -> FeedExclusions,
    val watched: () -> Set<String>,
)

/**
 * The chips above Home are the server's own topic chips — the ones YouTube puts on its
 * home feed — and each one loads that topic's home straight from the server with the
 * params the feed itself handed out. Nothing is assembled or ranked locally. Discover and
 * the topic channels are the local exceptions: they need no sign-in and load from the
 * on-device feed and YouTube's own topic channels instead.
 */
class HomeChipFeeds
    @Inject
    constructor(
        private val repository: YouTubeRepository,
        private val homeFeedCache: HomeFeedCacheRepository,
        private val guestFeed: GuestHomeFeed,
    ) {
        private val chipsState = MutableStateFlow(HomeChipsState(chips = listOf(HomeChip.All)))
        internal val state: StateFlow<HomeChipsState> = chipsState.asStateFlow()

        private val cache = ChipResultCache()
        private lateinit var scope: CoroutineScope
        private lateinit var savedState: SavedStateHandle
        private lateinit var context: ChipFeedContext
        private var network: CoroutineDispatcher = PerformanceDispatcher.networkIO
        private var loadJob: Job? = null
        private var loadMoreJob: Job? = null

        /** The next server page per chip, by chip key. Absent while a chip never loaded. */
        private val continuations = LinkedHashMap<String, String?>()
        private val enrichInFlight = ConcurrentHashMap.newKeySet<String>()

        /**
         * Enrichment attempts per video id, oldest out first. Unbounded, this map kept an
         * entry for every card ever shown missing an avatar, for the whole session.
         */
        private val enrichAttempts = LinkedHashMap<String, Int>()

        /** One chip feed's retained window; TV numbers arrive with [attach]. */
        @Volatile
        private var maxVideosPerFeed = TvMemoryPolicy.MOBILE_CHIP_MAX_VIDEOS_PER_FEED

        @Volatile
        private var maxEnrichAttempts = MOBILE_MAX_ENRICH_ATTEMPTS

        /** Discover/Live/More show: guests always, signed-in users only with the opt-in on. */
        @Volatile
        private var localFeaturesEnabled = false

        /** The AI Filter, handed down by Home: the chip cache keeps raw pages, so a flip only re-publishes. */
        @Volatile
        private var aiFilterEnabled = false

        /** The opt-in from Settings; republishes the row so the chips appear or go away live. */
        fun setLocalFeaturesEnabled(enabled: Boolean) {
            if (localFeaturesEnabled == enabled) return
            localFeaturesEnabled = enabled
            publishChips()
        }

        /**
         * The AI Filter from Settings. The cache keeps the raw page, so flipping it re-publishes
         * the selected chip's feed from the cache — no refetch, and off restores it whole.
         */
        fun setAiFilterEnabled(enabled: Boolean) {
            if (aiFilterEnabled == enabled) return
            aiFilterEnabled = enabled
            val chip = chipFor(chipsState.value.selected) ?: return
            if (chip == HomeChip.All) return
            cache.get(chip, System.currentTimeMillis())?.let { cached ->
                chipsState.update { if (it.selected == chip.key) it.copy(feed = cached.withAiFilter()) else it }
            }
        }

        /** The published view of a feed under the current AI Filter; the cache keeps the raw one. */
        private fun ChipFeed.withAiFilter(): ChipFeed =
            if (this is ChipFeed.Videos) copy(videos = videos.withoutAiDisclosed(aiFilterEnabled)) else this

        @Volatile
        private var topics: List<HomeChip.Topic> = emptyList()

        /** False until the first server home page hands over its chips. */
        @Volatile
        private var serverChipsArrived = false

        /** Chips that need no server feed: Discover, then the topic channels kept in the row. */
        private val localChips: List<HomeChip> =
            listOf(HomeChip.Discover) +
                topTopicChannels.map { label ->
                    HomeChip.TopicChannel(label, topicChannels.getValue(label))
                }

        internal fun attach(
            scope: CoroutineScope,
            savedState: SavedStateHandle,
            context: ChipFeedContext,
            io: CoroutineDispatcher = PerformanceDispatcher.diskIO,
            network: CoroutineDispatcher = PerformanceDispatcher.networkIO,
            isTv: Boolean = false,
        ) {
            this.scope = scope
            this.savedState = savedState
            this.context = context
            this.network = network
            maxVideosPerFeed = TvMemoryPolicy.chipMaxVideosPerFeed(isTv)
            maxEnrichAttempts = if (isTv) TV_MAX_ENRICH_ATTEMPTS else MOBILE_MAX_ENRICH_ATTEMPTS
            cache.configure(
                maxEntries = TvMemoryPolicy.chipCacheEntries(isTv),
                maxTotalVideos = TvMemoryPolicy.chipCacheMaxVideos(isTv),
                maxVideosPerFeed = maxVideosPerFeed,
            )
            localFeaturesEnabled = !YouTube.isSignedIn()
            chipsState.update { it.copy(selected = savedState[SELECTED_KEY] ?: HomeChip.All.key) }
            publishChips()
        }

        /** The chips the latest server home page carried; called by the Home feed load. */
        fun onServerChips(chips: List<ServerChip>) {
            serverChipsArrived = true
            topics =
                chips
                    .filter { it.params != null && !it.label.equals("All", ignoreCase = true) }
                    .map { HomeChip.Topic(it.label, it.params) }
                    .distinctBy { it.key }
            publishChips()
            val selected = chipFor(chipsState.value.selected)
            if (selected != null && selected != HomeChip.All && chipsState.value.feed == null) {
                load(selected, force = false)
            }
        }

        /** Kept for the Home lifecycle: the chips now arrive with the feed itself. */

        fun select(key: String) {
            val chip = chipFor(key) ?: HomeChip.All
            savedState[SELECTED_KEY] = chip.key
            loadJob?.cancel()
            loadMoreJob?.cancel()
            if (chip == HomeChip.All) {
                chipsState.update { it.copy(selected = chip.key, feed = null, isRefreshing = false) }
                return
            }
            chipsState.update {
                it.copy(selected = chip.key, feed = cache.get(chip, System.currentTimeMillis())?.withAiFilter() ?: ChipFeed.Loading)
            }
            load(chip, force = false)
        }

        /** Pull to refresh on a chip refreshes that chip alone. */
        fun refreshSelected() {
            val chip = chipFor(chipsState.value.selected) ?: return
            if (chip == HomeChip.All) return
            chipsState.update { it.copy(isRefreshing = true) }
            load(chip, force = true)
        }

        private fun chipFor(key: String): HomeChip? = (listOf(HomeChip.All) + selectableLocalChips() + topics).firstOrNull { it.key == key }

        /**
         * The local chips select() may resolve. The row only shows Discover and Live, but the
         * More menu builds its topics on the fly, so they resolve here too. Guests always see
         * them; signed in, only with the opt-in on — otherwise the server feed supplies the chips.
         */
        private fun selectableLocalChips(): List<HomeChip> =
            if (localFeaturesEnabled) {
                localChips + topicChannels.map { (label, channelId) -> HomeChip.TopicChannel(label, channelId) }
            } else {
                emptyList()
            }

        private fun publishChips() {
            if (!::scope.isInitialized) return
            // The row's local chips are guest-only unless the opt-in is on: signed in, the
            // server feed supplies the chips.
            val local = if (localFeaturesEnabled) localChips else emptyList()
            val all = listOf<HomeChip>(HomeChip.All) + local + topics
            chipsState.update { state ->
                val keep =
                    keepRestoredChipSelection(
                        selectedKey = state.selected,
                        rowKeys = all.mapTo(HashSet()) { it.key },
                        resolvable = chipFor(state.selected) != null,
                        serverChipsArrived = serverChipsArrived,
                    )
                if (!keep) {
                    state.copy(chips = all, selected = HomeChip.All.key, feed = null)
                } else {
                    state.copy(chips = all)
                }
            }
        }

        private fun load(
            chip: HomeChip,
            force: Boolean,
        ) {
            val now = System.currentTimeMillis()
            if (!force) {
                cache.get(chip, now)?.let { cached ->
                    chipsState.update { if (it.selected == chip.key) it.copy(feed = cached.withAiFilter()) else it }
                    return
                }
            }
            loadJob?.cancel()
            loadMoreJob?.cancel()
            loadJob =
                scope.launch(network) {
                    // A refresh must show new videos, not the same list again: the videos
                    // the chip already showed are skipped on a forced load.
                    val previousIds =
                        if (force) {
                            (chipsState.value.feed as? ChipFeed.Videos)?.videos?.mapTo(HashSet()) { it.id }.orEmpty()
                        } else {
                            emptySet()
                        }
                    val feed =
                        try {
                            when (chip) {
                                is HomeChip.Discover -> {
                                    val discovered =
                                        guestFeed.buildDiscover(
                                            n = HomeChipParams.MAX_VIDEOS,
                                            skip = previousIds,
                                            filters = { HomeFeedCacheFilters(exclusions = context.exclusions()) },
                                        )
                                    val videos =
                                        discovered
                                            .distinctBy { it.id }
                                            .filterValid()
                                            .filterWatched(context.watched())
                                    when {
                                        videos.isEmpty() && previousIds.isNotEmpty() -> {
                                            // Discover found nothing new: keep the list on
                                            // screen rather than blanking the chip.
                                            (chipsState.value.feed as? ChipFeed.Videos)
                                                ?.copy(hasMorePages = false)
                                                ?: ChipFeed.Empty
                                        }

                                        videos.isEmpty() -> {
                                            ChipFeed.Empty
                                        }

                                        else -> {
                                            ChipFeed.Videos(videos, hasMorePages = videos.size >= HomeChipParams.MAX_VIDEOS)
                                        }
                                    }
                                }

                                is HomeChip.TopicChannel -> {
                                    val page =
                                        firstServerChipPage(
                                            fetch = { token -> YouTube.topicChannel(chip.channelId, continuation = token) },
                                            previousIds = previousIds,
                                        )
                                    if (page == null) {
                                        ChipFeed.Failed
                                    } else {
                                        val (videos, continuation) = page
                                        putContinuation(chip.key, continuation)
                                        if (videos.isEmpty()) {
                                            ChipFeed.Empty
                                        } else {
                                            ChipFeed.Videos(videos, hasMorePages = continuation != null)
                                        }
                                    }
                                }

                                is HomeChip.Topic -> {
                                    val page =
                                        firstServerChipPage(
                                            fetch = { token -> YouTube.serverHome(params = chip.params, continuation = token) },
                                            previousIds = previousIds,
                                        )
                                    if (page == null) {
                                        ChipFeed.Failed
                                    } else {
                                        val (videos, continuation) = page
                                        putContinuation(chip.key, continuation)
                                        if (videos.isEmpty()) {
                                            ChipFeed.Empty
                                        } else {
                                            ChipFeed.Videos(videos, hasMorePages = continuation != null)
                                        }
                                    }
                                }

                                else -> {
                                    return@launch
                                }
                            }
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (error: Exception) {
                            Log.d(TAG, "Chip ${chip.key} failed: ${error.message}")
                            ChipFeed.Failed
                        }
                    if (feed != ChipFeed.Failed) cache.put(chip, feed, System.currentTimeMillis())
                    chipsState.update {
                        if (it.selected == chip.key) it.copy(feed = feed.withAiFilter(), isRefreshing = false) else it
                    }
                }
        }

        /**
         * A server chip's first page. On a refresh, the videos the chip already showed are
         * dropped and the continuation pages top the list back up, so the refreshed list
         * stays full of new videos. Returns null when the first request itself fails; when
         * nothing new turns up at all, the server's own list is kept instead of an empty chip.
         */
        private suspend fun firstServerChipPage(
            fetch: suspend (String?) -> Result<ServerFeedPage>,
            previousIds: Set<String>,
        ): Pair<List<Video>, String?>? {
            val exclusions = context.exclusions()
            val watched = context.watched()
            val first = fetch(null).getOrNull() ?: return null
            val seen = previousIds.toMutableSet()

            fun fresh(page: ServerFeedPage): List<Video> =
                page.videos
                    .distinctBy { it.id }
                    .filterValid()
                    .filterWatched(watched)
                    .filterNot(exclusions::hidesFromRecommendations)
                    .filterNot { it.id in seen }
                    .onEach { seen += it.id }
            val videos = fresh(first).toMutableList()
            if (previousIds.isNotEmpty()) {
                var continuation = first.continuation
                var extraFetches = 0
                while (videos.size < first.videos.size && continuation != null && extraFetches < 2) {
                    extraFetches++
                    val next = fetch(continuation).getOrNull() ?: break
                    continuation = next.continuation
                    videos += fresh(next)
                }
                if (videos.isEmpty()) {
                    val fallback =
                        first.videos
                            .distinctBy { it.id }
                            .filterValid()
                            .filterWatched(watched)
                            .filterNot(exclusions::hidesFromRecommendations)
                    return fallback to first.continuation
                }
                return videos to continuation
            }
            return videos to first.continuation
        }

        /** The next page of the selected chip, as the viewer scrolls near its end. */
        fun loadMore() {
            val chip = chipFor(chipsState.value.selected) ?: return
            val current = chipsState.value.feed as? ChipFeed.Videos ?: return
            if (!current.hasMorePages || current.isLoadingMore || chipsState.value.isRefreshing) return
            loadMoreJob?.cancel()
            loadMoreJob =
                scope.launch(network) {
                    chipsState.update {
                        val feed = it.feed as? ChipFeed.Videos
                        if (it.selected != chip.key || feed == null || feed.isLoadingMore) {
                            it
                        } else {
                            it.copy(feed = feed.copy(isLoadingMore = true, loadMoreFailed = false))
                        }
                    }
                    val result: ChipPageResult =
                        try {
                            when (chip) {
                                is HomeChip.Discover -> {
                                    discoverNextPage(current.videos)
                                }

                                is HomeChip.Topic -> {
                                    serverNextPage(chip.key) { token ->
                                        YouTube.serverHome(params = chip.params, continuation = token)
                                    }
                                }

                                is HomeChip.TopicChannel -> {
                                    serverNextPage(chip.key) { token ->
                                        YouTube.topicChannel(chip.channelId, continuation = token)
                                    }
                                }

                                else -> {
                                    ChipPageResult.Done(emptyList(), false)
                                }
                            }
                        } catch (cancellation: CancellationException) {
                            throw cancellation
                        } catch (error: Exception) {
                            Log.d(TAG, "Chip ${chip.key} load-more failed: ${error.message}")
                            ChipPageResult.Failed
                        }
                    val state = chipsState.value
                    val feed = state.feed as? ChipFeed.Videos
                    if (state.selected == chip.key && feed != null) {
                        when (result) {
                            ChipPageResult.Failed -> {
                                chipsState.update {
                                    val latest = it.feed as? ChipFeed.Videos
                                    if (it.selected != chip.key || latest == null) {
                                        it
                                    } else {
                                        it.copy(feed = latest.copy(isLoadingMore = false, loadMoreFailed = true))
                                    }
                                }
                            }

                            is ChipPageResult.Done -> {
                                // The published feed is already AI-filtered, so the raw base
                                // comes from the cache: appending to the published list would
                                // lose hidden videos from the cache, and turning the filter off
                                // could never bring them back.
                                val rawBase =
                                    (cache.get(chip, System.currentTimeMillis()) as? ChipFeed.Videos)?.videos
                                        ?: feed.videos
                                val shown = rawBase.mapTo(HashSet()) { it.id }
                                val fresh = result.videos.filterNot { it.id in shown }
                                val updated =
                                    feed.copy(
                                        // Sliding window: endless load-more keeps landing
                                        // its tail; rows far above the viewport leave.
                                        videos = boundedWindow(rawBase + fresh),
                                        hasMorePages = result.hasMore,
                                        isLoadingMore = false,
                                        loadMoreFailed = false,
                                    )
                                cache.replace(chip, updated)
                                chipsState.update {
                                    if (it.selected == chip.key) it.copy(feed = updated.withAiFilter()) else it
                                }
                            }
                        }
                    } else {
                        // The viewer moved on mid-load: leave the cached result loadable,
                        // not stuck showing a load that never lands. Only touch the cache
                        // when it still holds this very feed — a refresh may have replaced it.
                        val cached = cache.get(chip, System.currentTimeMillis())
                        if (cached == current) {
                            cache.replace(chip, current.copy(isLoadingMore = false, loadMoreFailed = result is ChipPageResult.Failed))
                        }
                    }
                }
        }

        /** Scrolling near the end of the selected chip loads its next page. */
        fun loadMoreIfNearEnd(lastVisibleVideoIndex: Int) {
            val feed = chipsState.value.feed as? ChipFeed.Videos ?: return
            if (!feed.hasMorePages || feed.isLoadingMore || chipsState.value.isRefreshing) return
            if (feed.videos.size - 1 - lastVisibleVideoIndex <= HOME_PREFETCH_TRIGGER_REMAINING_VIDEOS) loadMore()
        }

        /** The viewer's retry after a next-page load failed. */
        fun retryLoadMore() {
            val feed = chipsState.value.feed as? ChipFeed.Videos ?: return
            if (!feed.loadMoreFailed) return
            chipsState.update { state ->
                val current = state.feed as? ChipFeed.Videos
                if (current == null) state else state.copy(feed = current.copy(loadMoreFailed = false))
            }
            loadMore()
        }

        /** Discover's next page: another draw of unliked topics, skipping what is shown. */
        private suspend fun discoverNextPage(shown: List<Video>): ChipPageResult {
            val shownIds = shown.mapTo(HashSet()) { it.id }
            val discovered =
                guestFeed.buildDiscover(
                    n = HomeChipParams.LOAD_MORE_PAGE_SIZE,
                    skip = shownIds,
                    filters = { HomeFeedCacheFilters(exclusions = context.exclusions()) },
                )
            val fresh =
                discovered
                    .distinctBy { it.id }
                    .filterValid()
                    .filterWatched(context.watched())
                    .filterNot { it.id in shownIds }
            return ChipPageResult.Done(fresh, fresh.size >= HomeChipParams.LOAD_MORE_PAGE_SIZE)
        }

        /** A server chip's next page, from its stored continuation. */
        private suspend fun serverNextPage(
            chipKey: String,
            fetch: suspend (String?) -> Result<ServerFeedPage>,
        ): ChipPageResult {
            val token = synchronized(continuations) { continuations[chipKey] } ?: return ChipPageResult.Done(emptyList(), false)
            val page = fetch(token).getOrNull() ?: return ChipPageResult.Failed
            val exclusions = context.exclusions()
            val watched = context.watched()
            val videos =
                page.videos
                    .distinctBy { it.id }
                    .filterValid()
                    .filterWatched(watched)
                    .filterNot(exclusions::hidesFromRecommendations)
            putContinuation(chipKey, page.continuation)
            return ChipPageResult.Done(videos, page.continuation != null)
        }

        /** Stores a chip's next-page token, oldest chip out past the cap: topics churn per refresh. */
        private fun putContinuation(
            chipKey: String,
            continuation: String?,
        ) {
            synchronized(continuations) {
                continuations.remove(chipKey)
                continuations[chipKey] = continuation
                while (continuations.size > MAX_CONTINUATIONS) {
                    continuations.remove(continuations.keys.first())
                }
            }
        }

        /** One chip feed inside its retained window: the tail lands, the head slides off. */
        private fun boundedWindow(videos: List<Video>): List<Video> =
            if (videos.size > maxVideosPerFeed) {
                ArrayList(videos.subList(videos.size - maxVideosPerFeed, videos.size))
            } else {
                videos
            }

        /**
         * Foreground memory-pressure shed: cached chips other than the selected one, the
         * enrichment attempt ids and stale continuations go. The published feed — what is
         * on screen — is never touched; a critical shed also drops the selected chip's
         * cache copy, which a re-open simply refetches.
         */
        fun shedRetainedState(critical: Boolean) {
            cache.shed(keepKey = chipsState.value.selected, critical = critical)
            synchronized(enrichAttempts) { enrichAttempts.clear() }
            synchronized(continuations) {
                val selected = chipsState.value.selected
                continuations.keys.retainAll(setOf(selected))
            }
        }

        /** Fills a card the grid has just shown with its channel's avatar, a few at a time. */
        fun enrichVisible(video: Video) {
            if (!video.needsChannelMetadata()) return
            if (!enrichInFlight.add(video.id)) return
            val attempts =
                synchronized(enrichAttempts) {
                    val count = enrichAttempts[video.id] ?: 0
                    if (count < ENRICH_ATTEMPTS) {
                        enrichAttempts.remove(video.id)
                        enrichAttempts[video.id] = count + 1
                        while (enrichAttempts.size > maxEnrichAttempts) {
                            enrichAttempts.remove(enrichAttempts.keys.first())
                        }
                    }
                    count
                }
            if (attempts >= ENRICH_ATTEMPTS) {
                enrichInFlight.remove(video.id)
                return
            }
            scope.launch(network) {
                val enriched =
                    try {
                        repository.enrichMissingChannelMetadata(listOf(video), limit = 1).firstOrNull()
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        Log.d(TAG, "Filling ${video.id} failed: ${error.message}")
                        null
                    } finally {
                        enrichInFlight.remove(video.id)
                    }
                if (enriched == null || enriched == video) return@launch
                runCatching { homeFeedCache.saveVideoMetadata(listOf(enriched)) }
                chipsState.update { state ->
                    val feed = state.feed as? ChipFeed.Videos ?: return@update state
                    state.copy(
                        feed =
                            ChipFeed.Videos(
                                feed.videos.map { if (it.id == video.id) enriched else it },
                                hasMorePages = feed.hasMorePages,
                                isLoadingMore = feed.isLoadingMore,
                                loadMoreFailed = feed.loadMoreFailed,
                            ),
                    )
                }
            }
        }

        private companion object {
            const val TAG = "HomeChipFeeds"

            // A failed fill is tried once more when the card is next shown, then left alone.
            const val ENRICH_ATTEMPTS = 2
            const val SELECTED_KEY = "home_selected_chip"
            const val MAX_CONTINUATIONS = 32
            const val TV_MAX_ENRICH_ATTEMPTS = 300
            const val MOBILE_MAX_ENRICH_ATTEMPTS = 1_000
        }
    }

/** One chip page load's outcome: a failure, or videos plus whether more pages exist. */
private sealed interface ChipPageResult {
    data object Failed : ChipPageResult

    data class Done(
        val videos: List<Video>,
        val hasMore: Boolean,
    ) : ChipPageResult
}
