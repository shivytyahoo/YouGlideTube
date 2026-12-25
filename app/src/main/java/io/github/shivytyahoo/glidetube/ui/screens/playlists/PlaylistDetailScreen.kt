package io.github.shivytyahoo.glidetube.ui.screens.playlists

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistDetailTopBar
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistHeader
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistHeaderActions
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistHeaderPane
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistSearchBar
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistSortChip
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistSortOrder
import io.github.shivytyahoo.glidetube.ui.components.library.sortedForPlaylist
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideLoadingIndicator
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSelectionAction
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSelectionToolbar
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSidePanes
import io.github.shivytyahoo.glidetube.ui.components.shared.quickactions.sharedQuickActionsViewModel
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberFlowPaneState
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberReorderableLazyListState
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberShareLinksWithoutText
import io.github.shivytyahoo.glidetube.utils.filterBySearch
import io.github.shivytyahoo.glidetube.utils.sharePlaylist
import kotlinx.coroutines.launch

@Composable
fun PlaylistDetailScreen(
    onNavigateBack: () -> Unit,
    onPlayPlaylist: (videos: List<Video>, startIndex: Int, shuffle: Boolean, title: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val downloadBatch by viewModel.downloadBatch.collectAsStateWithLifecycle()
    val downloadedCollection by viewModel.downloadedCollection.collectAsStateWithLifecycle()
    val sortedVideos by viewModel.sortedVideos.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val mergeTargets by viewModel.userCreatedPlaylists.collectAsStateWithLifecycle()
    val quickActions = sharedQuickActionsViewModel()
    val context = LocalContext.current
    val shareLinkOnly by rememberShareLinksWithoutText()

    var dialog by remember { mutableStateOf<PlaylistDialog?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectionMode by remember { mutableStateOf(false) }
    var displayVideos by remember { mutableStateOf(sortedVideos) }
    var searchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    val isSearching = searchQuery != null
    val shownVideos =
        remember(displayVideos, searchQuery) { displayVideos.filterBySearch(searchQuery.orEmpty()) { "${it.title} ${it.channelName}" } }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val panes = rememberFlowPaneState()
    val twoPane = panes.showsSidePane

    // Any playlist in the account list is editable here, the same rule the music
    // page uses (its OWN kind is "in the aggregation list"): the user's own
    // playlists must offer remove. A playlist saved from someone else refuses the
    // edit on the server and the row comes back (report 17: diwali showed no
    // remove button at all, because isSaved is true for every library playlist).
    val canModify = uiState.isLocalPlaylist
    // Dragging reorders on the account through the move action; only in manual
    // order, unsearched, and never for Liked videos, which has no order of its own.
    val canReorder = canModify && !uiState.isLikes && sortOrder == PlaylistSortOrder.MANUAL && !isSearching
    val exitSelection = {
        selectionMode = false
        selectedIds = emptySet()
    }

    val reorderState =
        rememberReorderableLazyListState(
            listState = listState,
            itemIndexOffset = if (twoPane || isSearching) 0 else 1,
            onMove = { from, to -> displayVideos = displayVideos.toMutableList().apply { add(to, removeAt(from)) } },
            onDragStopped = { viewModel.reorderVideos(displayVideos.map { it.playlistSetVideoId ?: it.id }) },
        )

    // Held while a drag is in progress, so a sync or metadata update can't replace the list mid-drag.
    LaunchedEffect(sortedVideos, reorderState.isDragging) {
        if (reorderState.isDragging) return@LaunchedEffect
        displayVideos = sortedVideos
        selectedIds = selectedIds.intersect(sortedVideos.mapTo(HashSet()) { it.id })
        if (sortedVideos.isEmpty()) exitSelection()
    }

    LaunchedEffect(searchQuery) {
        if (isSearching) listState.scrollToItem(0)
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message -> quickActions.announce(message.resolve(context), message.undo) }
    }

    BackHandler(enabled = selectionMode) { exitSelection() }
    BackHandler(enabled = isSearching && !selectionMode) { searchQuery = null }

    val showCollapsedTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    val headerState =
        rememberPlaylistHeaderState(
            uiState,
            displayVideos,
            downloadBatch,
            isDownloaded = downloadedCollection?.isComplete == true,
        )

    // Play-all, shuffle and the queue need the whole list: on TV the remaining
    // pages are fetched now, when the user asks, not when the page opened.
    fun playWholePlaylist(
        startVideoId: String?,
        shuffle: Boolean,
    ) {
        if (displayVideos.isEmpty()) return
        scope.launch {
            val videos = viewModel.ensureCompleteVideos().sortedForPlaylist(sortOrder)
            if (videos.isEmpty()) return@launch
            val startIndex =
                when {
                    shuffle -> videos.indices.random()
                    startVideoId != null -> videos.indexOfFirst { it.id == startVideoId }.coerceAtLeast(0)
                    else -> 0
                }
            onPlayPlaylist(videos, startIndex, shuffle, uiState.playlistName)
        }
    }
    val headerActions =
        PlaylistHeaderActions(
            onPlayAll = { playWholePlaylist(startVideoId = null, shuffle = false) },
            onShuffle = { playWholePlaylist(startVideoId = null, shuffle = true) },
            onSaveToggle = { if (uiState.isSaved) viewModel.unsaveFromLibrary() else viewModel.saveToLibrary() },
            onAddAll = { dialog = PlaylistDialog.AddAll },
            onShare = {
                sharePlaylist(context, viewModel.playlistId, uiState.playlistName, shareLinkOnly)
            },
            onEdit = { dialog = PlaylistDialog.Edit },
            onDelete = { dialog = PlaylistDialog.Delete },
            onDownloadAll = { dialog = PlaylistDialog.DownloadAll },
        )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            PlaylistDetailTopBar(
                title = uiState.playlistName,
                showTitle = (showCollapsedTitle && !twoPane) || selectionMode,
                inSelectionMode = selectionMode,
                selectedCount = selectedIds.size,
                allSelected = shownVideos.isNotEmpty() && shownVideos.all { it.id in selectedIds },
                canSelect = canModify && displayVideos.isNotEmpty(),
                search =
                    PlaylistSearchBar(
                        query = searchQuery,
                        onOpen = { searchQuery = "" },
                        onQueryChange = { searchQuery = it },
                        onClose = { searchQuery = null },
                    ),
                onNavigateBack = onNavigateBack,
                onEnterSelection = { selectionMode = true },
                onClearSelection = exitSelection,
                onSelectAll = {
                    val shownIds = shownVideos.mapTo(HashSet()) { it.id }
                    selectedIds = if (selectedIds.containsAll(shownIds)) selectedIds - shownIds else selectedIds + shownIds
                },
            )
        },
        containerColor = Color.Transparent,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                uiState.isLoading -> {
                    GlideLoadingIndicator()
                }

                uiState.errorMessage != null -> {
                    GlideErrorState(error = uiState.errorMessage.orEmpty(), onRetry = viewModel::retry)
                }

                else -> {
                    val sortChip: @Composable () -> Unit = {
                        PlaylistSortChip(
                            options = PlaylistSortOrder.availableFor(uiState.isLocalPlaylist, uiState.isLikes),
                            selected = sortOrder,
                            onSelected = viewModel::setSortOrder,
                            default = PlaylistSortOrder.defaultFor(uiState.isLikes),
                        )
                    }
                    val list: @Composable (header: (@Composable () -> Unit)?) -> Unit = { header ->
                        PlaylistDetailList(
                            videos = shownVideos,
                            mode =
                                PlaylistListMode(
                                    canReorder = canReorder,
                                    canModify = canModify,
                                    selectionMode = selectionMode,
                                    selectedIds = selectedIds,
                                    showAddedDate = sortOrder.showsDateAdded,
                                    isWatchLater = uiState.isWatchLater,
                                    isLikes = uiState.isLikes,
                                    searchQuery = searchQuery.orEmpty(),
                                ),
                            isLoadingMore = uiState.isLoadingMore,
                            hasMorePages = uiState.hasMorePages,
                            onLoadMore = viewModel::loadMore,
                            listState = listState,
                            reorderState = reorderState,
                            onVideoClick = { index, video ->
                                if (selectionMode) {
                                    selectedIds = if (video.id in selectedIds) selectedIds - video.id else selectedIds + video.id
                                } else {
                                    playWholePlaylist(startVideoId = video.id, shuffle = false)
                                }
                            },
                            onRemove = { viewModel.removeVideo(it.id) },
                            onMove = { from, to ->
                                if (to in displayVideos.indices) {
                                    val moved = displayVideos.toMutableList().apply { add(to, removeAt(from)) }
                                    displayVideos = moved
                                    viewModel.reorderVideos(moved.map { it.playlistSetVideoId ?: it.id })
                                }
                            },
                            header = header,
                        )
                    }
                    GlideSidePanes(
                        panes = panes,
                        sidePaneWidth = HeaderPaneWidth,
                        sidePane = {
                            PlaylistHeaderSurface(
                                headerState.thumbnailUrl,
                            ) { PlaylistHeaderPane(state = headerState, actions = headerActions) }
                        },
                        mainPane = {
                            if (twoPane || isSearching) {
                                Column {
                                    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { sortChip() }
                                    list(null)
                                }
                            } else {
                                list { PlaylistHeader(state = headerState, actions = headerActions, sortChip = sortChip) }
                            }
                        },
                    )
                }
            }
            GlideSelectionToolbar(
                visible = selectionMode && selectedIds.isNotEmpty(),
                summary = pluralStringResource(R.plurals.selected_count_template, selectedIds.size, selectedIds.size),
                actions =
                    listOf(
                        GlideSelectionAction(Icons.Outlined.Delete, stringResource(R.string.remove)) {
                            dialog = PlaylistDialog.RemoveSelected(selectedIds)
                        },
                    ),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    PlaylistDetailDialogs(
        dialog = dialog,
        uiState = uiState,
        mergeTargets = mergeTargets,
        viewModel = viewModel,
        onDismiss = { dialog = null },
        onDeleted = onNavigateBack,
        onRemovedSelected = exitSelection,
    )
}

private fun PlaylistUiMessage.resolve(context: Context): String =
    when {
        pluralRes != 0 -> context.resources.getQuantityString(pluralRes, count, *args.toTypedArray())
        args.isEmpty() -> context.getString(stringRes)
        else -> context.getString(stringRes, *args.toTypedArray())
    }
