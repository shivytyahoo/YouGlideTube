package io.github.shivytyahoo.glidetube.ui.tv.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
import io.github.shivytyahoo.glidetube.player.dlna.DlnaCastManager
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberVideoShareAction
import io.github.shivytyahoo.glidetube.ui.screens.player.state.PlayerSheet
import io.github.shivytyahoo.glidetube.utils.youtubeWatchUrl

/**
 * The TV player's overflow: the phone player's share, copy-link, queue, chapters,
 * segment-submit, background-play and cast actions, which had no way in from the remote.
 * Channel and Subscribe live here too: on a short screen (480dp, 360dp, or 540dp with
 * chapters) the title block drops its channel row, and this panel is the only way in.
 * Rows appear only when they can do something (a queue exists, the video has chapters,
 * segment submitting is on), so nothing here is a dead end.
 */
@Composable
internal fun TvPlayerMorePanel(
    video: Video,
    isLive: Boolean,
    hasChapters: Boolean,
    sbSubmitEnabled: Boolean,
    onOpenSheet: (PlayerSheet) -> Unit,
    onClose: () -> Unit,
    onBackgroundPlay: (() -> Unit)?,
    onOpenChannel: (String) -> Unit = {},
    isSubscribed: Boolean = false,
    onToggleSubscription: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shareVideo = rememberVideoShareAction()
    val queueVideos by EnhancedPlayerManager.getInstance().queueVideos.collectAsStateWithLifecycle()
    val linkCopied = stringResource(R.string.link_copied)
    val linkWithTimeCopied = stringResource(R.string.link_with_timestamp_copied)

    fun copyLink(withTime: Boolean) {
        val positionSeconds =
            if (withTime) {
                EnhancedPlayerManager.getInstance().getCurrentPosition().coerceAtLeast(0L) / 1_000L
            } else {
                null
            }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(video.title, youtubeWatchUrl(video.id, positionSeconds)))
        Toast.makeText(context, if (withTime) linkWithTimeCopied else linkCopied, Toast.LENGTH_SHORT).show()
        onClose()
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.more_options),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        if (video.channelId.isNotBlank()) {
            MorePanelRow(
                icon = Icons.Outlined.AccountCircle,
                label = video.channelName,
                onClick = {
                    onClose()
                    onOpenChannel(video.channelId)
                },
            )
            MorePanelRow(
                icon = Icons.Outlined.Subscriptions,
                label = stringResource(if (isSubscribed) R.string.subscribed else R.string.subscribe),
                onClick = onToggleSubscription,
            )
        }
        MorePanelRow(
            icon = Icons.Outlined.Share,
            label = stringResource(R.string.share),
            onClick = {
                shareVideo(video.id, video.title, false)
                onClose()
            },
        )
        MorePanelRow(
            icon = Icons.Outlined.Link,
            label = stringResource(R.string.player_action_copy_link),
            onClick = { copyLink(withTime = false) },
        )
        if (!isLive) {
            MorePanelRow(
                icon = Icons.Outlined.ContentCopy,
                label = stringResource(R.string.player_action_copy_link_at_time),
                onClick = { copyLink(withTime = true) },
            )
        }
        if (queueVideos.isNotEmpty()) {
            MorePanelRow(
                icon = Icons.AutoMirrored.Outlined.List,
                label = stringResource(R.string.playlist_queue),
                onClick = { onOpenSheet(PlayerSheet.Queue) },
            )
        }
        if (hasChapters) {
            MorePanelRow(
                icon = Icons.Outlined.MenuBook,
                label = stringResource(R.string.chapters),
                onClick = { onOpenSheet(PlayerSheet.Chapters) },
            )
        }
        if (sbSubmitEnabled && !isLive) {
            var sbFocused by remember { mutableStateOf(false) }
            Surface(
                onClick = { onOpenSheet(PlayerSheet.SbSubmit) },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .onFocusChanged { sbFocused = it.isFocused },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = morePanelFocusBorder(sbFocused),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_upload_segment),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.sb_submit_dialog_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
        if (onBackgroundPlay != null) {
            MorePanelRow(
                icon = Icons.Outlined.PictureInPictureAlt,
                label = stringResource(R.string.player_action_background),
                onClick = onBackgroundPlay,
            )
        }
        MorePanelRow(
            icon = Icons.Outlined.Cast,
            label = stringResource(R.string.cast_to_tv),
            onClick = {
                DlnaCastManager.startDiscovery(context)
                onOpenSheet(PlayerSheet.Dlna)
            },
        )
    }
}

/**
 * The focused row's ring. It rides the Surface's own border, drawn over its fill:
 * a highlight modifier outside the Surface paints under that fill and stays invisible.
 */
@Composable
private fun morePanelFocusBorder(focused: Boolean): BorderStroke? =
    if (focused && LocalDpadNavigation.current) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface)
    } else {
        null
    }

/** One overflow action: icon and label on a focusable panel row. */
@Composable
private fun MorePanelRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = morePanelFocusBorder(focused),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Text(text = label, style = MaterialTheme.typography.titleMedium)
        }
    }
}
