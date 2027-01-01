package io.github.shivytyahoo.glidetube.ui.tv.player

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.player.dlna.DlnaCastManager
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.DlnaDevicePickerContent
import io.github.shivytyahoo.glidetube.ui.screens.player.state.VideoPlayerUiState

/**
 * The cast picker in the TV side panel. Discovery starts from the More panel (or the
 * settings Cast row) and always stops when this panel leaves composition without a cast
 * running, so the discovery sockets and stream proxy never leak behind a closed panel.
 * Back closes through the player's panel handling, like every other sheet.
 */
@Composable
internal fun TvDlnaPanel(
    video: Video,
    uiState: VideoPlayerUiState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val devices by DlnaCastManager.devices.collectAsStateWithLifecycle()
    val isDiscovering by DlnaCastManager.isDiscovering.collectAsStateWithLifecycle()
    val currentDevice by DlnaCastManager.currentDevice.collectAsStateWithLifecycle()
    val isCasting = currentDevice != null

    DisposableEffect(Unit) {
        onDispose {
            if (!DlnaCastManager.isCasting) DlnaCastManager.stopDiscovery()
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.cast_to_tv),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.dpadFocusHighlight(CircleShape),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
            }
        }
        Spacer(Modifier.padding(vertical = 6.dp))
        DlnaDevicePickerContent(
            devices = devices,
            isDiscovering = isDiscovering,
            isCasting = isCasting,
            videoTitle = video.title,
            onDeviceSelected = { device ->
                // The real playing formats, not the player's media URI: that URI is the
                // lowest video-only rung and cast silently. DLNA gets AVC variants plus
                // AAC audio as HLS, or the muxed live HLS URL as the only fallback.
                DlnaCastManager.castFormats(
                    device = device,
                    title = video.title,
                    videoFormats = uiState.innerTubeVideoFormats,
                    audioFormats = uiState.innerTubeAudioFormats,
                    hlsUrl = uiState.hlsUrl,
                    durationSeconds = video.duration.toLong(),
                )
            },
        )
        if (isCasting) {
            Surface(
                onClick = {
                    DlnaCastManager.disconnect()
                    onClose()
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .dpadFocusHighlight(RoundedCornerShape(10.dp)),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.dlna_stop_casting),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}
