package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Comment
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Comment
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift
import io.github.shivytyahoo.glidetube.ui.components.shared.formatAuthorName
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.dialogs.PlayerCommentsPanelHost
import io.github.shivytyahoo.glidetube.ui.screens.player.state.PlayerCommentsUiState
import io.github.shivytyahoo.glidetube.ui.screens.player.state.PlayerScreenState

/**
 * The TV comments panel: the shared comments list, with a "Write a comment" action above
 * it that opens the TV composer directly. Reaching the list's own composer at the bottom
 * means stepping through every comment row first, and the system keyboard never rises for
 * it — so the composer lives behind one first-focusable button instead, typed on the app's
 * own letter keyboard, and the list's duplicate inline field stays hidden. Reply and edit
 * open that same keyboard. Cancelling returns to the list.
 */
@Composable
internal fun TvCommentsPanel(
    video: Video,
    screenState: PlayerScreenState,
    viewModel: VideoPlayerViewModel,
    commentsUiState: PlayerCommentsUiState,
    onNavigateToChannel: (String) -> Unit,
    onClose: () -> Unit,
    onRequireSignIn: (() -> Unit)? = null,
) {
    var composing by remember(video.id) { mutableStateOf(false) }
    var replyTarget by remember(video.id) { mutableStateOf<Comment?>(null) }
    var editTarget by remember(video.id) { mutableStateOf<Comment?>(null) }
    val editing = composing || replyTarget != null || editTarget != null
    BackHandler(enabled = editing) {
        composing = false
        replyTarget = null
        editTarget = null
    }
    Column(Modifier.fillMaxSize()) {
        when {
            composing -> {
                TvCommentComposer(
                    onPost = { text, onResult -> viewModel.postComment(text, onResult) },
                    onCancel = { composing = false },
                    onPosted = { composing = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            replyTarget != null -> {
                val target = replyTarget
                TvCommentComposer(
                    onPost = { text, onResult ->
                        target?.let { viewModel.postCommentReply(it, text, onResult) } ?: onResult(false)
                    },
                    onCancel = { replyTarget = null },
                    onPosted = { replyTarget = null },
                    submitLabel = stringResource(R.string.reply),
                    titleText = stringResource(R.string.reply),
                    initialText = target?.let { "${formatAuthorName(it.author)} " }.orEmpty(),
                    placeholderText = stringResource(R.string.add_reply_placeholder),
                    modifier = Modifier.fillMaxSize(),
                )
            }

            editTarget != null -> {
                val target = editTarget
                TvCommentComposer(
                    onPost = { text, onResult ->
                        target?.let { viewModel.editComment(it, text, onResult) } ?: onResult(false)
                    },
                    onCancel = { editTarget = null },
                    onPosted = { editTarget = null },
                    submitLabel = stringResource(R.string.save),
                    titleText = stringResource(R.string.comment_edit),
                    initialText = target?.editPrefill ?: target?.text.orEmpty(),
                    placeholderText = stringResource(R.string.comment_edit_placeholder),
                    failureText = stringResource(R.string.comment_update_failed),
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                if (commentsUiState.canPostComment) {
                    val interactionSource = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { composing = true },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                                .focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        interactionSource = interactionSource,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Comment, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.write_a_comment),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    PlayerCommentsPanelHost(
                        videoId = video.id,
                        screenState = screenState,
                        viewModel = viewModel,
                        commentsUiState = commentsUiState,
                        artworkUrl = video.thumbnailUrl,
                        onNavigateToChannel = onNavigateToChannel,
                        onClose = onClose,
                        onRequireSignIn = onRequireSignIn,
                        onReplyWithKeyboard = { replyTarget = it },
                        onEditWithKeyboard = { editTarget = it },
                        showInlineComposer = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
