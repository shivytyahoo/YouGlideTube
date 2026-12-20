package io.github.shivytyahoo.glidetube.ui.screens.notifications

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.notification.InboxNotification
import io.github.shivytyahoo.glidetube.ui.components.layout.topbar.GlideTopBar
import io.github.shivytyahoo.glidetube.ui.components.layout.topbar.GlideTopBarMenuItem
import io.github.shivytyahoo.glidetube.ui.components.layout.topbar.GlideTopBarOverflow
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideAlertDialog
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlidePullToRefreshBox
import kotlinx.coroutines.launch

private const val SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000

@Composable
internal fun NotificationsScreen(
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onCommentVideoClick: (videoId: String, commentId: String?) -> Unit = { videoId, _ -> onVideoClick(videoId) },
    onOpenPostComments: (channelId: String, postId: String, commentId: String?) -> Unit = { _, _, _ -> },
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val removedMessage = stringResource(R.string.notifications_removed)
    val openFailedMessage = stringResource(R.string.notifications_open_failed)
    var showClearDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshIfStale() }

    fun onEntryClick(entry: InboxNotification) {
        val targetVideoId = entry.targetVideoId
        val targetPostId = entry.targetPostId
        when {
            entry.isCommentInteraction && !targetVideoId.isNullOrBlank() -> {
                viewModel.markRead(entry.stableId)
                onCommentVideoClick(targetVideoId, entry.targetCommentId)
            }

            entry.isCommentInteraction && !targetPostId.isNullOrBlank() -> {
                scope.launch {
                    val channelId = viewModel.resolvePostChannel(entry)
                    if (channelId != null) {
                        viewModel.markRead(entry.stableId)
                        onOpenPostComments(channelId, targetPostId, entry.targetCommentId)
                    } else {
                        snackbarHostState.showSnackbar(openFailedMessage)
                    }
                }
            }

            entry.videoId.isNotBlank() -> {
                viewModel.markRead(entry.stableId)
                onVideoClick(entry.videoId)
            }

            else -> {
                scope.launch { snackbarHostState.showSnackbar(openFailedMessage) }
            }
        }
    }

    fun onEntryDismiss(entry: InboxNotification) {
        viewModel.dismiss(entry)
        scope.launch { snackbarHostState.showSnackbar(removedMessage) }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            GlideTopBar(
                title = stringResource(R.string.notifications),
                onBack = onBack,
                actions = {
                    GlideTopBarOverflow(
                        items =
                            listOf(
                                GlideTopBarMenuItem(
                                    label = stringResource(R.string.action_refresh),
                                    onClick = { viewModel.refresh() },
                                ),
                                GlideTopBarMenuItem(
                                    label = stringResource(R.string.notifications_mark_all_read),
                                    enabled = entries.any { !it.read },
                                    onClick = { viewModel.markAllRead() },
                                ),
                                GlideTopBarMenuItem(
                                    label = stringResource(R.string.clear_all_notifications),
                                    enabled = entries.isNotEmpty(),
                                    onClick = { showClearDialog = true },
                                ),
                                GlideTopBarMenuItem(
                                    label = stringResource(R.string.notifications_open_settings),
                                    onClick = onOpenSettings,
                                ),
                            ),
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent,
    ) { padding ->
        GlidePullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            if (entries.isEmpty()) {
                GlideEmptyState(
                    title = stringResource(R.string.peace_and_quiet),
                    subtitle = stringResource(R.string.notifications_empty_body),
                    icon = Icons.Outlined.Notifications,
                )
            } else {
                val now = System.currentTimeMillis()
                val unread = entries.filter { !it.read }
                val recent = entries.filter { it.read && it.receivedAt > now - SEVEN_DAYS_MS }
                val earlier = entries.filter { it.read && it.receivedAt <= now - SEVEN_DAYS_MS }
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (unread.isNotEmpty()) {
                        item { NotificationGroupHeader(stringResource(R.string.notifications_group_new)) }
                        items(unread, key = { it.stableId }) { entry ->
                            NotificationRow(
                                entry = entry,
                                onClick = { onEntryClick(entry) },
                                onDismiss = { onEntryDismiss(entry) },
                            )
                        }
                    }
                    if (recent.isNotEmpty()) {
                        item { NotificationGroupHeader(stringResource(R.string.notifications_group_last_week)) }
                        items(recent, key = { it.stableId }) { entry ->
                            NotificationRow(
                                entry = entry,
                                onClick = { onEntryClick(entry) },
                                onDismiss = { onEntryDismiss(entry) },
                            )
                        }
                    }
                    if (earlier.isNotEmpty()) {
                        item { NotificationGroupHeader(stringResource(R.string.time_earlier)) }
                        items(earlier, key = { it.stableId }) { entry ->
                            NotificationRow(
                                entry = entry,
                                onClick = { onEntryClick(entry) },
                                onDismiss = { onEntryDismiss(entry) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        GlideAlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.notifications_clear_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.notifications_clear_body,
                        entries.size,
                        entries.size,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearAll()
                        showClearDialog = false
                    },
                ) {
                    Text(stringResource(R.string.notifications_clear_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun NotificationGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
    )
}
