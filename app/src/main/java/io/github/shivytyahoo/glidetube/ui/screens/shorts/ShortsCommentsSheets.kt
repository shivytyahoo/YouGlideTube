package io.github.shivytyahoo.glidetube.ui.screens.shorts

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.github.shivytyahoo.glidetube.data.model.Comment
import io.github.shivytyahoo.glidetube.ui.components.shared.CommentSortFilter
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideCommentsBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsSheetInsetState
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSidePanelSurface
import io.github.shivytyahoo.glidetube.ui.tv.player.ShortsTvCommentsPanel

/**
 * The Shorts comments sheet, in its two forms: on TV the comments live in the side
 * panel with its keeps-focus loop — the phone bottom sheet's height collapsed in
 * landscape and its text fields can never take input from a remote. On phones the
 * bottom sheet is unchanged.
 */
@Composable
internal fun BoxScope.ShortsCommentsSheets(
    showCommentsSheet: Boolean,
    enableDpadPaging: Boolean,
    comments: List<Comment>,
    isLoading: Boolean,
    selectedFilter: CommentSortFilter,
    totalText: String?,
    timedOnly: Boolean,
    onTimedChange: (Boolean) -> Unit,
    onFilterChanged: (CommentSortFilter) -> Unit,
    canPostComment: Boolean,
    onPostComment: (String, (Boolean) -> Unit) -> Unit,
    onToggleLike: (Comment) -> Unit,
    onToggleDislike: (Comment) -> Unit,
    onLoadReplies: (Comment) -> Unit,
    onLoadMoreReplies: (Comment) -> Unit,
    isSignedIn: Boolean = false,
    onRequireSignIn: (() -> Unit)? = null,
    onPostReply: (Comment, String, (Boolean) -> Unit) -> Unit,
    onEditComment: (Comment, String, (Boolean) -> Unit) -> Unit,
    onDeleteComment: (Comment, (Boolean) -> Unit) -> Unit,
    onAuthorClick: (String) -> Unit,
    onDismiss: () -> Unit,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    hasMore: Boolean = false,
    sheetInsets: ShortsSheetInsetState,
    sheetExpandedHeight: Dp?,
    sheetExpandedHeightPx: Float,
) {
    if (!showCommentsSheet) return
    if (enableDpadPaging) {
        TvSidePanelSurface(
            title = null,
            onClose = null,
            keepsFocus = { showCommentsSheet },
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            ShortsTvCommentsPanel(
                comments = comments,
                isLoading = isLoading,
                selectedFilter = selectedFilter,
                totalText = totalText,
                timedOnly = timedOnly,
                onTimedChange = onTimedChange,
                onFilterChanged = onFilterChanged,
                onLoadReplies = onLoadReplies,
                onLoadMoreReplies = onLoadMoreReplies,
                isSignedIn = isSignedIn,
                canPostComment = canPostComment,
                onPostComment = onPostComment,
                onToggleLike = onToggleLike,
                onToggleDislike = onToggleDislike,
                onPostReply = onPostReply,
                onEditComment = onEditComment,
                onDeleteComment = onDeleteComment,
                onAuthorClick = onAuthorClick,
                onClose = onDismiss,
                isLoadingMore = isLoadingMore,
                onLoadMore = onLoadMore,
                hasMore = hasMore,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }
    DisposableEffect(Unit) { onDispose { sheetInsets.release() } }
    GlideCommentsBottomSheet(
        comments = comments,
        isLoading = isLoading,
        selectedFilter = selectedFilter,
        totalText = totalText,
        timedOnly = timedOnly,
        onTimedChange = onTimedChange,
        onFilterChanged = onFilterChanged,
        onLoadReplies = onLoadReplies,
        onLoadMoreReplies = onLoadMoreReplies,
        onRequireSignIn = onRequireSignIn,
        onVoteUnavailable = onRequireSignIn,
        commentPostingUnavailable = isSignedIn,
        canPostComment = canPostComment,
        onPostComment = onPostComment,
        onToggleLike = onToggleLike,
        onToggleDislike = onToggleDislike,
        onPostReply = onPostReply,
        onEditComment = onEditComment,
        onDeleteComment = onDeleteComment,
        onAuthorClick = onAuthorClick,
        isLoadingMore = isLoadingMore,
        onLoadMore = onLoadMore,
        hasMore = hasMore,
        expandedHeight = sheetExpandedHeight,
        onSheetProgressChange = { progress -> sheetInsets.follow(sheetExpandedHeightPx * progress) },
        dismissOnOutsideTap = true,
        onDismiss = onDismiss,
    )
}
