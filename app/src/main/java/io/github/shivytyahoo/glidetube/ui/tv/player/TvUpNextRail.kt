package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.shared.card.MediaVideoCard
import io.github.shivytyahoo.glidetube.ui.components.shared.card.tvFlatCardFocusPadding
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import io.github.shivytyahoo.glidetube.ui.tv.focus.ProvideTvRowPivot
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Three cards across and the edge of a fourth, so the row reads as one that scrolls on. */
private const val UP_NEXT_CARD_FRACTION = 0.31f

/** The width of one Up Next card: the rail's width times [UP_NEXT_CARD_FRACTION]. */
internal fun upNextCardWidth(rowWidth: Dp): Dp = rowWidth * UP_NEXT_CARD_FRACTION

/** How few queue videos count as a short queue: the related shelf leads then, instead of hiding behind it. */
private const val SHORT_QUEUE_SIZE = 4

/** How close to a row's end the remote must get before the next page of related videos is fetched. */
private const val LOAD_MORE_TRAILING_ITEMS = 3

private val UpNextCardSpacing = 16.dp
private val UpNextPanelPadding = 16.dp
private val UpNextSectionSpacing = 16.dp

/**
 * The rows under the player controls: the rest of the queue and the related videos, as two
 * sections instead of one masking the other. A short queue puts the related shelf first, so a
 * video opened on its own still shows suggestions at once; a long queue keeps the queue first.
 * The related row fetches its next page as the remote nears its end, so the list keeps growing
 * while the user scrolls instead of stopping after the first page.
 */
@Composable
internal fun TvUpNextRail(
    queue: List<Video>,
    currentQueueIndex: Int,
    relatedVideos: List<Video>,
    onVideoClick: (Video) -> Unit,
    firstItemFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    /** Fetches the next page of related videos; null leaves the rail a fixed first page. */
    onLoadMoreRelated: (() -> Unit)? = null,
) {
    val upcoming = queue.drop(currentQueueIndex + 1)
    if (upcoming.isEmpty() && relatedVideos.isEmpty()) return
    val relatedFirst = upcoming.size < SHORT_QUEUE_SIZE

    // Opening Up Next is the moment to grow the related shelf: the first page is all the
    // player loads on its own, so without this the rail would stay short until the remote
    // reached its end. The loader drops the call while a page is in flight or before the
    // first page's token exists.
    val currentOnLoadMoreRelated by rememberUpdatedState(onLoadMoreRelated)
    LaunchedEffect(Unit) {
        currentOnLoadMoreRelated?.invoke()
    }

    // A solid panel, so the cards and their text stand out over any frame.
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        // The focused card scales around its centre while the row clamps to its bounds, and this
        // row had no room at all: the first card's title lost its first characters at the row's
        // left edge and every focused card lost its top and bottom. The padding holds that
        // overhang on all four sides, sized from the card itself so it tracks the focus scale.
        // The card is a fraction of the rail, so the rail is measured first.
        BoxWithConstraints(modifier = Modifier.padding(UpNextPanelPadding)) {
            val focusPadding = tvFlatCardFocusPadding(upNextCardWidth(maxWidth))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(UpNextSectionSpacing),
            ) {
                ProvideTvRowPivot {
                    if (relatedFirst) {
                        TvUpNextRelatedSection(
                            relatedVideos = relatedVideos,
                            onVideoClick = onVideoClick,
                            firstItemFocusRequester = firstItemFocusRequester,
                            onLoadMoreRelated = onLoadMoreRelated,
                            focusPadding = focusPadding,
                        )
                        TvUpNextQueueSection(
                            upcoming = upcoming,
                            onVideoClick = onVideoClick,
                            firstItemFocusRequester = if (relatedVideos.isEmpty()) firstItemFocusRequester else null,
                            focusPadding = focusPadding,
                        )
                    } else {
                        TvUpNextQueueSection(
                            upcoming = upcoming,
                            onVideoClick = onVideoClick,
                            firstItemFocusRequester = firstItemFocusRequester,
                            focusPadding = focusPadding,
                        )
                        TvUpNextRelatedSection(
                            relatedVideos = relatedVideos,
                            onVideoClick = onVideoClick,
                            firstItemFocusRequester = null,
                            onLoadMoreRelated = onLoadMoreRelated,
                            focusPadding = focusPadding,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvUpNextQueueSection(
    upcoming: List<Video>,
    onVideoClick: (Video) -> Unit,
    firstItemFocusRequester: FocusRequester?,
    focusPadding: PaddingValues,
) {
    if (upcoming.isEmpty()) return
    TvUpNextSection(
        title = stringResource(R.string.tv_player_queue),
        videos = upcoming,
        keyPrefix = "queue",
        onVideoClick = onVideoClick,
        firstItemFocusRequester = firstItemFocusRequester,
        onNearEnd = null,
        focusPadding = focusPadding,
    )
}

@Composable
private fun TvUpNextRelatedSection(
    relatedVideos: List<Video>,
    onVideoClick: (Video) -> Unit,
    firstItemFocusRequester: FocusRequester?,
    onLoadMoreRelated: (() -> Unit)?,
    focusPadding: PaddingValues,
) {
    if (relatedVideos.isEmpty()) return
    TvUpNextSection(
        title = stringResource(R.string.up_next),
        videos = relatedVideos,
        keyPrefix = "related",
        // Related ids are distinct and the window slides: a stable key keeps focus and
        // scroll anchored on the same card when rows leave the head.
        stableKeys = true,
        onVideoClick = onVideoClick,
        firstItemFocusRequester = firstItemFocusRequester,
        onNearEnd = onLoadMoreRelated,
        focusPadding = focusPadding,
    )
}

@Composable
private fun TvUpNextSection(
    title: String,
    videos: List<Video>,
    keyPrefix: String,
    stableKeys: Boolean = false,
    onVideoClick: (Video) -> Unit,
    firstItemFocusRequester: FocusRequester?,
    onNearEnd: (() -> Unit)?,
    focusPadding: PaddingValues,
) {
    val listState = rememberLazyListState()
    val currentOnNearEnd by rememberUpdatedState(onNearEnd)
    if (onNearEnd != null) {
        LaunchedEffect(listState, videos.size) {
            snapshotFlow {
                listState.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: 0
            }.map { lastVisible -> lastVisible >= videos.size - LOAD_MORE_TRAILING_ITEMS }
                .distinctUntilChanged()
                .collectLatest { nearEnd ->
                    if (nearEnd) currentOnNearEnd?.invoke()
                }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().dpadFocusGroup(),
            contentPadding = focusPadding,
            horizontalArrangement = Arrangement.spacedBy(UpNextCardSpacing),
        ) {
            itemsIndexed(videos, key = {
                index,
                video,
                ->
                if (stableKeys) "${keyPrefix}_${video.id}" else "${keyPrefix}_${video.id}_$index"
            }) { index, video ->
                MediaVideoCard(
                    video = video,
                    onClick = { onVideoClick(video) },
                    useInternalPadding = false,
                    modifier =
                        Modifier
                            .fillParentMaxWidth(UP_NEXT_CARD_FRACTION)
                            .then(
                                if (index == 0 && firstItemFocusRequester != null) {
                                    Modifier.focusRequester(firstItemFocusRequester)
                                } else {
                                    Modifier
                                },
                            ),
                )
            }
        }
    }
}
