package io.github.shivytyahoo.glidetube.ui.screens.playlists

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.layout.flowBottomContentPadding
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistVideoRow
import io.github.shivytyahoo.glidetube.ui.components.library.libraryListThumbnailWidth
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideLoadingIndicator
import io.github.shivytyahoo.glidetube.ui.components.shared.ReorderableLazyListState
import io.github.shivytyahoo.glidetube.ui.components.shared.animateMediaListItem

/** How the list lets the viewer act on its videos. */
internal class PlaylistListMode(
    val canReorder: Boolean,
    val canModify: Boolean,
    val selectionMode: Boolean,
    val selectedIds: Set<String>,
    val showAddedDate: Boolean,
    val isWatchLater: Boolean,
    val isLikes: Boolean = false,
    val searchQuery: String = "",
)

/**
 * The playlist's videos under an optional [header]. Positions in [reorderState] count the header
 * as item zero, so the list and the reorder state must agree on whether it is there.
 */
@Composable
internal fun PlaylistDetailList(
    videos: List<Video>,
    mode: PlaylistListMode,
    isLoadingMore: Boolean,
    hasMorePages: Boolean = false,
    onLoadMore: () -> Unit = {},
    listState: LazyListState,
    reorderState: ReorderableLazyListState,
    onVideoClick: (index: Int, video: Video) -> Unit,
    onRemove: (Video) -> Unit,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(bottom = flowBottomContentPadding()),
    header: (@Composable () -> Unit)? = null,
) {
    // Page-on-scroll: ask for the next page a few rows before the end. Keyed by the
    // last video so a landed page re-arms the trigger while the viewer stays near it.
    LaunchedEffect(listState, videos.lastOrNull()?.id, hasMorePages) {
        if (!hasMorePages) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - LOAD_MORE_AHEAD_ITEMS
        }.collect { nearEnd -> if (nearEnd) onLoadMore() }
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val thumbnailWidth = remember(maxWidth) { libraryListThumbnailWidth(maxWidth) }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
            if (header != null) item(key = "playlist-header", contentType = "header") { header() }
            if (videos.isEmpty() && mode.searchQuery.isNotBlank()) {
                item(key = "playlist-no-results", contentType = "empty") {
                    GlideEmptyState(
                        title = stringResource(R.string.playlist_search_no_results, mode.searchQuery.trim()),
                        icon = Icons.Outlined.SearchOff,
                    )
                }
            } else if (videos.isEmpty() && !isLoadingMore) {
                item(key = "playlist-empty", contentType = "empty") {
                    when {
                        mode.isLikes -> {
                            GlideEmptyState(
                                title = stringResource(R.string.liked_videos_empty_title),
                                subtitle = stringResource(R.string.liked_videos_empty_body),
                                icon = Icons.Outlined.ThumbUp,
                            )
                        }

                        mode.isWatchLater -> {
                            GlideEmptyState(
                                title = stringResource(R.string.no_videos_saved),
                                subtitle = stringResource(R.string.no_videos_saved_body),
                                icon = Icons.Default.WatchLater,
                            )
                        }

                        else -> {
                            GlideEmptyState(
                                title = stringResource(R.string.playlist_empty_title),
                                subtitle = stringResource(R.string.playlist_empty_desc),
                                icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                            )
                        }
                    }
                }
            }
            itemsIndexed(items = videos, key = { _, video -> video.id }, contentType = { _, _ -> "playlist-video" }) { index, video ->
                PlaylistVideoRow(
                    modifier = if (mode.canReorder) Modifier else animateMediaListItem(),
                    video = video,
                    isSelected = video.id in mode.selectedIds,
                    inSelectionMode = mode.selectionMode,
                    canModify = mode.canModify,
                    reorderModifier = if (mode.canReorder) reorderState.itemModifier(index) else Modifier,
                    dragHandleModifier = if (mode.canReorder && !mode.selectionMode) reorderState.handleModifier(index) else Modifier,
                    showDragHandle = mode.canReorder,
                    showAddedDate = mode.showAddedDate,
                    isWatchLater = mode.isWatchLater,
                    isLikes = mode.isLikes,
                    onRemove = { onRemove(video) },
                    onClick = { onVideoClick(index, video) },
                    canMoveUp = index > 0,
                    canMoveDown = index < videos.lastIndex,
                    onMoveUp = if (mode.canReorder) ({ onMove(index, index - 1) }) else null,
                    onMoveDown = if (mode.canReorder) ({ onMove(index, index + 1) }) else null,
                    thumbnailWidth = thumbnailWidth,
                )
            }
            if (isLoadingMore || hasMorePages) {
                item(key = "playlist-loading-more", contentType = "loading") {
                    if (isLoadingMore) {
                        GlideLoadingIndicator(modifier = Modifier.padding(vertical = 24.dp))
                    }
                }
            }
        }
    }
}

private const val LOAD_MORE_AHEAD_ITEMS = 6
