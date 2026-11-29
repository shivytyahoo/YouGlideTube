package io.github.shivytyahoo.glidetube.ui.screens.car

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSearchField
import io.github.shivytyahoo.glidetube.ui.components.shared.VideoThumbnailImage
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.VideoPlayerSurface
import io.github.shivytyahoo.glidetube.utils.formatDuration
import io.github.shivytyahoo.glidetube.utils.formatDurationMillis

@Composable
internal fun CarVideoScreen(
    noticeAcknowledged: Boolean?,
    query: String,
    searchState: CarVideoSearchState,
    currentVideo: Video?,
    playerState: EnhancedPlayerState,
    positionMs: Long,
    durationMs: Long,
    onAcknowledgeNotice: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectVideo: (Video) -> Unit,
    onBackToSearch: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = currentVideo != null) { onBackToSearch() }
    if (noticeAcknowledged == null) {
        Box(modifier = modifier.fillMaxSize())
        return
    }
    if (!noticeAcknowledged) {
        CarVideoNotice(onAcknowledge = onAcknowledgeNotice, modifier = modifier)
        return
    }
    if (currentVideo == null) {
        CarVideoSearch(
            query = query,
            searchState = searchState,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            onSelectVideo = onSelectVideo,
            modifier = modifier,
        )
    } else {
        CarVideoPlayer(
            video = currentVideo,
            playerState = playerState,
            positionMs = positionMs,
            durationMs = durationMs,
            isCarConnected = rememberIsCarConnected(),
            onBackToSearch = onBackToSearch,
            onPlayPause = onPlayPause,
            onSeek = onSeek,
            modifier = modifier,
        )
    }
}

@Composable
private fun CarVideoNotice(
    onAcknowledge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Icon(
            imageVector = Icons.Filled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(64.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.car_video_notice_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.car_video_notice_body),
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(onClick = onAcknowledge) {
            Text(text = stringResource(R.string.car_video_notice_acknowledge))
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CarVideoSearch(
    query: String,
    searchState: CarVideoSearchState,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectVideo: (Video) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(16.dp),
    ) {
        GlideSearchField(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = stringResource(R.string.car_video_search_hint),
            onSearch = onSearch,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(12.dp))
        when (searchState) {
            CarVideoSearchState.Idle -> {
                GlideEmptyState(title = stringResource(R.string.car_video_search_empty))
            }

            CarVideoSearchState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            is CarVideoSearchState.Results -> {
                if (searchState.videos.isEmpty()) {
                    GlideEmptyState(title = stringResource(R.string.car_video_no_results))
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(searchState.videos, key = { it.id }) { video ->
                            CarVideoResultRow(
                                video = video,
                                onClick = { onSelectVideo(video) },
                            )
                        }
                    }
                }
            }

            CarVideoSearchState.Error -> {
                GlideErrorState(
                    error = stringResource(R.string.car_video_search_failed),
                    onRetry = onSearch,
                )
            }
        }
    }
}

@Composable
private fun CarVideoResultRow(
    video: Video,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VideoThumbnailImage(
            videoId = video.id,
            model = video.thumbnailUrl,
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 120.dp, height = 68.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = video.channelName + " • " + formatDuration(video.duration),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CarVideoPlayer(
    video: Video,
    playerState: EnhancedPlayerState,
    positionMs: Long,
    durationMs: Long,
    isCarConnected: Boolean,
    onBackToSearch: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (isCarConnected) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.car_video_notice_banner),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            VideoPlayerSurface(
                video = video,
                resizeMode = 0,
                modifier = Modifier.fillMaxSize(),
            )
            if (playerState.isBuffering) {
                CircularProgressIndicator()
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = video.channelName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (playerState.error != null) {
                Text(
                    text = stringResource(R.string.car_video_playback_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        CarVideoControls(
            isPlaying = playerState.isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            videoId = video.id,
            onPlayPause = onPlayPause,
            onSeek = onSeek,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        TextButton(onClick = onBackToSearch) {
            Icon(
                imageVector = Icons.Filled.ArrowBack,
                contentDescription = null,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(text = stringResource(R.string.car_video_back_to_search))
        }
    }
}

@Composable
private fun CarVideoControls(
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    videoId: String,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sliderPosition by remember(videoId) { mutableStateOf<Float?>(null) }
    val rangeEnd = maxOf(durationMs, 1L).toFloat()
    val displayed = (sliderPosition ?: positionMs.toFloat()).coerceIn(0f, rangeEnd)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPlayPause) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
            )
        }
        Slider(
            value = displayed,
            onValueChange = { sliderPosition = it },
            onValueChangeFinished = {
                sliderPosition?.toLong()?.let(onSeek)
                sliderPosition = null
            },
            valueRange = 0f..rangeEnd,
            enabled = durationMs > 0,
            modifier = Modifier.weight(1f),
        )
        Text(
            text =
                formatDurationMillis(positionMs, padMinutes = true) +
                    " / " + formatDurationMillis(durationMs, padMinutes = true),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}
