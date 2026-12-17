@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package io.github.shivytyahoo.glidetube.ui.components.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.VideoHistoryEntry
import io.github.shivytyahoo.glidetube.data.model.VideoCollaborator
import io.github.shivytyahoo.glidetube.data.model.distinctByNonBlankKey
import io.github.shivytyahoo.glidetube.data.model.hasLikelyCollaborationByline
import io.github.shivytyahoo.glidetube.data.model.toVideo
import io.github.shivytyahoo.glidetube.data.repository.VideoCollaboratorResolver
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaTextBadge
import io.github.shivytyahoo.glidetube.ui.components.shared.VideoThumbnailImage
import io.github.shivytyahoo.glidetube.ui.components.shared.WatchProgressBar
import io.github.shivytyahoo.glidetube.ui.components.shared.card.focusOverhang
import io.github.shivytyahoo.glidetube.ui.components.shared.card.rememberCollaboratorChannelDisplayName
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadShelfRow
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift
import io.github.shivytyahoo.glidetube.ui.components.shared.focusSafeTextWidthFraction
import io.github.shivytyahoo.glidetube.ui.components.shared.onMenuKey
import io.github.shivytyahoo.glidetube.ui.components.shared.pressScale
import io.github.shivytyahoo.glidetube.ui.components.shared.quickactions.VideoQuickActionsBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.shared.skipDpadFocus
import io.github.shivytyahoo.glidetube.ui.components.shared.thumbnailGradientOverlay

object ContinueWatchingShelfDefaults {
    val CardWidth: Dp = 350.dp
}

/**
 * The padding a Continue Watching row needs on TV so a focused card stays whole: the card scales
 * to [FocusLiftDefaults.CARD_SCALE] around its centre while the row clamps to its bounds, so the
 * first card overhangs the row's left edge and the last its right edge, and every focused card
 * overhangs the top and bottom. Each side needs half the scale growth of that side's size. The
 * card is a 16:9 thumbnail, a two-line title and a channel line, and the row is at least the
 * 48 dp remove button tall; the title's line height is its font size times 1.12, the height the
 * card itself uses.
 */
@Composable
private fun continueWatchingFocusPadding(cardWidth: Dp): PaddingValues {
    val density = LocalDensity.current
    val titleLineHeight =
        with(density) {
            (MaterialTheme.typography.bodySmall.fontSize * 1.12f)
                .toDp()
        }
    val channelLineHeight =
        with(density) {
            MaterialTheme.typography.labelSmall.lineHeight
                .toDp()
        }
    val cardHeight =
        cardWidth * 9f / 16f + 6.dp +
            maxOf(titleLineHeight * 2 + 4.dp + channelLineHeight, 48.dp)
    return PaddingValues(
        horizontal = focusOverhang(cardWidth, FocusLiftDefaults.CARD_SCALE),
        vertical = focusOverhang(cardHeight, FocusLiftDefaults.CARD_SCALE),
    )
}

/** [cardWidth] comes from the width the strip scrolls across, so a tablet does not pin phone-sized cards. */
@Composable
fun ContinueWatchingShelf(
    entries: List<VideoHistoryEntry>,
    onVideoClick: (String) -> Unit,
    onRemove: (String) -> Unit = {},
    onSeeAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    cardWidth: Dp = ContinueWatchingShelfDefaults.CardWidth,
) {
    val uniqueEntries =
        remember(entries) {
            entries.distinctByNonBlankKey(VideoHistoryEntry::videoId)
        }
    if (uniqueEntries.isEmpty()) return
    val headerFocus = remember { FocusRequester() }
    var headerHasFocus by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (onSeeAllClick != null) {
                            Modifier
                                .focusRequester(headerFocus)
                                .onFocusChanged { headerHasFocus = it.hasFocus }
                                .clickable(onClick = onSeeAllClick)
                                .dpadFocusHighlight()
                        } else {
                            Modifier
                        },
                    ).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.continue_watching_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (onSeeAllClick != null) {
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        // The focused card scales around its centre while the row clamps to its bounds: without
        // room the first card's title loses its first characters at the row's left edge and every
        // focused card loses its top and bottom. On TV the row's padding holds that overhang,
        // never below the 12 dp it already had; a phone card never lifts, so it keeps its plain
        // 12 dp. The strip card is at most 380 dp wide, so the horizontal overhang never passes
        // 9.5 dp and the 12 dp already covers it — the floor only ever binds on the narrower
        // cards, and the vertical padding is what this adds.
        val focusPadding = if (LocalDpadNavigation.current) continueWatchingFocusPadding(cardWidth) else null
        LazyRow(
            modifier =
                if (onSeeAllClick != null) {
                    Modifier.dpadShelfRow(headerFocus) { headerHasFocus }
                } else {
                    Modifier.dpadFocusGroup()
                },
            contentPadding =
                focusPadding?.let {
                    PaddingValues(
                        horizontal = maxOf(12.dp, it.calculateLeftPadding(LayoutDirection.Ltr)),
                        vertical = it.calculateTopPadding(),
                    )
                } ?: PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(if (LocalDpadNavigation.current) 16.dp else 10.dp),
        ) {
            items(uniqueEntries, key = { it.videoId }) { entry ->
                ContinueWatchingCard(
                    entry = entry,
                    cardWidth = cardWidth,
                    onClick = { onVideoClick(entry.videoId) },
                    onRemove = { onRemove(entry.videoId) },
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    entry: VideoHistoryEntry,
    cardWidth: Dp,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val resolvedCollaborators by produceState<List<VideoCollaborator>>(
        initialValue = emptyList(),
        key1 = entry.videoId,
        key2 = entry.channelName,
    ) {
        value =
            if (entry.channelName.hasLikelyCollaborationByline()) {
                VideoCollaboratorResolver.resolve(entry.videoId)
            } else {
                emptyList()
            }
    }
    val displayChannelName = rememberCollaboratorChannelDisplayName(entry.channelName, resolvedCollaborators)
    val removeLabel = stringResource(R.string.remove_from_history)
    var showMenu by remember { mutableStateOf(false) }

    ShelfVideoCardContent(
        videoId = entry.videoId,
        thumbnailUrl = entry.thumbnailUrl,
        title = entry.title,
        channelName = displayChannelName,
        durationText =
            entry.duration.takeIf { it > 0 }?.let { duration ->
                formatContinueWatchingTime((duration - entry.position).coerceAtLeast(0L))
            },
        progress = (entry.progressPercentage / 100f).coerceIn(0f, 1f),
        width = cardWidth,
        onClick = onClick,
        onLongClick = { showMenu = true },
        trailingContent = {
            IconButton(onClick = onRemove, modifier = Modifier.skipDpadFocus()) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = removeLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        },
    )
    if (showMenu) {
        VideoQuickActionsBottomSheet(
            video = remember(entry) { entry.toVideo() },
            onDismiss = { showMenu = false },
            onRemoveFromCollection = onRemove,
            removeFromCollectionLabel = removeLabel,
        )
    }
}

@Composable
private fun ShelfVideoCardContent(
    videoId: String,
    thumbnailUrl: String,
    title: String,
    channelName: String,
    durationText: String?,
    width: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier =
            modifier
                .width(width)
                .pressScale(interactionSource)
                .focusLift(interactionSource)
                .onMenuKey(onLongClick)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(focusRingShape = MaterialTheme.shapes.medium),
                    onLongClickLabel = stringResource(R.string.more_options),
                    onLongClick = onLongClick,
                    onClick = onClick,
                ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .thumbnailGradientOverlay(),
        ) {
            VideoThumbnailImage(
                videoId = videoId,
                model = thumbnailUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (durationText != null) {
                MediaTextBadge(
                    text = durationText,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp),
                )
            }
            if (progress != null) {
                WatchProgressBar(
                    progress = progress,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        // The text sits in a centred row narrower than the card by the focus overhang on each
        // side: the card scales to CARD_SCALE around its centre while the text is clipped to the
        // card's layout bounds, so a full-width title loses its first characters when focused.
        // On a phone the card never lifts, so the row keeps the full width.
        Row(
            modifier =
                if (LocalDpadNavigation.current) {
                    Modifier
                        .fillMaxWidth(focusSafeTextWidthFraction(FocusLiftDefaults.CARD_SCALE))
                        .align(Alignment.CenterHorizontally)
                } else {
                    Modifier.fillMaxWidth()
                },
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style =
                        MaterialTheme.typography.bodySmall.copy(
                            lineHeight = MaterialTheme.typography.bodySmall.fontSize * 1.12f,
                        ),
                    fontWeight = FontWeight.SemiBold,
                )
                if (channelName.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = channelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            trailingContent?.invoke()
        }
        // Room under the last text line on TV, so the focus ring drawn inside the card's
        // bounds clears the channel name instead of cutting through it.
        if (LocalDpadNavigation.current) {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

private fun formatContinueWatchingTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}
