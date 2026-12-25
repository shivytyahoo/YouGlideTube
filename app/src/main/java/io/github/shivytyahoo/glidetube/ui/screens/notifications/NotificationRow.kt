package io.github.shivytyahoo.glidetube.ui.screens.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.notification.InboxNotification
import io.github.shivytyahoo.glidetube.ui.components.shared.ChannelAvatarImage
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaThumbnail
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun NotificationRow(
    entry: InboxNotification,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .dpadFocusHighlight(MaterialTheme.shapes.medium)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A video comment shows the video's thumbnail; a post comment has no video,
        // so it shows the actor's avatar instead.
        if (entry.isCommentInteraction && entry.targetVideoId.isNullOrBlank()) {
            ChannelAvatarImage(
                url = entry.actorAvatarUrl,
                contentDescription = entry.actorName,
                modifier = Modifier.size(56.dp),
            )
        } else {
            MediaThumbnail(
                videoId = entry.videoId,
                thumbnailUrl = entry.thumbnailUrl,
                width = 120.dp,
            )
        }
        Column(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = if (entry.isCommentInteraction) entry.message.orEmpty().ifBlank { entry.videoTitle } else entry.videoTitle,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text =
                    stringResource(
                        R.string.notifications_meta,
                        if (entry.isCommentInteraction) entry.actorName.orEmpty() else entry.channelName,
                        dayLabel(entry.receivedAt),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.dpadFocusHighlight()) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.dismiss),
            )
        }
    }
}

/** Today, yesterday, or the calendar date — the group header already carries the recency. */
@Composable
internal fun dayLabel(receivedAt: Long): String {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val date = Instant.ofEpochMilli(receivedAt).atZone(zone).toLocalDate()
    return when {
        date == today -> stringResource(R.string.time_today)
        date == today.minusDays(1) -> stringResource(R.string.time_yesterday)
        else -> DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()).format(date)
    }
}
