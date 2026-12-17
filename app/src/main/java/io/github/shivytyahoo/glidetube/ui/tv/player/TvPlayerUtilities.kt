package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * The player bar's actions as separate round buttons, like the official TV player's: each one
 * keeps its full size however many there are, so no button is ever squeezed off the right edge.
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
            stringResource(R.string.resize_fill),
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
                        icon =
                            when (actions.resizeMode) {
                                0 -> Icons.Rounded.AspectRatio
                                1 -> Icons.Rounded.Crop
                                else -> Icons.Rounded.ZoomIn
                            },
                        label = stringResource(R.string.resize_to, resizeModes[actions.resizeMode]),
                        onClick = actions.onResize,
                    )
                }
            }
        }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(UtilityButtonSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        utilities.forEach { utility ->
            TvPlayerUtilityButton(
                utility = utility,
                onFocusChanged = onFocusChanged,
            )
        }
    }
}

/** One round action button; the Like button keeps its count beside its icon. */
@Composable
private fun TvPlayerUtilityButton(
    utility: TvPlayerUtility,
    onFocusChanged: (String, Boolean) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(LikeCountSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvIconButton(
            icon = utility.icon,
            contentDescription = utility.label,
            onClick = utility.onClick,
            active = utility.checked,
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
