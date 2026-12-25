package io.github.shivytyahoo.glidetube.ui.screens.player.dialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Comment
import io.github.shivytyahoo.glidetube.data.model.LiveChatMessage
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.model.toVideo
import io.github.shivytyahoo.glidetube.data.model.uploadDateMillis
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
import io.github.shivytyahoo.glidetube.player.state.SubtitleOption
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.LocalMediaNavigator
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideDescriptionBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideMessageComposer
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaSleepTimerSheet
import io.github.shivytyahoo.glidetube.ui.components.shared.commentTimestampToMs
import io.github.shivytyahoo.glidetube.ui.components.shared.defaultSheetExpandedHeight
import io.github.shivytyahoo.glidetube.ui.components.shared.quickactions.QuickActionUndo
import io.github.shivytyahoo.glidetube.ui.components.shared.quickactions.sharedQuickActionsViewModel
import io.github.shivytyahoo.glidetube.ui.components.shared.rememberDateDisplaySettings
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.sheet.GlideChaptersBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.sheet.GlidePlaylistQueueBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.sheet.GlideTranscriptBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.sheet.LiveChatList
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.sheet.PlayerCommentsPanel
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.sheet.TranscriptChapter
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.state.PlayerCommentsUiState
import io.github.shivytyahoo.glidetube.ui.screens.player.state.PlayerScreenState
import io.github.shivytyahoo.glidetube.ui.screens.player.state.PlayerSheet
import io.github.shivytyahoo.glidetube.ui.screens.player.state.VideoPlayerUiState
import io.github.shivytyahoo.glidetube.ui.screens.player.state.selectCommentSort
import io.github.shivytyahoo.glidetube.ui.screens.player.state.visibleComments
import io.github.shivytyahoo.glidetube.utils.DateContext
import org.schabi.newpipe.extractor.stream.StreamSegment

/**
 * The surfaces the portrait bottom-sheet slot, the landscape fullscreen side panel and the tablet
 * detail column all raise. Each is wired once here; `asSidePanel` picks the drawer geometry (no
 * vertical dismiss, fills the drawer) over the bottom-sheet geometry.
 */
@Composable
internal fun PlayerChaptersSheetHost(
    screenState: PlayerScreenState,
    chapters: List<StreamSegment>,
    thumbnailUrl: String,
    asSidePanel: Boolean,
    expandedHeight: Dp?,
    onDismiss: () -> Unit,
    collapsedHeight: Dp = 0.dp,
    onSheetProgressChange: (Float) -> Unit = {},
) {
    val chaptersPositionMs by remember {
        derivedStateOf { (screenState.currentPosition / 1_000L) * 1_000L }
    }
    GlideChaptersBottomSheet(
        chapters = chapters,
        currentPosition = chaptersPositionMs,
        durationMs = screenState.duration,
        onChapterClick = { newPosition ->
            EnhancedPlayerManager.getInstance().seekTo(newPosition)
        },
        onDismiss = onDismiss,
        thumbnailUrl = thumbnailUrl,
        expandedHeight = expandedHeight,
        collapsedHeight = collapsedHeight,
        enableVerticalDismiss = !asSidePanel,
        onSheetProgressChange = onSheetProgressChange,
        modifier = if (asSidePanel) Modifier.fillMaxSize() else Modifier,
    )
}

@Composable
internal fun PlayerQueueSheetHost(
    asSidePanel: Boolean,
    expandedHeight: Dp?,
    onDismiss: () -> Unit,
    collapsedHeight: Dp = 0.dp,
    onSheetProgressChange: (Float) -> Unit = {},
    loadStreamsInPlayer: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
) {
    val manager = EnhancedPlayerManager.getInstance()
    val queueVideos by manager.queueVideos.collectAsStateWithLifecycle(initialValue = emptyList())
    val currentQueueIndex by manager.currentQueueIndexState.collectAsStateWithLifecycle(initialValue = -1)
    val playerState by manager.playerState.collectAsStateWithLifecycle()
    val quickActions = sharedQuickActionsViewModel()
    val removedFromQueue = stringResource(R.string.removed_from_queue)

    GlidePlaylistQueueBottomSheet(
        queueVideos = queueVideos,
        currentQueueIndex = currentQueueIndex,
        playlistTitle = playerState.queueTitle,
        isLooping = playerState.isQueueLooping,
        isShuffled = playerState.isQueueShuffled,
        onLoopToggle = manager::toggleQueueLoop,
        onShuffleToggle = manager::toggleQueueShuffle,
        onPlayVideoAtIndex = { index -> manager.playVideoAtIndex(index, loadStreamsInPlayer = loadStreamsInPlayer) },
        onRemoveVideoAtIndex = { index ->
            manager.removeVideoAtIndex(index)?.let { removed ->
                quickActions.announce(removedFromQueue, QuickActionUndo.QueueRemoval(removed))
            }
        },
        onMoveVideoAtIndex = manager::moveVideoAtIndex,
        onDismiss = onDismiss,
        expandedHeight = expandedHeight,
        collapsedHeight = collapsedHeight,
        enableVerticalDismiss = !asSidePanel,
        onSheetProgressChange = onSheetProgressChange,
        modifier = if (asSidePanel) Modifier.fillMaxSize() else Modifier,
        footer = footer,
    )
}

@Composable
internal fun PlayerDescriptionSheetHost(
    video: Video,
    uiState: VideoPlayerUiState,
    viewModel: VideoPlayerViewModel,
    asSidePanel: Boolean,
    expandedHeight: Dp?,
    onDismiss: () -> Unit,
    onChaptersClick: (() -> Unit)? = null,
    onTranscriptClick: (() -> Unit)? = null,
    onChannelClick: ((String) -> Unit)? = null,
    hasTranscriptTrack: Boolean = false,
    collapsedHeight: Dp = 0.dp,
    onSheetProgressChange: (Float) -> Unit = {},
) {
    val descriptionPage by viewModel.descriptionState.collectAsStateWithLifecycle()
    val navigator = LocalMediaNavigator.current
    LaunchedEffect(video.id) {
        viewModel.loadDescription(video.id)
    }
    GlideDescriptionBottomSheet(
        video = video,
        descriptionPage = descriptionPage,
        tags = (listOfNotNull(video.category) + video.tags).distinct(),
        chapterCount = uiState.chapters.size,
        onChaptersClick = onChaptersClick,
        onTranscriptClick = onTranscriptClick?.takeIf { hasTranscriptTrack },
        onChannelClick = onChannelClick,
        onHashtagClick = navigator::openSearch,
        onTagClick = navigator::openSearch,
        artworkUrl = video.thumbnailUrl,
        onSeekMs = { EnhancedPlayerManager.getInstance().seekTo(it) },
        expandedHeight = expandedHeight,
        collapsedHeight = collapsedHeight,
        enableVerticalDismiss = !asSidePanel,
        onSheetProgressChange = onSheetProgressChange,
        onDismiss = onDismiss,
        modifier = if (asSidePanel) Modifier.fillMaxSize() else Modifier,
    )
}

@Composable
internal fun PlayerTranscriptSheetHost(
    viewModel: VideoPlayerViewModel,
    screenState: PlayerScreenState,
    trackUrl: String?,
    tracks: List<SubtitleOption>,
    chapters: List<StreamSegment>,
    artworkUrl: String?,
    asSidePanel: Boolean,
    expandedHeight: Dp?,
    onDismiss: () -> Unit,
    collapsedHeight: Dp = 0.dp,
    onSheetProgressChange: (Float) -> Unit = {},
) {
    val transcript by viewModel.transcriptState.collectAsStateWithLifecycle()
    LaunchedEffect(trackUrl) {
        viewModel.loadTranscript(trackUrl)
    }
    val transcriptChapters =
        remember(chapters) {
            chapters.map { chapter ->
                TranscriptChapter(startMs = chapter.startTimeSeconds.toLong() * 1000L, title = chapter.title)
            }
        }
    GlideTranscriptBottomSheet(
        cues = transcript.cues,
        isLoading = transcript.isLoading,
        currentPositionMs = { screenState.currentPosition },
        artworkUrl = artworkUrl,
        onSeekMs = { EnhancedPlayerManager.getInstance().seekTo(it) },
        onDismiss = onDismiss,
        chapters = transcriptChapters,
        tracks = tracks,
        selectedTrackUrl = trackUrl,
        onTrackSelected = { screenState.selectedTranscriptUrl = it },
        expandedHeight = expandedHeight,
        collapsedHeight = collapsedHeight,
        enableVerticalDismiss = !asSidePanel,
        onSheetProgressChange = onSheetProgressChange,
        modifier = if (asSidePanel) Modifier.fillMaxSize() else Modifier,
    )
}

@Composable
internal fun PlayerSleepTimerSheetHost(
    asSidePanel: Boolean,
    expandedHeight: Dp?,
    onDismiss: () -> Unit,
    collapsedHeight: Dp = 0.dp,
    onSheetProgressChange: (Float) -> Unit = {},
) {
    MediaSleepTimerSheet(
        onDismiss = onDismiss,
        expandedHeight = expandedHeight ?: defaultSheetExpandedHeight(),
        collapsedHeight = collapsedHeight,
        enableVerticalDismiss = !asSidePanel,
        asBottomSheet = !asSidePanel,
        onSheetProgressChange = onSheetProgressChange,
        modifier = if (asSidePanel) Modifier.fillMaxSize() else Modifier,
    )
}

@Composable
internal fun PlayerCommentsPanelHost(
    videoId: String,
    screenState: PlayerScreenState,
    viewModel: VideoPlayerViewModel,
    commentsUiState: PlayerCommentsUiState,
    artworkUrl: String?,
    onNavigateToChannel: (String) -> Unit,
    onClose: () -> Unit,
    onRequireSignIn: (() -> Unit)? = null,
    onReplyWithKeyboard: ((Comment) -> Unit)? = null,
    onEditWithKeyboard: ((Comment) -> Unit)? = null,
    showInlineComposer: Boolean = true,
    modifier: Modifier = Modifier,
) {
    PlayerCommentsPanel(
        comments = commentsUiState.visibleComments(screenState),
        isLoading = commentsUiState.isLoading,
        isLoadingMore = commentsUiState.isLoadingMore,
        hasMore = commentsUiState.hasMore,
        selectedFilter = screenState.commentSortFilter,
        totalText = commentsUiState.totalText,
        artworkUrl = artworkUrl,
        timedOnly = screenState.commentsTimedOnly,
        onTimedChange = { screenState.commentsTimedOnly = it },
        onFilterChanged = { filter ->
            commentsUiState.selectCommentSort(filter, videoId, screenState, viewModel)
        },
        onSeekMs = { EnhancedPlayerManager.getInstance().seekTo(it) },
        onLoadReplies = { viewModel.loadCommentReplies(it) },
        onLoadMoreReplies = { viewModel.loadMoreCommentReplies(it) },
        onAuthorClick = { authorChannelRef ->
            onClose()
            onNavigateToChannel(authorChannelRef)
        },
        onLoadMore = { viewModel.loadMoreComments(videoId) },
        onClose = onClose,
        canPostComment = commentsUiState.canPostComment,
        onPostComment = { text, onResult -> viewModel.postComment(text, onResult) },
        onToggleLike = { viewModel.toggleCommentLike(it) },
        onToggleDislike = { viewModel.toggleCommentDislike(it) },
        onPostReply = { comment, text, onResult -> viewModel.postCommentReply(comment, text, onResult) },
        onEditComment = { comment, text, onResult -> viewModel.editComment(comment, text, onResult) },
        onDeleteComment = { comment, onResult -> viewModel.deleteComment(comment, onResult) },
        onRequireSignIn = onRequireSignIn,
        onVoteUnavailable = onRequireSignIn,
        commentPostingUnavailable = YouTube.isSignedIn(),
        onReplyWithKeyboard = onReplyWithKeyboard,
        onEditWithKeyboard = onEditWithKeyboard,
        showInlineComposer = showInlineComposer,
        highlightCommentId = (screenState.activeSheet as? PlayerSheet.Comments)?.targetCommentId,
        modifier = modifier,
    )
}

@Composable
internal fun PlayerLiveChatColumn(
    messages: List<LiveChatMessage>,
    isLoading: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    canSend: Boolean = false,
    onSendMessage: ((String, (Boolean) -> Unit) -> Unit)? = null,
    onDeleteMessage: ((LiveChatMessage, (Boolean) -> Unit) -> Unit)? = null,
    /** False where the caller types on its own keyboard (TV), so no dead field shows. */
    showInlineComposer: Boolean = true,
) {
    Column(modifier.fillMaxHeight()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.live_chat),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
        LiveChatList(
            messages = messages,
            isLoading = isLoading,
            modifier = Modifier.fillMaxWidth().weight(1f),
            onDeleteMessage = onDeleteMessage,
        )
        if (showInlineComposer && canSend && onSendMessage != null) {
            GlideMessageComposer(
                placeholderRes = R.string.live_chat_message_placeholder,
                failureRes = R.string.live_chat_send_failed,
                sendDescriptionRes = R.string.send_live_chat_message,
                onPost = onSendMessage,
            )
        }
    }
}
