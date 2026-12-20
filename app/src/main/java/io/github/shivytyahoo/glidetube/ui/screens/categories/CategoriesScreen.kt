package io.github.shivytyahoo.glidetube.ui.screens.categories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.HomeFeedColumns
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.explore.ExploreSectionKind
import io.github.shivytyahoo.glidetube.ui.OnTabReselected
import io.github.shivytyahoo.glidetube.ui.components.categories.CategoryChartGrid
import io.github.shivytyahoo.glidetube.ui.components.categories.CategoryPagedGrid
import io.github.shivytyahoo.glidetube.ui.components.categories.CategoryShelfPage
import io.github.shivytyahoo.glidetube.ui.components.categories.CategorySubTabMenu
import io.github.shivytyahoo.glidetube.ui.components.categories.CategoryTabBar
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.GlideTab
import io.github.shivytyahoo.glidetube.ui.components.layout.topbar.GlideTopBar
import io.github.shivytyahoo.glidetube.ui.components.rememberFeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.shared.FeedGridSkeleton
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideChoice
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideChoiceDialog
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.utils.RegionCatalog

/**
 * Explore: one tab per YouTube destination, each rendering whichever of the three shapes its source
 * actually serves — a page of shelves, a paged grid, or a ranked chart.
 */
@Composable
fun CategoriesScreen(
    onVideoClick: (Video) -> Unit,
    onShortClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val trendingRegion by viewModel.trendingRegion.collectAsStateWithLifecycle()
    val pagingItems = viewModel.gridItems.collectAsLazyPagingItems()
    var showRegionDialog by rememberSaveable { mutableStateOf(false) }
    // The shelf last opened through see-all: closing it returns focus to its header.
    var lastOpenedShelfId by rememberSaveable { mutableStateOf<String?>(null) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences =
        remember(context) {
            io.github.shivytyahoo.glidetube.data.local
                .PlayerPreferences(context)
        }
    val storedColumnPreference by preferences.homeFeedColumns.collectAsStateWithLifecycle(initialValue = HomeFeedColumns.AUTO)
    // TV Explore is always the grid at the panel's own column count; the phone's
    // column and list choices do not leak onto it.
    val dpad = LocalDpadNavigation.current
    val columnPreference = if (dpad) HomeFeedColumns.AUTO else storedColumnPreference
    val isListView = !dpad && uiState.isListView

    val shelfState = rememberLazyGridState()
    val gridState = rememberLazyGridState()
    // A reselect scrolls back up and reloads the section, like every other
    // tab's reselect refresh (2026-11-12).
    OnTabReselected(GlideTab.Explore.route) {
        val isGridSection =
            uiState.sectionKind == ExploreSectionKind.CHART || uiState.sectionKind == ExploreSectionKind.GRID
        if (uiState.openShelfTitle == null && isGridSection) gridState.animateScrollToItem(0) else shelfState.animateScrollToItem(0)
        viewModel.refresh()
    }

    BackHandler(enabled = uiState.openShelfTitle != null) { viewModel.closeShelf() }

    Scaffold(
        topBar = {
            GlideTopBar(
                title = uiState.openShelfTitle ?: stringResource(R.string.categories_title),
                onBack = uiState.openShelfTitle?.let { { viewModel.closeShelf() } },
                actions = {
                    IconButton(onClick = { showRegionDialog = true }, modifier = Modifier.dpadFocusHighlight()) {
                        Icon(
                            imageVector = Icons.Outlined.Language,
                            contentDescription =
                                stringResource(R.string.categories_region_picker_desc, trendingRegion),
                        )
                    }
                    if (!dpad) {
                        IconButton(onClick = viewModel::toggleViewMode, modifier = Modifier.dpadFocusHighlight()) {
                            Icon(
                                imageVector = if (isListView) Icons.Outlined.GridView else Icons.Outlined.List,
                                contentDescription =
                                    if (isListView) {
                                        stringResource(R.string.categories_switch_to_grid)
                                    } else {
                                        stringResource(R.string.categories_switch_to_list)
                                    },
                            )
                        }
                    }
                },
            )
        },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0.dp),
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (uiState.openShelfTitle == null) {
                CategoryTabBar(
                    selected = uiState.selected,
                    onSelect = viewModel::select,
                    modifier = Modifier.padding(vertical = ChipRowVerticalPadding),
                )
                CategorySubTabMenu(
                    subTabs = uiState.subTabs,
                    selected = uiState.selectedSubTab,
                    onSelect = viewModel::selectSubTab,
                    modifier = Modifier.padding(bottom = ChipRowVerticalPadding),
                )
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val feedLayout = rememberFeedGridLayout(maxWidth, columnPreference)
                when {
                    uiState.isLoading -> {
                        FeedGridSkeleton(
                            layout = feedLayout,
                            listMode = isListView,
                            compactRowSpacing = if (isListView) 0.dp else feedLayout.cardSpacing,
                        )
                    }

                    uiState.error != null -> {
                        GlideErrorState(error = uiState.error!!, onRetry = viewModel::refresh)
                    }

                    uiState.sectionKind == ExploreSectionKind.CHART -> {
                        CategoryChartGrid(
                            entries = uiState.chartEntries,
                            title = uiState.chartTitle,
                            gridState = gridState,
                            feedLayout = feedLayout,
                            isListView = isListView,
                            onVideoClick = onVideoClick,
                        )
                    }

                    uiState.sectionKind == ExploreSectionKind.GRID -> {
                        CategoryPagedGrid(
                            pagingItems = pagingItems,
                            gridState = gridState,
                            feedLayout = feedLayout,
                            isListView = isListView,
                            onVideoClick = onVideoClick,
                            onPlaylistClick = onPlaylistClick,
                        )
                    }

                    else -> {
                        CategoryShelfPage(
                            shelves = uiState.shelves,
                            isLoading = uiState.isLoading,
                            listState = shelfState,
                            columnPreference = columnPreference,
                            onVideoClick = onVideoClick,
                            onShortClick = onShortClick,
                            onPlaylistClick = onPlaylistClick,
                            onShelfOpen = { shelf ->
                                lastOpenedShelfId = shelf.id
                                viewModel.openShelf(shelf)
                            },
                            focusShelfId = if (uiState.openShelfTitle == null) lastOpenedShelfId else null,
                        )
                    }
                }
            }
        }
    }

    if (showRegionDialog) {
        val regionOptions = remember { RegionCatalog.sorted().map { (code, name) -> GlideChoice(code, name) } }
        GlideChoiceDialog(
            title = stringResource(R.string.settings_region_dialog_title),
            options = regionOptions,
            selected = trendingRegion,
            onSelect = viewModel::setRegion,
            onDismiss = { showRegionDialog = false },
            listMaxHeight = RegionDialogMaxHeight,
        )
    }
}

private val ChipRowVerticalPadding = 4.dp
private val RegionDialogMaxHeight = 260.dp
