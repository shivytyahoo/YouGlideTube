package io.github.shivytyahoo.glidetube.ui.components.shared.card

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.shared.ChannelAvatarStack
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaThumbnailDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.focusSafeTextWidthFraction
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberMediaPalette
import io.github.shivytyahoo.glidetube.ui.components.shared.videoMetadataLine
import io.github.shivytyahoo.glidetube.ui.theme.videoCardGradient

/** The thumbnail across the full width with the details beneath: feeds and grids. */
@Composable
internal fun VideoCardStacked(
    video: Video,
    onClick: () -> Unit,
    showChannel: Boolean,
    useInternalPadding: Boolean,
    reason: String?,
    whyShown: String?,
    modifier: Modifier = Modifier,
    previewContent: (@Composable BoxScope.() -> Unit)? = null,
) {
    // TV renders the flat tile below: a bare 16:9 thumbnail and text, no shadow, gradient,
    // border, palette fetch, avatar image or per-card lookups. The branch runs before any
    // remembered state, so the phone card's hooks never run on TV and vice versa.
    if (LocalDpadNavigation.current) {
        TvFlatVideoCard(
            video = video,
            onClick = onClick,
            showChannel = showChannel,
            useInternalPadding = useInternalPadding,
            reason = reason,
            whyShown = whyShown,
            modifier = modifier,
            previewContent = previewContent,
        )
        return
    }
    val state = rememberVideoCardState(video)
    val cardPreferences = LocalVideoCardPreferences.current
    val actions = LocalVideoCardActions.current
    // Morphe's cards carry their own color each: a video's is its thumbnail palette
    // base, read cache-only so a tint never downloads a picture. Until the palette
    // resolves the base is the surface fallback, which reads as "no palette" — the
    // card stays tonal instead of flashing a wrong color.
    val palette = rememberMediaPalette(state.thumbnailUrl, animated = false, cacheOnly = true)
    val cardScheme = MaterialTheme.colorScheme
    val hasPalette = palette.base != cardScheme.surface

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (useInternalPadding) Modifier.padding(horizontal = VideoCardDefaults.Inset) else Modifier),
    ) {
        // A floating glass card, not a bordered box: Morphe's cards carry no grey
        // outline — they lift off the background with a light tonal fill and a soft
        // rim. The batch 6 outlineVariant border read as a plain border around every
        // video, which is what the user rejected; a white rim at low alpha plus a
        // soft shadow gives the glass edge instead. Morphe's own gradients still do
        // not belong here — they live on its per-app home cards, not on video
        // thumbnails, and the batch 4 uniform blue-teal gradient is what striped
        // the feed.
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .shadow(2.dp, MaterialTheme.shapes.largeIncreased)
                    .clip(MaterialTheme.shapes.largeIncreased)
                    .then(
                        if (hasPalette) {
                            Modifier.background(videoCardGradient(palette.base), MaterialTheme.shapes.largeIncreased)
                        } else {
                            Modifier.background(cardScheme.surfaceContainerHigh, MaterialTheme.shapes.largeIncreased)
                        },
                    ).border(1.dp, Color.White.copy(alpha = 0.12f), MaterialTheme.shapes.largeIncreased)
                    .videoCardClickable(state, onClick),
        ) {
            Column {
                Box(Modifier.fillMaxWidth()) {
                    VideoCardThumbnail(
                        state = state,
                        isUpcoming = video.isUpcoming,
                        shape =
                            MaterialTheme.shapes.largeIncreased.copy(
                                bottomStart = CornerSize(0.dp),
                                bottomEnd = CornerSize(0.dp),
                            ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // A preview surface over the thumbnail, clipped to the same top-rounded
                    // shape; the surface itself crossfades in, so the thumbnail stays visible
                    // until the first preview frame renders.
                    if (previewContent != null) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .clip(
                                    MaterialTheme.shapes.largeIncreased.copy(
                                        bottomStart = CornerSize(0.dp),
                                        bottomEnd = CornerSize(0.dp),
                                    ),
                                ),
                        ) {
                            previewContent()
                        }
                    }
                }

                // The avatar's 48 dp target overhangs its 40 dp image by 4 dp, so the row gives those 4 dp back
                // and the avatar still lines up where it always has.
                CardDetailsRow(
                    spacing = if (showChannel) 8.dp else 12.dp,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                    avatar = {
                        if (showChannel) {
                            ChannelAvatarStack(
                                urls = state.avatarUrls,
                                contentDescription = state.channelName,
                                avatarSize = VideoCardDefaults.AvatarSize,
                                modifier =
                                    Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .videoCardChannelClickable(state),
                            )
                        }
                    },
                    actions = {
                        VideoCardSideActions(
                            state = state,
                            showWatched = false,
                            onWatched = actions.onWatched,
                            alignTo = 12.dp,
                        )
                    },
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (hasPalette) palette.onBase else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Text(
                            text =
                                videoMetadataLine(
                                    video = video,
                                    isUpcoming = video.isUpcoming,
                                    channelName = state.channelName,
                                    includeChannel = showChannel,
                                ),
                            style = MaterialTheme.typography.bodySmall,
                            color =
                                if (hasPalette) {
                                    palette.onBase.copy(alpha = 0.75f)
                                } else if (video.isUpcoming) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        MembersOnlyLabel(video)
                        reason?.let { CardReasonLabel(it) }
                    }
                }

                if (!LocalDpadNavigation.current && (cardPreferences.actionsEnabled || cardPreferences.markWatchedEnabled)) {
                    VideoCardFeedback(
                        state = state,
                        showRating = cardPreferences.actionsEnabled,
                        showWatched = cardPreferences.markWatchedEnabled,
                        actions = actions,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 16.dp),
                    )
                }
            }
        }
    }

    VideoCardSheets(state = state, showChannel = showChannel, whyShown = whyShown)
}

/** The gap between the flat TV card's thumbnail and its title. */
private val TvFlatCardSpacing = 8.dp

/**
 * The room under the flat TV card's last text line. The focus ring is drawn inside the card's
 * bounds, so without this the ring's bottom stroke cuts through the views-and-age line.
 */
private val TvFlatCardBottomPadding = 12.dp

/**
 * The padding a TV shelf row needs around its cards so a focused card stays whole: the card
 * scales to [TV_FOCUS_SCALE] around its centre while the row clamps to its bounds, so the first
 * card overhangs the row's left edge and the last its right edge, and every focused card overhangs
 * the top and bottom. Each side needs half the scale growth of that side's size. The card is a
 * 16:9 thumbnail, a two-line title, a channel line and a metadata line, with [TvFlatCardSpacing]
 * between each pair; [titleLineHeight] and [bodyLineHeight] are the theme's line heights for
 * those lines.
 */
internal fun tvFlatCardFocusPadding(
    cardWidth: Dp,
    titleLineHeight: Dp,
    bodyLineHeight: Dp,
): PaddingValues {
    val cardHeight =
        cardWidth / MediaThumbnailDefaults.VideoAspectRatio + TvFlatCardSpacing * 3 +
            titleLineHeight * 2 + bodyLineHeight * 2 + TvFlatCardBottomPadding
    return PaddingValues(
        horizontal = tvFocusOverhang(cardWidth),
        vertical = tvFocusOverhang(cardHeight),
    )
}

/**
 * The same padding, with the line heights read from the theme: the flat TV card's title is
 * titleLarge and its channel and metadata lines are bodyMedium, so these are the heights the card
 * itself uses. Keep this in step with [TvFlatVideoCard] or a focused title clips again.
 */
@Composable
internal fun tvFlatCardFocusPadding(cardWidth: Dp): PaddingValues {
    val density = LocalDensity.current
    val titleLineHeight =
        with(density) {
            MaterialTheme.typography.titleLarge.lineHeight
                .toDp()
        }
    val bodyLineHeight =
        with(density) {
            MaterialTheme.typography.bodyMedium.lineHeight
                .toDp()
        }
    return tvFlatCardFocusPadding(cardWidth, titleLineHeight, bodyLineHeight)
}

/**
 * The TV tile: a flat 16:9 thumbnail, the title, the channel name and the views and age — no
 * shadow, gradient, border, palette fetch or avatar image. The channel name stays a focus stop
 * of its own (the avatar's job on the phone card), so the remote can still reach the channel,
 * and the Menu key still opens the quick actions through [videoCardClickable].
 */
@Composable
private fun TvFlatVideoCard(
    video: Video,
    onClick: () -> Unit,
    showChannel: Boolean,
    useInternalPadding: Boolean,
    reason: String?,
    whyShown: String?,
    modifier: Modifier = Modifier,
    previewContent: (@Composable BoxScope.() -> Unit)? = null,
) {
    val watchProgress = rememberWatchProgress(video.id)
    val sheets = remember { VideoCardSheetState() }
    val preferences = LocalVideoCardPreferences.current
    val state =
        remember(video, watchProgress, sheets) {
            VideoCardState(
                video = video,
                title = video.title,
                thumbnailUrl = video.thumbnailUrl,
                deArrowTitle = false,
                deArrowFrameUrl = null,
                deArrowBadgeEnabled = false,
                channelName = video.channelName,
                collaborators = emptyList(),
                watchProgress = watchProgress,
                showReminderBadge = video.isUpcoming && video.id in preferences.upcomingReminderIds,
                sheets = sheets,
            )
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (useInternalPadding) Modifier.padding(horizontal = VideoCardDefaults.Inset) else Modifier),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .videoCardClickable(state, onClick),
            verticalArrangement = Arrangement.spacedBy(TvFlatCardSpacing),
        ) {
            // The settled-focus preview draws over the thumbnail, clipped to the same
            // shape; the surface itself stays transparent until the first preview frame
            // renders, so the thumbnail underneath is the placeholder and nothing in
            // the card moves, resizes or reflows when the preview starts or stops.
            Box(Modifier.fillMaxWidth()) {
                VideoCardThumbnail(
                    state = state,
                    isUpcoming = video.isUpcoming,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (previewContent != null) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(MaterialTheme.shapes.medium),
                    ) {
                        previewContent()
                    }
                }
            }
            // The text sits in a centred column narrower than the card by the focus overhang on
            // each side: the card scales to TV_FOCUS_SCALE around its centre while the text is
            // clipped to the card's layout bounds, so a full-width title loses its first and last
            // characters when focused. This wide, the scaled text spans the card, with a hair
            // to spare.
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth(focusSafeTextWidthFraction(TV_FOCUS_SCALE))
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = TvFlatCardBottomPadding),
                verticalArrangement = Arrangement.spacedBy(TvFlatCardSpacing),
            ) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showChannel) {
                    Text(
                        text = state.channelName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.videoCardChannelClickable(state),
                    )
                }
                Text(
                    text =
                        videoMetadataLine(
                            video = video,
                            isUpcoming = video.isUpcoming,
                            channelName = state.channelName,
                            includeChannel = false,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        if (video.isUpcoming) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MembersOnlyLabel(video)
                reason?.let { CardReasonLabel(it) }
            }
        }
    }

    VideoCardSheets(state = state, showChannel = showChannel, whyShown = whyShown)
}

/** Whether [width] holds the avatar, the menu and a title of at least [minTitleWidth] side by side. */
internal fun showsAvatarBesideTitle(
    width: Int,
    avatarWidth: Int,
    actionsWidth: Int,
    gap: Int,
    minTitleWidth: Int,
): Boolean = avatarWidth > 0 && width - actionsWidth - gap - avatarWidth - gap >= minTitleWidth

/** Narrower than this, a title beside the avatar wraps to a few letters a line. */
private val MinTitleWidth = 80.dp

/**
 * The details under the thumbnail: avatar, text, then the menu. A card too narrow for a readable
 * title beside the avatar, such as three cards across a phone, leaves the avatar out; the channel
 * name is still in the line under the title.
 */
@Composable
private fun CardDetailsRow(
    spacing: Dp,
    avatar: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    text: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(avatar, text, actions),
        modifier = modifier,
    ) { (avatarMeasurables, textMeasurables, actionMeasurables), constraints ->
        val width = constraints.maxWidth
        val gap = spacing.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val actionPlaceables = actionMeasurables.map { it.measure(loose) }
        val actionsWidth = actionPlaceables.maxOfOrNull { it.width } ?: 0
        val avatarPlaceables = avatarMeasurables.map { it.measure(loose) }
        val avatarWidth = avatarPlaceables.maxOfOrNull { it.width } ?: 0
        val showAvatar = showsAvatarBesideTitle(width, avatarWidth, actionsWidth, gap, MinTitleWidth.roundToPx())
        val textX = if (showAvatar) avatarWidth + gap else 0
        val textWidth = (width - actionsWidth - gap - textX).coerceAtLeast(0)
        val textPlaceables = textMeasurables.map { it.measure(loose.copy(minWidth = textWidth, maxWidth = textWidth)) }
        val height =
            maxOf(
                textPlaceables.maxOfOrNull { it.height } ?: 0,
                if (showAvatar) avatarPlaceables.maxOfOrNull { it.height } ?: 0 else 0,
                actionPlaceables.maxOfOrNull { it.height } ?: 0,
            ).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) {
            if (showAvatar) avatarPlaceables.forEach { it.placeRelative(0, 0) }
            textPlaceables.forEach { it.placeRelative(textX, 0) }
            actionPlaceables.forEach { it.placeRelative(width - actionsWidth, 0) }
        }
    }
}
