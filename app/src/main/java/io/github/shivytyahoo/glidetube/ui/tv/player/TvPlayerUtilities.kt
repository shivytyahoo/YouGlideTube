package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContent
import io.github.shivytyahoo.glidetube.ui.tv.components.TvIconButton

private val UtilityButtonSpacing = 12.dp
private val LikeCountSpacing = 4.dp

/** One action of the TV player bar, in the order it appears from the left. */
internal enum class TvPlayerUtilityKey {
    LIKE,
    DISLIKE,
    CAPTIONS,
    SAVE,
    DOWNLOAD,
    COMMENTS,
    LIVE_CHAT,
    INFO,
    MORE,
    SETTINGS,
    RESIZE,
}

/**
 * Which actions the player bar shows, and in which order. A live stream has a chat instead of
 * comments and nothing to download; captions only appear when the video has them. Resize is
 * always last, so the remote reaches it at the end of the row.
 */
internal fun tvPlayerUtilityKeys(
    isLive: Boolean,
    subtitlesAvailable: Boolean,
    captionsButton: Boolean = true,
    commentsButton: Boolean = true,
): List<TvPlayerUtilityKey> =
    buildList {
        add(TvPlayerUtilityKey.LIKE)
        add(TvPlayerUtilityKey.DISLIKE)
        if (subtitlesAvailable && captionsButton) {
            add(TvPlayerUtilityKey.CAPTIONS)
        }
        add(TvPlayerUtilityKey.SAVE)
        if (isLive) {
            add(TvPlayerUtilityKey.LIVE_CHAT)
        } else {
            add(TvPlayerUtilityKey.DOWNLOAD)
            if (commentsButton) add(TvPlayerUtilityKey.COMMENTS)
        }
        add(TvPlayerUtilityKey.INFO)
        add(TvPlayerUtilityKey.MORE)
        add(TvPlayerUtilityKey.SETTINGS)
        add(TvPlayerUtilityKey.RESIZE)
    }

/** How the utility row fits the width it is given: button size, gap, and whether it scrolls. */
internal data class TvUtilityRowLayout(
    val buttonSize: Dp,
    val spacing: Dp,
    val scrollable: Boolean,
    val contentWidth: Dp,
)

/**
 * The full row (ten actions plus the Like count) is wider than a 960dp screen once the
 * transport and overscan take their share, and far wider than 853dp or 640dp. Buttons
 * shrink to fit down to a floor; below that the row scrolls, so Settings and Resize at
 * the end stay reachable and focus scrolls them into view instead of landing offscreen.
 */
internal fun tvUtilityRowLayout(
    availableWidth: Dp,
    utilityCount: Int,
    likeCountWidth: Dp = 0.dp,
): TvUtilityRowLayout {
    if (utilityCount <= 0) return TvUtilityRowLayout(56.dp, UtilityButtonSpacing, false, 0.dp)
    val spacing = if (availableWidth < 560.dp) 8.dp else UtilityButtonSpacing
    val gaps = spacing * (utilityCount - 1)
    val fitted = (availableWidth - gaps - likeCountWidth) / utilityCount
    val buttonSize = fitted.coerceIn(38.dp, 56.dp)
    val contentWidth = buttonSize * utilityCount + gaps + likeCountWidth
    return TvUtilityRowLayout(
        buttonSize = buttonSize,
        spacing = spacing,
        scrollable = contentWidth > availableWidth + 0.5.dp,
        contentWidth = contentWidth,
    )
}

/**
 * The player bar's actions as separate round buttons, like the official TV player's: each one
 * shrinks to fit its width and scrolls when even the smallest buttons cannot, so no
 * button is ever pushed off the right edge with invisible focus.
 * A latched action (liked, captions on) fills with the primary colour. The focused button's name
 * is reported to the shared readout under the bar.
 */
@Composable
internal fun TvPlayerUtilities(
    isLive: Boolean,
    subtitlesAvailable: Boolean,
    subtitlesOn: Boolean,
    actions: TvPlayerUtilityActions,
    modifier: Modifier = Modifier,
    /** The Like button's count, as the phone's like pill shows it; null hides the count. */
    likeCountText: String? = null,
    captionsButton: Boolean = true,
    commentsButton: Boolean = true,
    onFocusChanged: (String, Boolean) -> Unit = { _, _ -> },
) {
    // The phone player's mode names, as its top bar reads them out, plus the stretch mode
    // the TV button cycles as its fourth step.
    val resizeModes =
        listOf(
            stringResource(R.string.resize_fit),
            stringResource(R.string.resize_zoom_fill),
            stringResource(R.string.resize_zoom_2x),
            stringResource(R.string.resize_stretch),
        )
    val utilities =
        tvPlayerUtilityKeys(isLive, subtitlesAvailable, captionsButton, commentsButton).map { key ->
            when (key) {
                TvPlayerUtilityKey.LIKE -> {
                    TvPlayerUtility(
                        Icons.Outlined.ThumbUp,
                        stringResource(R.string.like),
                        actions.onLike,
                        actions.isLiked,
                        likeCountText,
                    )
                }

                TvPlayerUtilityKey.DISLIKE -> {
                    TvPlayerUtility(Icons.Outlined.ThumbDown, stringResource(R.string.dislike), actions.onDislike, actions.isDisliked)
                }

                TvPlayerUtilityKey.CAPTIONS -> {
                    TvPlayerUtility(
                        Icons.Outlined.ClosedCaption,
                        stringResource(R.string.filter_subtitles),
                        actions.onCaptions,
                        subtitlesOn,
                    )
                }

                TvPlayerUtilityKey.SAVE -> {
                    TvPlayerUtility(Icons.AutoMirrored.Outlined.PlaylistAdd, stringResource(R.string.save), actions.onSave)
                }

                TvPlayerUtilityKey.DOWNLOAD -> {
                    TvPlayerUtility(Icons.Outlined.Download, stringResource(R.string.download), actions.onDownload)
                }

                TvPlayerUtilityKey.COMMENTS -> {
                    TvPlayerUtility(Icons.AutoMirrored.Outlined.Comment, stringResource(R.string.comments), actions.onComments)
                }

                TvPlayerUtilityKey.LIVE_CHAT -> {
                    TvPlayerUtility(Icons.Outlined.Forum, stringResource(R.string.live_chat), actions.onLiveChat)
                }

                TvPlayerUtilityKey.INFO -> {
                    TvPlayerUtility(Icons.Outlined.Info, stringResource(R.string.description), actions.onInfo)
                }

                TvPlayerUtilityKey.MORE -> {
                    TvPlayerUtility(Icons.Outlined.MoreVert, stringResource(R.string.more_options), actions.onMore)
                }

                TvPlayerUtilityKey.SETTINGS -> {
                    TvPlayerUtility(Icons.Outlined.Settings, stringResource(R.string.player_settings), actions.onSettings)
                }

                TvPlayerUtilityKey.RESIZE -> {
                    TvPlayerUtility(
                        // One icon per mode, so the readout and the glyph agree: fit keeps the
                        // whole picture, crop fills by cutting, 2x magnifies, stretch distorts.
                        icon =
                            when (actions.resizeMode) {
                                0 -> Icons.Rounded.AspectRatio
                                1 -> Icons.Rounded.Crop
                                2 -> Icons.Rounded.ZoomIn
                                else -> Icons.Rounded.Fullscreen
                            },
                        label = stringResource(R.string.resize_to, resizeModes[actions.resizeMode]),
                        onClick = actions.onResize,
                    )
                }
            }
        }
    BoxWithConstraints(modifier = modifier) {
        // The Like count sits beside its button; reserve room for it so the row's own
        // arithmetic matches what is drawn.
        val layout =
            tvUtilityRowLayout(
                availableWidth = maxWidth,
                utilityCount = utilities.size,
                likeCountWidth = if (likeCountText != null) 48.dp else 0.dp,
            )
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    // Room for the focus lift, so a focused button is never clipped by
                    // the scroll viewport it was brought into.
                    .padding(vertical = 4.dp)
                    .then(
                        if (layout.scrollable) {
                            Modifier.horizontalScroll(rememberScrollState())
                        } else {
                            Modifier
                        },
                    ),
            horizontalArrangement =
                if (layout.scrollable) {
                    Arrangement.spacedBy(layout.spacing)
                } else {
                    Arrangement.spacedBy(layout.spacing, Alignment.End)
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            utilities.forEachIndexed { index, utility ->
                TvPlayerUtilityButton(
                    utility = utility,
                    buttonSize = layout.buttonSize,
                    onFocusChanged = onFocusChanged,
                    // The row's right edge clamps instead of escaping the ring.
                    modifier =
                        if (index == utilities.lastIndex) {
                            Modifier.focusProperties { right = FocusRequester.Cancel }
                        } else {
                            Modifier
                        },
                )
            }
        }
    }
}

/** One round action button; the Like button keeps its count beside its icon. */
@Composable
private fun TvPlayerUtilityButton(
    utility: TvPlayerUtility,
    buttonSize: Dp,
    onFocusChanged: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(LikeCountSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvIconButton(
            modifier = modifier,
            icon = utility.icon,
            contentDescription = utility.label,
            onClick = utility.onClick,
            active = utility.checked,
            buttonSize = buttonSize,
            iconSize = buttonSize / 2,
            onFocusChanged = { focused -> onFocusChanged(utility.label, focused) },
        )
        utility.countText?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelLarge,
                color = PlayerScrimContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The one label the controls row names: a gain wins, a loss clears only its own label. */
internal fun nextFocusedUtilityLabel(
    current: String?,
    label: String,
    focused: Boolean,
): String? =
    if (focused) {
        label
    } else if (current == label) {
        null
    } else {
        current
    }

private class TvPlayerUtility(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val checked: Boolean = false,
    /** Text beside the icon, such as the Like button's count; null shows the icon alone. */
    val countText: String? = null,
)
