package io.github.shivytyahoo.glidetube.ui.components.channel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityPost
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideFeedProgress
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideLoadingIndicator
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadUpExitTo
import io.github.shivytyahoo.glidetube.ui.screens.channel.ChannelRequestErrorState

@Composable
internal fun ChannelCommunityPosts(
    posts: List<CommunityPost>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    errorLog: String?,
    appendFailed: Boolean = false,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onAuthorClick: (() -> Unit)?,
    onCommentsClick: (CommunityPost) -> Unit,
    onShareClick: (CommunityPost) -> Unit,
    onLikeClick: (CommunityPost) -> Unit = {},
    onVideoClick: (Video) -> Unit = {},
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    /** This tab's own Down target, owned by ChannelContent — never the pager's. */
    contentFocus: FocusRequester? = null,
    /** Where Up out of the posts goes: the tab row. */
    upFocus: FocusRequester? = null,
) {
    LazyColumn(
        state = listState,
        modifier =
            modifier
                .fillMaxSize()
                .then(
                    if (LocalDpadNavigation.current && contentFocus != null) {
                        Modifier.focusRequester(contentFocus)
                    } else {
                        Modifier
                    },
                ).dpadUpExitTo(upFocus)
                .dpadFocusGroup(),
        contentPadding = contentPadding,
    ) {
        when {
            isLoading && posts.isEmpty() -> {
                item(key = "posts_loading") {
                    GlideLoadingIndicator(modifier = Modifier.fillParentMaxSize())
                }
            }

            errorLog != null && posts.isEmpty() -> {
                item(key = "posts_error") {
                    Box(
                        modifier =
                            Modifier
                                .fillParentMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ChannelRequestErrorState(
                            message = stringResource(R.string.community_posts_load_failed),
                            errorLog = errorLog,
                            onRetry = onRetry,
                        )
                    }
                }
            }

            posts.isEmpty() -> {
                item(key = "posts_empty") {
                    GlideEmptyState(
                        title = stringResource(R.string.community_posts_empty),
                        modifier = Modifier.fillParentMaxSize(),
                        onRetry = onRetry,
                    )
                }
            }

            else -> {
                items(
                    items = posts,
                    key = CommunityPost::id,
                ) { post ->
                    CommunityPostCard(
                        post = post,
                        onAuthorClick = onAuthorClick,
                        onCommentsClick = { onCommentsClick(post) },
                        onShareClick = { onShareClick(post) },
                        onLikeClick = { onLikeClick(post) },
                        onVideoClick = onVideoClick,
                    )
                }
                if (hasMore) {
                    item(key = "posts_load_more") {
                        // A failed append stops here with a retry instead of silently
                        // re-asking on every recomposition or ending the list early.
                        if (appendFailed && !isLoadingMore) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Button(onClick = onLoadMore, modifier = Modifier.dpadFocusHighlight()) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
                        } else {
                            LaunchedEffect(posts.lastOrNull()?.id) { onLoadMore() }
                            if (isLoadingMore) {
                                GlideFeedProgress()
                            } else {
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
