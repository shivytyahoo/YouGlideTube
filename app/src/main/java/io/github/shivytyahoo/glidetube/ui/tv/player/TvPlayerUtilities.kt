package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.shared.connectedButtonShapes
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContent

private val UtilityButtonHeight = 56.dp
private val UtilityIconSize = 24.dp

/**
 * The panels as one connected group of tonal M3E toggle buttons; captions stay checked while they show.
 * The buttons share the space left by the transport, so the group can never run past the screen
 * edge however many panels there are, and the focused button's name is one line under the whole
 * group: a name under its own button widened that button's column, which pushed the last button
 * off the right edge and made it vanish the moment the remote reached it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TvPlayerUtilities(
    isLive: Boolean,
    subtitlesAvailable: Boolean,
    subtitlesOn: Boolean,
    actions: TvPlayerUtilityActions,
    modifier: Modifier = Modifier,
    /** The Like button's count, as the phone's like pill shows it; null hides the count. */
    likeCountText: String? = null,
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
        buildList {
            add(
                TvPlayerUtility(
                    Icons.Outlined.ThumbUp,
                    stringResource(R.string.like),
                    actions.onLike,
                    actions.isLiked,
                    likeCountText,
                ),
            )
            add(TvPlayerUtility(Icons.Outlined.ThumbDown, stringResource(R.string.dislike), actions.onDislike, actions.isDisliked))
            if (subtitlesAvailable) {
                add(
                    TvPlayerUtility(
                        Icons.Outlined.ClosedCaption,
                        stringResource(R.string.filter_subtitles),
                        actions.onCaptions,
                        subtitlesOn,
                    ),
                )
            }
            add(TvPlayerUtility(Icons.AutoMirrored.Outlined.PlaylistAdd, stringResource(R.string.save), actions.onSave))
            if (!isLive) {
                add(TvPlayerUtility(Icons.Outlined.Download, stringResource(R.string.download), actions.onDownload))
            }
            if (isLive) {
                add(TvPlayerUtility(Icons.Outlined.Forum, stringResource(R.string.live_chat), actions.onLiveChat))
            } else {
                add(TvPlayerUtility(Icons.AutoMirrored.Outlined.Comment, stringResource(R.string.comments), actions.onComments))
            }
            add(TvPlayerUtility(Icons.Outlined.Info, stringResource(R.string.description), actions.onInfo))
            add(TvPlayerUtility(Icons.Outlined.Settings, stringResource(R.string.player_settings), actions.onSettings))
            // The resize control the phone player's top bar carries, with its icon and
            // label for the mode it is in now; each press cycles Fit -> Zoom to fill -> 2x.
            add(
                TvPlayerUtility(
                    icon =
                        when (actions.resizeMode) {
                            0 -> Icons.Rounded.AspectRatio
                            1 -> Icons.Rounded.Crop
                            else -> Icons.Rounded.ZoomIn
                        },
                    label = stringResource(R.string.resize_to, resizeModes[actions.resizeMode]),
                    onClick = actions.onResize,
                ),
            )
        }
    var focusedLabel by remember { mutableStateOf<String?>(null) }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            utilities.forEachIndexed { index, utility ->
                TvPlayerUtilityButton(
                    utility = utility,
                    shapes = connectedButtonShapes(index, utilities.size),
                    modifier = Modifier.weight(1f),
                    onFocusChanged = { label, focused -> focusedLabel = nextFocusedUtilityLabel(focusedLabel, label, focused) },
                )
            }
        }
        Text(
            text = focusedLabel.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = PlayerScrimContent,
            textAlign = TextAlign.Center,
            maxLines = 1,
            minLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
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

/** One button of the group, icon only; the group names the focused one on its shared line below. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TvPlayerUtilityButton(
    utility: TvPlayerUtility,
    shapes: ToggleButtonShapes,
    modifier: Modifier = Modifier,
    onFocusChanged: (String, Boolean) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val label = utility.label
    ToggleButton(
        checked = utility.checked,
        onCheckedChange = { utility.onClick() },
        shapes = shapes,
        colors = FilledTonalToggleButtonDefaults.filledTonalToggleButtonColors(),
        contentPadding = PaddingValues(0.dp),
        interactionSource = interactionSource,
        modifier =
            modifier
                .height(UtilityButtonHeight)
                .onFocusChanged { onFocusChanged(label, it.isFocused) },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = utility.icon, contentDescription = label, modifier = Modifier.size(UtilityIconSize))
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
}
