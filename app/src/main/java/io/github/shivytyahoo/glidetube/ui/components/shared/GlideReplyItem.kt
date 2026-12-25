package io.github.shivytyahoo.glidetube.ui.components.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Comment
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.LocalMediaNavigator
import io.github.shivytyahoo.glidetube.utils.formatLikeCount
import io.github.shivytyahoo.glidetube.utils.formatRichText

@Composable
fun GlideReplyItem(
    reply: Comment,
    onSeekMs: (Long) -> Unit,
    onAuthorClick: (String) -> Unit = {},
    onAvatarClick: (String) -> Unit = {},
    onToggleLike: (Comment) -> Unit = {},
    onToggleDislike: (Comment) -> Unit = {},
    onPostReply: (Comment, String, (Boolean) -> Unit) -> Unit = { _, _, _ -> },
    onEditComment: (Comment, String, (Boolean) -> Unit) -> Unit = { _, _, _ -> },
    onDeleteComment: (Comment, (Boolean) -> Unit) -> Unit = { _, _ -> },
    tint: MediaArtworkTint? = null,
    onReplyWithKeyboard: ((Comment) -> Unit)? = null,
    onEditWithKeyboard: ((Comment) -> Unit)? = null,
    onVoteUnavailable: (() -> Unit)? = null,
) {
    val uriHandler = LocalUriHandler.current
    val navigator = LocalMediaNavigator.current
    val accent = tint?.accent ?: MaterialTheme.colorScheme.primary
    val chipColor = tint?.container ?: MaterialTheme.colorScheme.surfaceContainerHighest
    val replyText = rememberCommentText(reply, accent)
    var replyTextLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var showFullSizeImage by remember { mutableStateOf(false) }
    var showReplyComposer by remember { mutableStateOf(false) }
    var showEditComposer by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val dpadNavigation = LocalDpadNavigation.current

    if (showFullSizeImage) {
        FullSizeImageDialog(
            imageUrl = toHighQualityAvatarUrl(reply.authorThumbnail),
            onDismiss = { showFullSizeImage = false },
        )
    }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
    ) {
        ChannelAvatarImage(
            url = reply.authorThumbnail,
            contentDescription = null,
            modifier =
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .dpadFocusHighlight(CircleShape)
                    .clickable {
                        onAvatarClick(commentAuthorChannelRef(reply))
                        if (!dpadNavigation) showFullSizeImage = true
                    },
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            // Header: Author + Time
            CommentAuthorRow(
                comment = reply,
                onAuthorClick = onAuthorClick,
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Reply Body
            SelectionContainer {
                BasicText(
                    text = replyText.annotated,
                    inlineContent = replyText.inlineContent,
                    style =
                        MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 16.sp,
                        ),
                    onTextLayout = { replyTextLayoutResult = it },
                    modifier =
                        Modifier
                            .richTextHighlights(
                                text = replyText.annotated,
                                layoutResult = { replyTextLayoutResult },
                                color = chipColor,
                            ).pointerInput(replyText.annotated) {
                                detectTapGestures(
                                    onTap = { tapOffset ->
                                        val result = replyTextLayoutResult ?: return@detectTapGestures
                                        replyText.handleTap(
                                            offset = result.getOffsetForPosition(tapOffset),
                                            onSeekMs = onSeekMs,
                                            onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                                            onAuthorClick = onAuthorClick,
                                            onHashtagClick = navigator::openSearch,
                                        )
                                    },
                                )
                            },
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Action Bar (Minimal for replies)
            CommentEngagementRow(
                comment = reply,
                onToggleLike = { onToggleLike(reply) },
                onToggleDislike = { onToggleDislike(reply) },
                onReplyClick =
                    if (reply.replyParams != null) {
                        {
                            if (onReplyWithKeyboard != null) {
                                onReplyWithKeyboard(reply)
                            } else {
                                showReplyComposer = true
                            }
                        }
                    } else {
                        null
                    },
                onVoteUnavailable = onVoteUnavailable,
                onEditClick =
                    if (reply.isOwn && reply.editParams != null) {
                        {
                            if (onEditWithKeyboard != null) {
                                onEditWithKeyboard(reply)
                            } else {
                                showEditComposer = true
                            }
                        }
                    } else {
                        null
                    },
                onDeleteClick =
                    if (reply.isOwn && reply.deleteAction != null) {
                        { showDeleteDialog = true }
                    } else {
                        null
                    },
            )

            if (showEditComposer) {
                CommentReplyComposer(
                    initialText = reply.editPrefill ?: reply.text,
                    placeholderText = stringResource(R.string.comment_edit_placeholder),
                    submitText = stringResource(R.string.save),
                    failureText = stringResource(R.string.comment_update_failed),
                    onSubmit = { text, onResult -> onEditComment(reply, text, onResult) },
                    onClose = { showEditComposer = false },
                )
            }

            if (showDeleteDialog) {
                CommentDeleteDialog(
                    onConfirm = { onResult -> onDeleteComment(reply, onResult) },
                    onDismiss = { showDeleteDialog = false },
                )
            }

            if (showReplyComposer) {
                CommentReplyComposer(
                    // A reply to a reply answers its author; the thread tree nests by this mention.
                    initialText = "${formatAuthorName(reply.author)} ",
                    onSubmit = { text, onResult -> onPostReply(reply, text, onResult) },
                    onClose = { showReplyComposer = false },
                )
            }
        }
    }
}
