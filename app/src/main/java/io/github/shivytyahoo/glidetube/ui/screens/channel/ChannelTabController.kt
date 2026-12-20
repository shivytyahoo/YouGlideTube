package io.github.shivytyahoo.glidetube.ui.screens.channel

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import io.github.shivytyahoo.glidetube.data.paging.FeedTabPagingSource
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelFilterGroup
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabKind
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItem
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItemOwner
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedShelf
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.utils.PerformanceDispatcher
import io.github.shivytyahoo.glidetube.utils.withoutAiDisclosed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ChannelTabState(
    val items: Flow<PagingData<FeedItem>>? = null,
    val sections: List<FeedShelf> = emptyList(),
    val filters: List<ChannelFilterGroup> = emptyList(),
    /** Index of the chosen option per filter group; -1 where the group is at the tab's default. */
    val selected: List<Int> = emptyList(),
    val isLoading: Boolean = false,
    val loaded: Boolean = false,
    /**
     * The tab's browse ran and came back with nothing usable. The screen reads this, not the
     * empty sections, so a failed tab shows an error with retry instead of spinning for ever.
     */
    val loadFailed: Boolean = false,
)

/**
 * Holds one lazily built pager per channel tab.
 *
 * A tab is fetched when it is first shown, never on channel open. The screen used to prefetch the
 * Videos and Live tabs to their page cap the moment a channel opened — up to fifty requests each,
 * throttled to 800 ms apart, on both tabs at once, whether or not the channel had a Live tab and
 * whether or not either was ever looked at.
 */
internal class ChannelTabController(
    private val scope: CoroutineScope,
    private val isTv: Boolean = false,
) {
    private val _states = MutableStateFlow<Map<ChannelTabKind, ChannelTabState>>(emptyMap())
    val states: StateFlow<Map<ChannelTabKind, ChannelTabState>> = _states.asStateFlow()

    private var browseId: String = ""
    private var owner: FeedItemOwner = FeedItemOwner()

    /** The AI Filter, live: a flip rebuilds loaded paged tabs and re-publishes shelf tabs. */
    private var aiFilterEnabled: Boolean = false

    /** The last pager build per tab, so a filter flip can rebuild it without new params. */
    private data class LastBuild(
        val params: String,
        val continuation: String?,
        val selected: List<Int>,
    )

    private val lastBuilds = HashMap<ChannelTabKind, LastBuild>()

    /** The raw shelf sections per tab, so a filter flip can re-publish them without refetching. */
    private val rawSections = HashMap<ChannelTabKind, List<FeedShelf>>()

    /**
     * The AI Filter from Settings. Paged tabs rebuild — the paging source filters at load, so a
     * flip re-runs that tab's first page. Shelf tabs re-publish from the raw sections kept here.
     */
    fun setAiFilterEnabled(enabled: Boolean) {
        if (aiFilterEnabled == enabled) return
        aiFilterEnabled = enabled
        _states.value.forEach { (kind, state) ->
            if (state.items != null) {
                lastBuilds[kind]?.let { last -> build(kind, last.params, last.continuation, last.selected) }
            } else if (state.loaded) {
                val sections = rawSections[kind].orEmpty().withoutAiDisclosed(enabled)
                _states.update { states ->
                    states + (kind to (states[kind] ?: ChannelTabState()).copy(sections = sections))
                }
            }
        }
    }

    fun reset(
        browseId: String,
        owner: FeedItemOwner,
    ) {
        this.browseId = browseId
        this.owner = owner
        lastBuilds.clear()
        rawSections.clear()
        _states.value = emptyMap()
    }

    fun ensureLoaded(
        kind: ChannelTabKind,
        params: String?,
    ) {
        if (browseId.isBlank() || params.isNullOrBlank()) {
            // Nothing was even attempted, so the tab would sit on its empty state for ever.
            // Mark it failed so the screen offers an error with retry instead of a spinner.
            _states.update { it + (kind to ChannelTabState(loadFailed = true, loaded = true)) }
            return
        }
        // Home is shelves, not a pageable grid: nothing collects a pager for it, so a pager would
        // never run its first load and the tab would spin for ever.
        if (kind == ChannelTabKind.Home) {
            loadSections(kind, params)
            return
        }
        if (_states.value[kind]?.items != null) return
        build(kind, params, continuation = null, selected = emptyList())
    }

    /**
     * Reloads a tab that failed, clearing its loaded flag first: [ensureLoaded] would otherwise
     * take the loaded tab for done and never re-browse it.
     */
    fun retry(
        kind: ChannelTabKind,
        params: String?,
    ) {
        if (browseId.isBlank() || params.isNullOrBlank()) {
            _states.update { it + (kind to ChannelTabState(loadFailed = true, loaded = true)) }
            return
        }
        _states.update { it - kind }
        ensureLoaded(kind, params)
    }

    private fun loadSections(
        kind: ChannelTabKind,
        params: String,
    ) {
        if (_states.value[kind]?.loaded == true) return
        _states.update { it + (kind to (it[kind] ?: ChannelTabState()).copy(isLoading = true)) }
        scope.launch(PerformanceDispatcher.networkIO) {
            val page = YouTube.channelTab(browseId, params, owner, kind).getOrNull()
            rawSections[kind] = page?.sections.orEmpty()
            _states.update { states ->
                val current = states[kind] ?: ChannelTabState()
                states +
                    (
                        kind to
                            current.copy(
                                sections = page?.sections.orEmpty().withoutAiDisclosed(aiFilterEnabled),
                                filters = page?.filters.orEmpty(),
                                selected = page?.filters.orEmpty().map { group -> group.selectedIndex },
                                isLoading = false,
                                loaded = true,
                                loadFailed = page == null,
                            )
                    )
            }
        }
    }

    /**
     * Applies one option of one filter group. Tapping the option already in effect clears it, which is
     * the only way back to a tab's default once a filter has been chosen.
     */
    fun selectFilter(
        kind: ChannelTabKind,
        tabParams: String?,
        groupIndex: Int,
        optionIndex: Int,
    ) {
        val state = _states.value[kind] ?: return
        val group = state.filters.getOrNull(groupIndex) ?: return
        val option = group.options.getOrNull(optionIndex) ?: return
        if (tabParams.isNullOrBlank()) return

        // One choice across every group: each option carries its own params or
        // continuation, so two groups cannot combine into one request. Picking the
        // chosen option again clears back to the tab itself.
        val clearing = state.selected.getOrElse(groupIndex) { -1 } == optionIndex
        val selected =
            List(state.filters.size) { index ->
                when {
                    index != groupIndex -> -1
                    clearing -> -1
                    else -> optionIndex
                }
            }

        if (clearing) {
            build(kind, tabParams, continuation = null, selected = selected)
            return
        }
        // A sort menu re-browses with its own params; a chip or dropdown entry is a continuation.
        build(kind, option.params ?: tabParams, continuation = option.continuation, selected = selected)
    }

    private fun build(
        kind: ChannelTabKind,
        params: String,
        continuation: String?,
        selected: List<Int>,
    ) {
        lastBuilds[kind] = LastBuild(params, continuation, selected)
        val pager =
            Pager(
                config =
                    PagingConfig(
                        pageSize = PAGE_SIZE,
                        enablePlaceholders = false,
                        // TV drops pages far from the viewport; a channel tab left
                        // open all evening must not retain every page it paged.
                        maxSize = TvMemoryPolicy.pagingMaxSize(isTv),
                    ),
                pagingSourceFactory = {
                    FeedTabPagingSource(
                        browseId = browseId,
                        params = params,
                        kind = kind,
                        sortToken = continuation,
                        owner = owner,
                        aiFilterEnabled = aiFilterEnabled,
                        onPageLoaded = { page -> publish(kind, page.filters, page.sections) },
                    )
                },
            ).flow.cachedIn(scope)

        _states.update { states ->
            val current = states[kind] ?: ChannelTabState()
            states + (kind to current.copy(items = pager, selected = selected))
        }
    }

    private fun publish(
        kind: ChannelTabKind,
        filters: List<ChannelFilterGroup>,
        sections: List<FeedShelf>,
    ) {
        rawSections[kind] = sections
        val visibleSections = sections.withoutAiDisclosed(aiFilterEnabled)
        _states.update { states ->
            val current = states[kind] ?: ChannelTabState()
            val nextFilters = filters.ifEmpty { current.filters }
            val nextSelected =
                current.selected.takeIf { it.size == nextFilters.size }
                    ?: nextFilters.map { it.selectedIndex }
            if (current.filters == nextFilters && current.sections == visibleSections && current.selected == nextSelected) {
                states
            } else {
                states + (kind to current.copy(filters = nextFilters, sections = visibleSections, selected = nextSelected))
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}
