package io.github.shivytyahoo.glidetube.ui.screens.channel

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.HomeFeedColumns
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabKind
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityPost
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedShelf
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelAboutSection
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelCommunityPosts
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelFilterBar
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelHeaderSection
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelReadingPane
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelRow
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelTabItems
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelTabRow
import io.github.shivytyahoo.glidetube.ui.components.channel.CommunityPostCard
import io.github.shivytyahoo.glidetube.ui.components.channel.PostsPaneMaxWidth
import io.github.shivytyahoo.glidetube.ui.components.layout.flowBottomContentPadding
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedShelfActions
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedShelfSections
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedShelfSlots
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelContent(
    uiState: ChannelUiState,
    communityUiState: ChannelCommunityUiState,
    tabStates: Map<ChannelTabKind, ChannelTabState>,
    showShortsTab: Boolean,
    onFilterSelected: (ChannelTabKind, Int, Int) -> Unit,
    subscribedChannelIds: Set<String>,
    onSubscribeChannel: (io.github.shivytyahoo.glidetube.data.model.Channel, Boolean) -> Unit,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (String) -> Unit,
    onShortClick: (String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onSubscribeClick: () -> Unit,
    onUnsubscribeClick: () -> Unit,
    onTabSelected: (ChannelTabKind) -> Unit,
    autoDownloadEnabled: Boolean? = null,
    onAutoDownloadChange: ((Boolean) -> Unit)? = null,
    onSearchToggle: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onLoadMoreSearch: () -> Unit = {},
    onCommunityPostComments: (CommunityPost) -> Unit,
    onCommunityPostShare: (CommunityPost) -> Unit,
    onCommunityPostLike: (CommunityPost) -> Unit = {},
    onLoadMoreCommunityPosts: () -> Unit,
    onRetryCommunityPosts: () -> Unit,
    initialScrollIndex: Int = 0,
    initialScrollOffset: Int = 0,
    onScrollChanged: (index: Int, offset: Int) -> Unit = { _, _ -> },
    onCollapsedTitleVisibilityChange: (Boolean) -> Unit = {},
    onRetryTabLoad: (ChannelTabKind) -> Unit = {},
) {
    val header = uiState.header ?: return

    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences =
        remember {
            io.github.shivytyahoo.glidetube.data.local
                .PlayerPreferences(context)
        }
    val storedGridView by preferences.channelIsGridView.collectAsState(initial = false)
    // TV always lays channel tabs out as a grid: the phone's list/grid choice must not
    // leak onto the TV, where a list row wastes the panel and the toggle is not shown.
    val isGridView = LocalDpadNavigation.current || storedGridView
    // Cards per row is the Home grid's setting; channel grids stay responsive.
    val columnPreference = HomeFeedColumns.AUTO
    val coroutineScope = rememberCoroutineScope()

    val aboutTitle = stringResource(R.string.tab_about)
    val visibleTabs =
        remember(uiState.tabs, uiState.header, showShortsTab, aboutTitle) {
            channelScreenTabs(uiState.tabs, uiState.header, showShortsTab, aboutTitle)
        }
    if (visibleTabs.isEmpty()) return

    // Keyed on the resolved list: the tab count changes once, when the header lands, and a pager
    // holding a stale count indexes out of bounds on the first swipe.
    val pagerState =
        key(visibleTabs) {
            rememberPagerState(
                initialPage = visibleTabs.indexOfFirst { it.kind == uiState.selectedTab }.coerceAtLeast(0),
                pageCount = { visibleTabs.size },
            )
        }

    val settledTab = visibleTabs.getOrElse(pagerState.settledPage) { visibleTabs.first() }

    // Persist only fully settled pages so an in-progress swipe cannot trigger a competing animation.
    LaunchedEffect(header.id, settledTab) {
        onTabSelected(settledTab.kind)
    }

    val activeState = tabStates[settledTab.kind]
    val activeFilters = activeState?.filters.orEmpty()
    val activeSelection = activeState?.selected.orEmpty()
    // Channel search belongs to the tab it was opened on. Without the scope, a query
    // typed on Videos replaced every other tab's content too, and tabs with no filter
    // bar offered no way to close it. On TV every tab but About carries the bar, so
    // search can be opened and closed from wherever the remote is.
    var searchTabKind by rememberSaveable { mutableStateOf<String?>(null) }
    val searchScopedHere = uiState.searchActive && searchTabKind == settledTab.kind.name
    val showFilterBar = !settledTab.isAbout && (activeFilters.isNotEmpty() || LocalDpadNavigation.current)

    fun toggleSearch() {
        if (searchScopedHere) {
            searchTabKind = null
            onSearchToggle()
        } else {
            searchTabKind = settledTab.kind.name
            if (!uiState.searchActive) onSearchToggle()
        }
    }
    // Back closes the search before it leaves the channel.
    BackHandler(enabled = uiState.searchActive) {
        searchTabKind = null
        onSearchToggle()
    }

    var collapsingHeaderHeightPx by remember { mutableFloatStateOf(0f) }
    var stickySectionHeightPx by remember { mutableFloatStateOf(0f) }
    var headerOffsetPx by rememberSaveable { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val collapseTitleThresholdPx = with(density) { 2.dp.toPx() }
    val visibleHeaderHeightDp =
        with(density) {
            (collapsingHeaderHeightPx + stickySectionHeightPx + headerOffsetPx)
                .coerceAtLeast(stickySectionHeightPx)
                .toDp()
        }
    val headerMeasured by remember { derivedStateOf { collapsingHeaderHeightPx > 0f } }
    val showCollapsedTopBarTitle by remember(collapseTitleThresholdPx) {
        derivedStateOf {
            headerMeasured &&
                headerOffsetPx <= -collapsingHeaderHeightPx + collapseTitleThresholdPx
        }
    }

    LaunchedEffect(showCollapsedTopBarTitle) {
        onCollapsedTitleVisibilityChange(showCollapsedTopBarTitle)
    }

    DisposableEffect(Unit) {
        onDispose { onCollapsedTitleVisibilityChange(false) }
    }

    LaunchedEffect(collapsingHeaderHeightPx) {
        headerOffsetPx = headerOffsetPx.coerceIn(-collapsingHeaderHeightPx, 0f)
    }

    // A remote moves focus instead of scrolling. Content scrolled under the header would hide the item
    // it focuses, and Down from the tabs would find no list below them, so on a D-pad the content sits
    // under the header and the header folds away while focus is in the content.
    val dpad = LocalDpadNavigation.current
    var contentHasFocus by remember { mutableStateOf(false) }
    // One Down target per tab, owned by that tab's own grid. The 1.1.6 fix attached a single
    // requester to the pager, which resolves to the first composed page's grid — the wrong tab
    // while the pager still holds its neighbour after a tab switch, so Down from the bar parked
    // focus on an off-screen page and the Videos/Playlists grids never received it.
    val tabContentFocus = remember { mutableMapOf<ChannelTabKind, FocusRequester>() }

    fun contentFocusFor(kind: ChannelTabKind) = tabContentFocus.getOrPut(kind) { FocusRequester() }

    // The two stops above the content: the filter bar's first control and the open tab.
    // Down walks tab row -> filter bar -> content and Up walks back, each step routed by
    // key interception or group exit instead of a geometric search into the pager, which
    // parked focus on a neighbouring page and left the open tab's cards unreachable.
    val filterFocus = remember { FocusRequester() }
    val selectedTabFocus = remember { FocusRequester() }
    val contentUpFocus = if (showFilterBar) filterFocus else selectedTabFocus

    // A tab switch made from inside the content (a shelf's More) settles on a new page
    // while focus still sits in the old one; hand it to the new tab's content.
    LaunchedEffect(settledTab.kind) {
        if (dpad && contentHasFocus) contentFocusFor(settledTab.kind).requestFocus()
    }

    val headerFoldSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    if (dpad) {
        LaunchedEffect(contentHasFocus, collapsingHeaderHeightPx) {
            val target = if (contentHasFocus) -collapsingHeaderHeightPx else 0f
            animate(headerOffsetPx, target, animationSpec = headerFoldSpec) { value, _ -> headerOffsetPx = value }
        }
    }
    val contentTopInset = if (dpad) 0.dp else visibleHeaderHeightDp

    val nestedScrollConnection =
        remember(collapsingHeaderHeightPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (available.y >= 0f) return Offset.Zero
                    val previous = headerOffsetPx
                    val next = (previous + available.y).coerceIn(-collapsingHeaderHeightPx, 0f)
                    headerOffsetPx = next
                    return Offset(x = 0f, y = next - previous)
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (available.y <= 0f) return Offset.Zero
                    val previous = headerOffsetPx
                    val next = (previous + available.y).coerceIn(-collapsingHeaderHeightPx, 0f)
                    headerOffsetPx = next
                    return Offset(x = 0f, y = next - previous)
                }
            }
        }

    // Persist Videos-tab scroll position across navigation
    val videosListState =
        rememberLazyGridState(
            initialFirstVisibleItemIndex = initialScrollIndex,
            initialFirstVisibleItemScrollOffset = initialScrollOffset,
        )
    val shortsListState = rememberLazyGridState()
    val liveListState = rememberLazyGridState()
    val playlistsListState = rememberLazyGridState()
    val postsListState = rememberLazyListState()
    val homeListState = rememberLazyGridState()
    val searchListState = rememberLazyGridState()
    val aboutListState = rememberLazyListState()
    val genericListState = rememberLazyGridState()

    fun listStateFor(kind: ChannelTabKind) =
        when (kind) {
            ChannelTabKind.Videos -> videosListState
            ChannelTabKind.Shorts -> shortsListState
            ChannelTabKind.Live -> liveListState
            ChannelTabKind.Playlists -> playlistsListState
            else -> genericListState
        }

    LaunchedEffect(videosListState) {
        snapshotFlow { videosListState.firstVisibleItemIndex to videosListState.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> onScrollChanged(index, offset) }
    }

    // A new tab or filter starts at the top; coming back to the page keeps the list where it was.
    var scrolledFor by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(activeSelection, settledTab.kind) {
        val target = "${settledTab.kind}:$activeSelection"
        if (scrolledFor != null && scrolledFor != target) listStateFor(settledTab.kind).scrollToItem(0)
        scrolledFor = target
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .then(if (dpad) Modifier else Modifier.nestedScroll(nestedScrollConnection)),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(
                        if (dpad) {
                            Modifier
                                .padding(top = visibleHeaderHeightDp)
                                .onFocusChanged { contentHasFocus = it.hasFocus }
                        } else {
                            Modifier
                        },
                    ).graphicsLayer { alpha = if (headerMeasured) 1f else 0f },
            verticalAlignment = Alignment.Top,
            // Off on a D-pad, which also stops focus at a row's edge from paging to the next tab.
            userScrollEnabled = !dpad,
        ) { page ->
            val listPadding = PaddingValues(top = contentTopInset, bottom = flowBottomContentPadding())
            val tab = visibleTabs.getOrElse(page) { visibleTabs.first() }

            // Only the settled page may take D-pad focus. The pager keeps its neighbours
            // composed, and a geometric search from the bars above — or Left/Right at a
            // grid's edge — otherwise parks focus on an off-screen page, which is how the
            // Videos grid below Latest/Oldest stayed unreachable while Home (the first
            // page) scrolled fine.
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (dpad && page != pagerState.settledPage) {
                                Modifier
                                    .focusProperties { onEnter = { cancelFocusChange() } }
                                    .focusGroup()
                            } else {
                                Modifier
                            },
                        ),
            ) {
                when {
                    tab.isAbout -> {
                        ChannelReadingPane {
                            LazyColumn(
                                state = aboutListState,
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (dpad) {
                                                Modifier
                                                    .focusRequester(contentFocusFor(tab.kind))
                                                    .dpadFocusHighlight()
                                                    .focusable()
                                                    .onKeyEvent { event ->
                                                        if (event.type != KeyEventType.KeyDown) {
                                                            false
                                                        } else {
                                                            when (event.key) {
                                                                Key.DirectionDown -> {
                                                                    coroutineScope.launch {
                                                                        aboutListState.animateScrollBy(ABOUT_SCROLL_STEP_PX)
                                                                    }
                                                                    true
                                                                }

                                                                Key.DirectionUp -> {
                                                                    if (aboutListState.firstVisibleItemIndex == 0 &&
                                                                        aboutListState.firstVisibleItemScrollOffset == 0
                                                                    ) {
                                                                        contentUpFocus.requestFocus()
                                                                        true
                                                                    } else {
                                                                        coroutineScope.launch {
                                                                            aboutListState.animateScrollBy(-ABOUT_SCROLL_STEP_PX)
                                                                        }
                                                                        true
                                                                    }
                                                                }

                                                                else -> {
                                                                    false
                                                                }
                                                            }
                                                        }
                                                    }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                contentPadding = listPadding,
                            ) {
                                item { ChannelAboutSection(header = header) }
                                item { Spacer(Modifier.height(16.dp)) }
                            }
                        }
                    }

                    uiState.searchActive && uiState.searchQuery.isNotBlank() &&
                        searchTabKind == tab.kind.name && !tab.isAbout -> {
                        ChannelSearchResults(
                            uiState = uiState,
                            listState = searchListState,
                            contentPadding = listPadding,
                            topInset = contentTopInset,
                            isGridView = isGridView,
                            columnPreference = columnPreference,
                            contentFocus = contentFocusFor(tab.kind),
                            upFocus = contentUpFocus,
                            onVideoClick = onVideoClick,
                            onRetry = { onSearchQueryChange(uiState.searchQuery) },
                            onLoadMore = onLoadMoreSearch,
                        )
                    }

                    tab.kind == ChannelTabKind.Posts -> {
                        ChannelReadingPane(maxWidth = PostsPaneMaxWidth) {
                            ChannelCommunityPosts(
                                posts = communityUiState.posts,
                                isLoading = communityUiState.isLoadingPosts,
                                isLoadingMore = communityUiState.isLoadingMorePosts,
                                hasMore = communityUiState.postsContinuation != null,
                                errorLog = communityUiState.postsErrorLog,
                                appendFailed = communityUiState.postsAppendFailed,
                                listState = postsListState,
                                contentPadding = listPadding,
                                onAuthorClick = { onChannelClick(header.id) },
                                onCommentsClick = onCommunityPostComments,
                                onShareClick = onCommunityPostShare,
                                onLikeClick = onCommunityPostLike,
                                onVideoClick = onVideoClick,
                                onLoadMore = onLoadMoreCommunityPosts,
                                onRetry = onRetryCommunityPosts,
                                contentFocus = contentFocusFor(tab.kind),
                                upFocus = contentUpFocus,
                            )
                        }
                    }

                    tab.kind == ChannelTabKind.Home -> {
                        FeedShelfSections(
                            sections = tabStates[tab.kind]?.sections.orEmpty(),
                            // The tab's own loading flag, not empty sections: a browse that failed
                            // leaves sections empty, and empty sections read as "still loading"
                            // would spin for ever with no error and no retry.
                            isLoading = tabStates[tab.kind]?.isLoading == true,
                            loadFailed = tabStates[tab.kind]?.loadFailed == true,
                            onRetry = { onRetryTabLoad(tab.kind) },
                            contentFocus = contentFocusFor(tab.kind),
                            upFocus = contentUpFocus,
                            listState = homeListState,
                            columnPreference = columnPreference,
                            contentPadding = listPadding,
                            topInset = contentTopInset,
                            actions =
                                FeedShelfActions(
                                    onVideoClick = onVideoClick,
                                    onShortClick = onShortClick,
                                    onPlaylistClick = onPlaylistClick,
                                    canOpenSection = { section -> sectionTarget(section, visibleTabs) != null },
                                    subscribedChannelIds = subscribedChannelIds,
                                    onSubscribeChannel = onSubscribeChannel,
                                    onSectionMore = { section ->
                                        when (val target = sectionTarget(section, visibleTabs)) {
                                            is SectionTarget.Playlist -> {
                                                onPlaylistClick(target.playlistId)
                                            }

                                            is SectionTarget.Tab -> {
                                                coroutineScope.launch { pagerState.animateScrollToPage(target.index) }
                                            }

                                            null -> {
                                                Unit
                                            }
                                        }
                                    },
                                ),
                            slots =
                                FeedShelfSlots(
                                    post = { post, compact ->
                                        CommunityPostCard(
                                            post = post,
                                            onAuthorClick = { onChannelClick(header.id) },
                                            onCommentsClick = { onCommunityPostComments(post) },
                                            onShareClick = { onCommunityPostShare(post) },
                                            onLikeClick = { onCommunityPostLike(post) },
                                            onVideoClick = onVideoClick,
                                            showDivider = !compact,
                                            compact = compact,
                                            modifier = if (compact) Modifier.padding(bottom = 4.dp) else Modifier,
                                        )
                                    },
                                    channelRow = { channel, isSubscribed ->
                                        ChannelRow(
                                            channel = channel,
                                            onClick = { onChannelClick(channel.id) },
                                            isSubscribed = isSubscribed,
                                            onSubscribeClick = { onSubscribeChannel(channel, true) },
                                            onUnsubscribeClick = { onSubscribeChannel(channel, false) },
                                        )
                                    },
                                ),
                        )
                    }

                    else -> {
                        val items = tabStates[tab.kind]?.items?.collectAsLazyPagingItems()
                        ChannelTabItems(
                            pagingItems = items,
                            kind = tab.kind,
                            isGridView = isGridView,
                            columnPreference = columnPreference,
                            hasFilterBar = tabStates[tab.kind]?.filters.orEmpty().isNotEmpty(),
                            listState = listStateFor(tab.kind),
                            contentPadding = listPadding,
                            topInset = contentTopInset,
                            contentFocus = contentFocusFor(tab.kind),
                            upFocus = contentUpFocus,
                            onVideoClick = onVideoClick,
                            onShortClick = onShortClick,
                            onPlaylistClick = onPlaylistClick,
                            onChannelClick = onChannelClick,
                        )
                    }
                }
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(x = 0, y = headerOffsetPx.roundToInt()) },
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .onSizeChanged { collapsingHeaderHeightPx = it.height.toFloat() },
            ) {
                ChannelHeaderSection(
                    header = header,
                    isSubscribed = uiState.isSubscribed,
                    onSubscribeClick = onSubscribeClick,
                    onUnsubscribeClick = onUnsubscribeClick,
                    autoDownloadEnabled = autoDownloadEnabled,
                    onAutoDownloadChange = onAutoDownloadChange,
                )
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .onSizeChanged { stickySectionHeightPx = it.height.toFloat() },
            ) {
                ChannelTabRow(
                    selectedIndex = pagerState.currentPage,
                    tabs = visibleTabs.map { it.title },
                    onTabSelected = { idx ->
                        coroutineScope.launch { pagerState.animateScrollToPage(idx) }
                    },
                    downFocus = if (showFilterBar) filterFocus else contentFocusFor(settledTab.kind),
                    selectedTabFocus = selectedTabFocus,
                )
                if (showFilterBar) {
                    ChannelFilterBar(
                        filterGroups = activeFilters,
                        selected = activeSelection,
                        searchActive = searchScopedHere,
                        searchQuery = uiState.searchQuery,
                        showListControls = true,
                        onFilterSelected = { group, option -> onFilterSelected(settledTab.kind, group, option) },
                        onSearchToggle = { toggleSearch() },
                        onSearchQueryChange = onSearchQueryChange,
                        contentFocus = contentFocusFor(settledTab.kind),
                        filterFocus = filterFocus,
                    )
                }
            }
        }
    }
}

// Filter + grid toggle bar

/**
 * Where a Home shelf's chevron leads. Most shelves carry a `moreParams` that maps to no tab the app
 * shows, so the chevron is drawn only when this resolves — a chevron that does nothing reads as broken.
 */
private sealed interface SectionTarget {
    data class Playlist(
        val playlistId: String,
    ) : SectionTarget

    data class Tab(
        val index: Int,
    ) : SectionTarget
}

private fun sectionTarget(
    section: FeedShelf,
    tabs: List<ChannelScreenTab>,
): SectionTarget? {
    section.morePlaylistId?.let { return SectionTarget.Playlist(it) }
    val params = section.moreParams ?: return null
    val index = tabs.indexOfFirst { it.params == params }
    return if (index >= 0) SectionTarget.Tab(index) else null
}

private const val ABOUT_SCROLL_STEP_PX = 320f
