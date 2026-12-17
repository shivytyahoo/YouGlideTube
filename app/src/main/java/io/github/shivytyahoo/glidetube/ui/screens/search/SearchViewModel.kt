@file:Suppress("ktlint:standard:backing-property-naming")

package io.github.shivytyahoo.glidetube.ui.screens.search

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.shivytyahoo.glidetube.data.engagement.SessionExclusions
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.local.SearchFilter
import io.github.shivytyahoo.glidetube.data.local.SearchHistoryRepository
import io.github.shivytyahoo.glidetube.data.local.SessionHistory
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.paging.SearchPagingSource
import io.github.shivytyahoo.glidetube.data.paging.SearchResultItem
import io.github.shivytyahoo.glidetube.data.paging.WatchedVideoLookup
import io.github.shivytyahoo.glidetube.data.paging.watchedVideoIds
import io.github.shivytyahoo.glidetube.data.search.SearchSuggestionsRepository
import io.github.shivytyahoo.glidetube.data.shorts.ShortsContentFilter
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueHandoff
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.innertube.pages.search.SearchHeader
import io.github.shivytyahoo.glidetube.innertube.pages.search.SearchSuggestion
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val filters: SearchFilter = SearchFilter.DEFAULT,
    val header: SearchHeader = SearchHeader(),
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val suggestionsRepository: SearchSuggestionsRepository,
        private val shortsContentFilter: ShortsContentFilter,
        private val shortsQueueHandoff: ShortsQueueHandoff,
        private val searchHistory: SearchHistoryRepository,
        private val sessionExclusions: SessionExclusions,
        private val sessionHistory: SessionHistory,
        private val preferences: PlayerPreferences,
    ) : ViewModel() {
        // Signal each distinct submitted query once — typing and filter churn stay silent.
        private val _uiState = MutableStateFlow(SearchUiState())
        val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

        private data class SearchKey(
            val query: String,
            val filter: SearchFilter,
        )

        private val _searchKey = MutableStateFlow<SearchKey?>(null)

        val searchResults: Flow<PagingData<SearchResultItem>> =
            _searchKey
                .filterNotNull()
                .filter { it.query.isNotBlank() }
                .combine(shortsContentFilter.enabled) { key, shortsEnabled -> key to shortsEnabled }
                .combine(preferences.aiFilterEnabled) { (key, shortsEnabled), aiFilter -> Triple(key, shortsEnabled, aiFilter) }
                .flatMapLatest { (key, shortsEnabled, aiFilter) ->
                    Pager(
                        config =
                            PagingConfig(
                                pageSize = 20,
                                prefetchDistance = 6,
                                enablePlaceholders = false,
                                initialLoadSize = 20,
                                // TV drops pages far from the viewport instead of
                                // retaining every result for the whole session.
                                maxSize = TvMemoryPolicy.pagingMaxSize(TvMemoryPolicy.isTv(context)),
                            ),
                        pagingSourceFactory = {
                            SearchPagingSource(
                                query = key.query,
                                filter = key.filter,
                                shortsEnabled = shortsEnabled,
                                aiFilterEnabled = aiFilter,
                                onHeader = ::onHeader,
                                watchedVideos = watchedVideos,
                                exclusions = { sessionExclusions.snapshot() },
                            )
                        },
                    ).flow
                }.cachedIn(viewModelScope)

        private val watchedVideos =
            WatchedVideoLookup { videos ->
                if (videos.isEmpty()) return@WatchedVideoLookup emptySet()
                val progress = sessionHistory.getProgressFor(videos.map { it.id }.distinct())
                watchedVideoIds(videos, progress, preferences.watchedThreshold.first())
            }

        fun shortsShelfSource(
            shelf: List<Video>,
            tapped: Video,
        ): ShortsQueueSource = shortsQueueHandoff.sourceForShelf(shelf, tapped)

        fun search(
            query: String,
            filters: SearchFilter = SearchFilter.DEFAULT,
        ) {
            if (query.isBlank()) {
                clearSearch()
                return
            }
            _uiState.value = SearchUiState(query = query, filters = filters)
            _searchKey.value = SearchKey(query, filters)
        }

        /** A search the user asked for, kept in history with its filters. Typing on TV goes through [search] and is not kept. */
        fun submit(
            query: String,
            filters: SearchFilter,
        ) {
            search(query, filters)
            rememberSearch(query, filters)
        }

        fun onSearchHistoryCleared() = Unit

        fun updateFilters(filters: SearchFilter) {
            val currentQuery = _uiState.value.query
            _uiState.value = _uiState.value.copy(filters = filters)
            if (currentQuery.isNotBlank()) {
                _searchKey.value = SearchKey(currentQuery, filters)
                rememberSearch(currentQuery, filters)
            }
        }

        private fun rememberSearch(
            query: String,
            filters: SearchFilter,
        ) {
            if (query.isBlank()) return
            viewModelScope.launch { searchHistory.saveSearchQuery(query, filters = filters) }
        }

        fun clearSearch() {
            _uiState.value = SearchUiState()
            _searchKey.value = null
        }

        suspend fun getSearchSuggestions(query: String): List<SearchSuggestion> =
            runCatching { suggestionsRepository.suggestions(query) }.getOrDefault(emptyList())

        private fun onHeader(header: SearchHeader) {
            _uiState.value = _uiState.value.copy(header = header)
        }
    }
