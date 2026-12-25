package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import io.github.shivytyahoo.glidetube.ui.components.shared.CommentSortChips
import io.github.shivytyahoo.glidetube.ui.components.shared.CommentSortFilter
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideCommentsList
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift
import io.github.shivytyahoo.glidetube.ui.components.shared.formatAuthorName
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSignInDialog

/**
 * The TV Shorts comments panel: the shared comments list inside the TV side panel,
 * with the TV composer instead of the phone sheet's text fields. The top-level composer
 * lives behind one first-focusable button and every reply opens the letter keyboard,
 * because the system keyboard never rises for a remote-focused field on this TV.
 * A signed-out viewer gets the TV sign-in prompt instead of a silent no-op.
 */
@Composable
internal fun ShortsTvCommentsPanel(
    comments: List<Comment>,
    isLoading: Boolean,
    selectedFilter: CommentSortFilter,
    totalText: String?,
    timedOnly: Boolean,
    onTimedChange: ((Boolean) -> Unit)?,
    onFilterChanged: (CommentSortFilter) -> Unit,
    onLoadReplies: (Comment) -> Unit,
    onLoadMoreReplies: (Comment) -> Unit,
    canPostComment: Boolean,
    /** Signed in but no composer token: say commenting is unavailable, not "sign in". */
    isSignedIn: Boolean = false,
    highlightCommentId: String? = null,
    onPostComment: (String, (Boolean) -> Unit) -> Unit,
    onToggleLike: (Comment) -> Unit,
    onToggleDislike: (Comment) -> Unit,
    onPostReply: (Comment, String, (Boolean) -> Unit) -> Unit,
    onEditComment: (Comment, String, (Boolean) -> Unit) -> Unit,
    onDeleteComment: (Comment, (Boolean) -> Unit) -> Unit,
    onAuthorClick: (String) -> Unit,
    onClose: () -> Unit,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    hasMore: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var composing by remember { mutableStateOf(false) }
    var replyTarget by remember { mutableStateOf<Comment?>(null) }
    var editTarget by remember { mutableStateOf<Comment?>(null) }
    var showSignIn by remember { mutableStateOf(false) }
    var showVoteUnavailable by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val composerInteractionSource = remember { MutableInteractionSource() }
    BackHandler(enabled = composing || replyTarget != null || editTarget != null) {
        composing = false
        replyTarget = null
        editTarget = null
    }
    BackHandler(enabled = !composing && replyTarget == null && editTarget == null) { onClose() }
    Column(modifier.fillMaxSize()) {
        when {
            composing -> {
                TvCommentComposer(
                    onPost = onPostComment,
                    onCancel = { composing = false },
                    onPosted = { composing = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            replyTarget != null -> {
                val target = replyTarget
                TvCommentComposer(
                    onPost = { text, onResult ->
                        target?.let { onPostReply(it, text, onResult) } ?: onResult(false)
                    },
                    onCancel = { replyTarget = null },
                    onPosted = { replyTarget = null },
                    submitLabel = stringResource(R.string.reply),
                    titleText = stringResource(R.string.reply),
                    // A reply answers its author; the mention is what nests it
                    // in the flat thread, as on the phone composer.
                    initialText = target?.let { "${formatAuthorName(it.author)} " }.orEmpty(),
                    placeholderText = stringResource(R.string.add_reply_placeholder),
                    modifier = Modifier.fillMaxSize(),
                )
            }

            editTarget != null -> {
                val target = editTarget
                TvCommentComposer(
                    onPost = { text, onResult ->
                        target?.let { onEditComment(it, text, onResult) } ?: onResult(false)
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
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.comments),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!totalText.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = totalText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onClose, modifier = Modifier.dpadFocusHighlight()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close),
                        )
                    }
                }
                CommentSortChips(
                    selected = selectedFilter,
                    onSelect = onFilterChanged,
                    timedOnly = timedOnly,
                    onTimedChange = onTimedChange,
                    modifier = Modifier.padding(start = 16.dp, bottom = 6.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                if (canPostComment) {
                    val interactionSource = composerInteractionSource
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
                } else if (isSignedIn) {
                    if (!isLoading) {
                        Text(
                            text = stringResource(R.string.comment_posting_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    }
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                    Button(
                        onClick = { showSignIn = true },
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) {
                        Text(text = stringResource(R.string.sign_in_to_comment))
                    }
                }
                if (showVoteUnavailable) {
                    Text(
                        text = stringResource(R.string.comment_posting_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                GlideCommentsList(
                    comments = comments,
                    isLoading = isLoading,
                    listState = listState,
                    selectedFilter = selectedFilter,
                    onSeekMs = {},
                    onLoadReplies = onLoadReplies,
                    onLoadMoreReplies = onLoadMoreReplies,
                    highlightCommentId = highlightCommentId,
                    onAuthorClick = onAuthorClick,
                    onAvatarClick = onAuthorClick,
                    onToggleLike = onToggleLike,
                    onToggleDislike = onToggleDislike,
                    onPostReply = onPostReply,
                    onEditComment = onEditComment,
                    onDeleteComment = onDeleteComment,
                    onReplyWithKeyboard = { replyTarget = it },
                    onEditWithKeyboard = { editTarget = it },
                    onVoteUnavailable = {
                        if (isSignedIn) showVoteUnavailable = true else showSignIn = true
                    },
                    isLoadingMore = isLoadingMore,
                    onLoadMore = onLoadMore,
                    hasMore = hasMore,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
    if (showSignIn) {
        TvSignInDialog(onDismiss = { showSignIn = false })
    }
}
