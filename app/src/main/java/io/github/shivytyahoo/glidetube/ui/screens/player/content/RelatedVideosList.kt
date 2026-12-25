package io.github.shivytyahoo.glidetube.ui.screens.player.content

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.data.local.PlayerRelatedCardStyle
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.FeedGridLayout
import io.github.shivytyahoo.glidetube.ui.components.partialRowIndices
import io.github.shivytyahoo.glidetube.ui.components.shared.card.MediaVideoCard
import io.github.shivytyahoo.glidetube.ui.components.shared.card.VideoCardLayout

/**
 * Whether the related list is close enough to its end to fetch the next Up Next page:
 * the last visible row within [threshold] rows of the tail. Pure, so the trigger is
 * pinned by tests instead of by scrolling a device.
 */
internal fun shouldLoadMoreRelated(
    lastVisibleIndex: Int,
    totalItems: Int,
    threshold: Int = RELATED_LOAD_MORE_THRESHOLD,
): Boolean = totalItems > 0 && lastVisibleIndex >= totalItems - 1 - threshold

internal const val RELATED_LOAD_MORE_THRESHOLD = 5

/**
 * Endless Up Next for a scrolling related list: whenever the tail comes within the
 * threshold, ask for the next continuation page. Re-armed by [relatedCount] so a short
 * page that lands while the tail is still on screen fetches the following one; the
 * loader itself drops in-flight repeats and stops at the lane's end.
 */
@Composable
internal fun RelatedEndlessEffect(
    listState: LazyListState,
    relatedCount: Int,
    onLoadMore: () -> Unit,
) {
    LaunchedEffect(listState, relatedCount) {
        snapshotFlow {
            val layout = listState.layoutInfo
            shouldLoadMoreRelated(
                lastVisibleIndex = layout.visibleItemsInfo.lastOrNull()?.index ?: -1,
                totalItems = layout.totalItemsCount,
            )
        }.collect { nearEnd -> if (nearEnd && relatedCount > 0) onLoadMore() }
    }
}

/**
 * Related videos content for LazyListScope.
 */
internal fun LazyListScope.relatedVideosContent(
    relatedVideos: List<Video>,
    onVideoClick: (Video) -> Unit,
    cardStyle: PlayerRelatedCardStyle = PlayerRelatedCardStyle.FULL_WIDTH,
) {
    // Video items
    items(
        count = relatedVideos.size,
        key = { index -> relatedVideos[index].id },
    ) { index ->
        val relatedVideo = relatedVideos[index]
        when (cardStyle) {
            PlayerRelatedCardStyle.COMPACT -> {
                MediaVideoCard(
                    video = relatedVideo,
                    layout = VideoCardLayout.Row,
                    onClick = { onVideoClick(relatedVideo) },
                )
            }

            PlayerRelatedCardStyle.FULL_WIDTH -> {
                MediaVideoCard(
                    video = relatedVideo,
                    onClick = { onVideoClick(relatedVideo) },
                    modifier = Modifier.padding(vertical = RelatedCardVerticalPadding),
                )
            }
        }
    }
}

/**
 * The related list on a wide single-pane player: the shared feed grid's columns, chunked into rows
 * of a [androidx.compose.foundation.lazy.LazyColumn] so the video details above keep their own
 * padding. A row the grid cannot fill, and every row in the compact style, is a thumbnail-left card
 * whose thumbnail is one grid column wide.
 */
internal fun LazyListScope.relatedVideosGridContent(
    relatedVideos: List<Video>,
    layout: FeedGridLayout,
    onVideoClick: (Video) -> Unit,
    cardStyle: PlayerRelatedCardStyle = PlayerRelatedCardStyle.FULL_WIDTH,
) {
    val columns = if (cardStyle == PlayerRelatedCardStyle.COMPACT) 1 else layout.columns
    val rows = relatedGridRows(relatedVideos.size, columns)

    items(
        count = rows.size,
        key = { index -> rows[index].joinToString { relatedVideos[it].id } },
        contentType = { index -> if (rows[index].size == 1) "related_row" else "related_grid_row" },
    ) { index ->
        val row = rows[index]
        if (row.size == 1) {
            val video = relatedVideos[row.single()]
            MediaVideoCard(
                video = video,
                layout = VideoCardLayout.Row,
                onClick = { onVideoClick(video) },
                thumbnailWidth = layout.thumbnailWidth,
                modifier = Modifier.padding(horizontal = layout.contentPadding),
            )
        } else {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = layout.contentPadding, vertical = GridRowVerticalPadding),
            ) {
                row.forEach { videoIndex ->
                    val video = relatedVideos[videoIndex]
                    Box(modifier = Modifier.weight(1f)) {
                        MediaVideoCard(video = video, onClick = { onVideoClick(video) })
                    }
                }
            }
        }
    }
}

/**
 * Whether the related list lays out as [relatedVideosGridContent]: always on the medium layout, and on
 * a phone once Cards per row asks for more than one full-width card.
 */
internal fun relatedListUsesGrid(
    isMediumLayout: Boolean,
    cardStyle: PlayerRelatedCardStyle,
    layout: FeedGridLayout,
): Boolean = isMediumLayout || (cardStyle == PlayerRelatedCardStyle.FULL_WIDTH && layout.columns > 1)

/** Full rows of [columns] indices, then each index a full row cannot hold on a row of its own. */
internal fun relatedGridRows(
    count: Int,
    columns: Int,
): List<List<Int>> {
    val partial = partialRowIndices(List(count) { false }, columns)
    val full = (0 until count).filterNot { it in partial }.chunked(columns.coerceAtLeast(1))
    return full + partial.sorted().map(::listOf)
}

private val GridRowVerticalPadding = 6.dp

/**
 * Home's grid gaps cards by 12 dp; a list scope cannot take arrangement spacing,
 * so each full-width related card carries half the gap on each side. Compact rows
 * already carry their own 4 dp each side and are left alone.
 */
private val RelatedCardVerticalPadding = 6.dp
