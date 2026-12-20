package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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

/** Card fraction on a short screen: narrower cards are shorter, so both sections fit the cap. */
private const val UP_NEXT_COMPACT_CARD_FRACTION = 0.22f

/** The card fraction for a rail capped at [railMaxHeight]; short caps shrink the sections. */
internal fun upNextCardFraction(railMaxHeight: Dp): Float =
    if (railMaxHeight < 280.dp) UP_NEXT_COMPACT_CARD_FRACTION else UP_NEXT_CARD_FRACTION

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
    /** Hoisted by the screen per video, so closing and reopening keeps each row's scroll. */
    relatedListState: LazyListState = rememberLazyListState(),
    queueListState: LazyListState = rememberLazyListState(),
    /** The card focus last rested on, restored on reopen instead of jumping to the first. */
    focusedVideoId: String? = null,
    onFocusedVideoChanged: (String) -> Unit = {},
    /** First related index being browsed; continuation head-trimming stays behind it. */
    onRelatedAnchorChanged: (Int) -> Unit = {},
    /** The height cap the controls gave the rail; a short cap shrinks cards and spacing. */
    railMaxHeight: Dp = Dp.Infinity,
) {
    val upcoming = queue.drop(currentQueueIndex + 1)
    if (upcoming.isEmpty() && relatedVideos.isEmpty()) return
    // Frozen for this opening: a queue change mid-browse must not swap the sections
    // and recreate their list and focus state under the remote.
    val relatedFirst = remember { upcoming.size < SHORT_QUEUE_SIZE }
    // The entry focus requester belongs to the section holding the last focused card,
    // so reopening lands back on that card in whichever row it lives.
    val focusedInRelated = focusedVideoId != null && relatedVideos.any { it.id == focusedVideoId }
    val focusedInQueue = focusedVideoId != null && upcoming.any { it.id == focusedVideoId }
    val effectiveFocusedVideoId = if (focusedInRelated || focusedInQueue) focusedVideoId else null
    val relatedEntryFocus =
        if (focusedInRelated || (!focusedInQueue && relatedFirst) || (!focusedInQueue && upcoming.isEmpty())) {
            firstItemFocusRequester
        } else {
            null
        }
    val queueEntryFocus =
        if (focusedInQueue || (!focusedInRelated && !relatedFirst) || (!focusedInRelated && relatedVideos.isEmpty())) {
            firstItemFocusRequester
        } else {
            null
        }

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
        BoxWithConstraints(modifier = Modifier.padding(if (railMaxHeight < 280.dp) 8.dp else UpNextPanelPadding)) {
            val cardFraction = upNextCardFraction(railMaxHeight)
            val focusPadding = tvFlatCardFocusPadding(maxWidth * cardFraction)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (railMaxHeight < 280.dp) 8.dp else UpNextSectionSpacing),
            ) {
                ProvideTvRowPivot {
                    // Keyed by identity, so a section keeps its list and focus state
                    // wherever it sits; appends land in the same row without a reset.
                    if (relatedFirst) {
                        key("related") {
                            TvUpNextRelatedSection(
                                relatedVideos = relatedVideos,
                                onVideoClick = onVideoClick,
                                firstItemFocusRequester = relatedEntryFocus,
                                onLoadMoreRelated = onLoadMoreRelated,
                                focusPadding = focusPadding,
                                listState = relatedListState,
                                focusedVideoId = effectiveFocusedVideoId,
                                onFocusedVideoChanged = onFocusedVideoChanged,
                                onAnchorChanged = onRelatedAnchorChanged,
                                cardFraction = cardFraction,
                            )
                        }
                        key("queue") {
                            TvUpNextQueueSection(
                                upcoming = upcoming,
                                onVideoClick = onVideoClick,
                                firstItemFocusRequester = queueEntryFocus,
                                focusPadding = focusPadding,
                                listState = queueListState,
                                focusedVideoId = effectiveFocusedVideoId,
                                onFocusedVideoChanged = onFocusedVideoChanged,
                                cardFraction = cardFraction,
                            )
                        }
                    } else {
                        key("queue") {
                            TvUpNextQueueSection(
                                upcoming = upcoming,
                                onVideoClick = onVideoClick,
                                firstItemFocusRequester = queueEntryFocus,
                                focusPadding = focusPadding,
                                listState = queueListState,
                                focusedVideoId = effectiveFocusedVideoId,
                                onFocusedVideoChanged = onFocusedVideoChanged,
                                cardFraction = cardFraction,
                            )
                        }
                        key("related") {
                            TvUpNextRelatedSection(
                                relatedVideos = relatedVideos,
                                onVideoClick = onVideoClick,
                                firstItemFocusRequester = relatedEntryFocus,
                                onLoadMoreRelated = onLoadMoreRelated,
                                focusPadding = focusPadding,
                                listState = relatedListState,
                                focusedVideoId = effectiveFocusedVideoId,
                                onFocusedVideoChanged = onFocusedVideoChanged,
                                onAnchorChanged = onRelatedAnchorChanged,
                                cardFraction = cardFraction,
                            )
                        }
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
    listState: LazyListState,
    focusedVideoId: String?,
    onFocusedVideoChanged: (String) -> Unit,
    cardFraction: Float = UP_NEXT_CARD_FRACTION,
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
        listState = listState,
        focusedVideoId = focusedVideoId,
        onFocusedVideoChanged = onFocusedVideoChanged,
        cardFraction = cardFraction,
    )
}

@Composable
private fun TvUpNextRelatedSection(
    relatedVideos: List<Video>,
    onVideoClick: (Video) -> Unit,
    firstItemFocusRequester: FocusRequester?,
    onLoadMoreRelated: (() -> Unit)?,
    focusPadding: PaddingValues,
    listState: LazyListState,
    focusedVideoId: String?,
    onFocusedVideoChanged: (String) -> Unit,
    onAnchorChanged: (Int) -> Unit,
    cardFraction: Float = UP_NEXT_CARD_FRACTION,
) {
    if (relatedVideos.isEmpty()) return
    TvUpNextSection(
        title = stringResource(R.string.up_next),
        videos = relatedVideos,
        keyPrefix = "related",
        // Related ids are distinct: a stable key keeps focus and scroll anchored on
        // the same card while new pages append behind it in the same row.
        stableKeys = true,
        onVideoClick = onVideoClick,
        firstItemFocusRequester = firstItemFocusRequester,
        onNearEnd = onLoadMoreRelated,
        focusPadding = focusPadding,
        listState = listState,
        focusedVideoId = focusedVideoId,
        onFocusedVideoChanged = onFocusedVideoChanged,
        onAnchorChanged = onAnchorChanged,
        cardFraction = cardFraction,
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
    listState: LazyListState,
    focusedVideoId: String?,
    onFocusedVideoChanged: (String) -> Unit,
    onAnchorChanged: ((Int) -> Unit)? = null,
    cardFraction: Float = UP_NEXT_CARD_FRACTION,
) {
    val currentOnNearEnd by rememberUpdatedState(onNearEnd)
    val currentOnAnchorChanged by rememberUpdatedState(onAnchorChanged)
    val currentFocusedVideoId by rememberUpdatedState(focusedVideoId)
    // Queue ids can repeat; the occurrence number keeps each card's key stable when
    // the queue shifts, instead of every key changing with its index.
    val itemKeys =
        remember(videos, keyPrefix, stableKeys) {
            val occurrences = HashMap<String, Int>()
            videos.map { video ->
                if (stableKeys) {
                    "${keyPrefix}_${video.id}"
                } else {
                    val occurrence = occurrences.getOrDefault(video.id, 0)
                    occurrences[video.id] = occurrence + 1
                    "${keyPrefix}_${video.id}_$occurrence"
                }
            }
        }
    if (onAnchorChanged != null) {
        // Report the browsing anchor (first visible or focused, whichever is earlier)
        // so a landing page appends without trimming the cards being browsed.
        LaunchedEffect(listState, videos) {
            snapshotFlow {
                val firstVisible =
                    listState.layoutInfo.visibleItemsInfo
                        .firstOrNull()
                        ?.index ?: 0
                val focusedIndex = videos.indexOfFirst { it.id == currentFocusedVideoId }
                if (focusedIndex >= 0) minOf(firstVisible, focusedIndex) else firstVisible
            }.distinctUntilChanged().collectLatest { anchor -> currentOnAnchorChanged?.invoke(anchor) }
        }
    }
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
            itemsIndexed(videos, key = { index, _ -> itemKeys[index] }) { index, video ->
                MediaVideoCard(
                    video = video,
                    onClick = { onVideoClick(video) },
                    useInternalPadding = false,
                    modifier =
                        Modifier
                            .fillParentMaxWidth(cardFraction)
                            .onFocusChanged { if (it.isFocused) onFocusedVideoChanged(video.id) }
                            .then(
                                // The entry requester lands on the card focus last rested
                                // on (reopen), or the first card on a first opening.
                                if (
                                    firstItemFocusRequester != null &&
                                    (video.id == focusedVideoId || (focusedVideoId == null && index == 0))
                                ) {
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
