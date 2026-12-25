package io.github.shivytyahoo.glidetube.ui.screens.channel

import android.content.Intent
import android.util.Log
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import coil3.compose.AsyncImage
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelHeader
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabKind
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityPost
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelBanner
import io.github.shivytyahoo.glidetube.ui.components.layout.topbar.GlideTopBar
import io.github.shivytyahoo.glidetube.ui.components.shared.ChannelAvatarImage
import io.github.shivytyahoo.glidetube.ui.components.shared.CollectionEditDialog
import io.github.shivytyahoo.glidetube.ui.components.shared.CollectionSheetEntry
import io.github.shivytyahoo.glidetube.ui.components.shared.CommentSortFilter
import io.github.shivytyahoo.glidetube.ui.components.shared.FullSizeImageDialog
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideCommentsBottomSheet
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideEmptyState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideErrorState
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideLoadingIndicator
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSubscribeButton
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.SaveToCollectionSheet
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.components.shared.sortCommentsByFilter
import io.github.shivytyahoo.glidetube.ui.theme.extendedColors
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSidePanelSurface
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSignInDialog
import io.github.shivytyahoo.glidetube.ui.tv.player.ShortsTvCommentsPanel
import io.github.shivytyahoo.glidetube.ui.youtubeChannelUrl
import io.github.shivytyahoo.glidetube.utils.ThumbnailUrlResolver
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    channelUrl: String,
    onVideoClick: (Video) -> Unit,
    onChannelClick: (String) -> Unit,
    onShortClick: (videoId: String, sortIndex: Int) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    showShorts: Boolean = true,
    /** A notification tap's post: the Community tab opens its comments once the post list loads. */
    openPostId: String? = null,
    /** A notification tap's target comment, scrolled to once the post's comments load. */
    highlightCommentId: String? = null,
    viewModel: ChannelViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val dpad = LocalDpadNavigation.current
    val coroutineScope = rememberCoroutineScope()
    val preferences =
        remember(context) {
            io.github.shivytyahoo.glidetube.data.local
                .PlayerPreferences(context)
        }
    val isGridView by preferences.channelIsGridView.collectAsState(initial = false)
    val uiState by viewModel.uiState.collectAsState()
    val autoDownloadEnabled by viewModel.autoDownloadEnabled.collectAsStateWithLifecycle()
    val communityUiState by viewModel.communityUiState.collectAsState()
    val tabStates by viewModel.tabStates.collectAsStateWithLifecycle()
    val subscribedChannelIds by viewModel.subscribedChannelIds.collectAsStateWithLifecycle()
    val showShortsTab by viewModel.showShortsTab.collectAsStateWithLifecycle()

    // Shelves, posts, Shorts and About have their own layout; only the item grids can
    // switch, and on TV the grid is forced, so the toggle would do nothing there.
    val showLayoutToggle =
        !dpad &&
            uiState.selectedTab != null &&
            uiState.selectedTab !in
            setOf(ChannelTabKind.Home, ChannelTabKind.Posts, ChannelTabKind.Shorts, ChannelTabKind.About, ChannelTabKind.Unknown)

    LaunchedEffect(channelUrl) { viewModel.loadChannel(channelUrl) }

    LaunchedEffect(openPostId) {
        val postId = openPostId ?: return@LaunchedEffect
        viewModel.selectTab(ChannelTabKind.Posts)
        viewModel.openCommunityPostCommentsById(postId, highlightCommentId)
    }

    var showCollapsedChannelTitle by remember(channelUrl) { mutableStateOf(false) }
    val collapsedChannelTitle = uiState.header?.title.orEmpty()
    var communityCommentSort by rememberSaveable { mutableStateOf(CommentSortFilter.TOP) }
    val sortedCommunityComments =
        remember(communityUiState.comments, communityCommentSort) {
            sortCommentsByFilter(communityUiState.comments, communityCommentSort)
        }

    LaunchedEffect(communityUiState.activePost?.id) {
        communityCommentSort = CommentSortFilter.TOP
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Transparent),
        ) {
            // No phone top bar on TV: the compact channel header carries the identity,
            // Back on the remote leaves, and the share chooser is a touch surface.
            // Dropping it is part of guaranteeing content height on short panels.
            if (!dpad) {
                GlideTopBar(
                    title = {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showCollapsedChannelTitle && collapsedChannelTitle.isNotBlank(),
                        ) {
                            Text(
                                text = collapsedChannelTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    onBack = onBackClick,
                    actions = {
                        if (showLayoutToggle) {
                            IconButton(
                                onClick = { coroutineScope.launch { preferences.setChannelIsGridView(!isGridView) } },
                                modifier = Modifier.dpadFocusHighlight(),
                            ) {
                                Icon(
                                    imageVector = if (isGridView) Icons.Default.ViewList else Icons.Default.GridView,
                                    contentDescription =
                                        if (isGridView) {
                                            stringResource(R.string.ui_list_view)
                                        } else {
                                            stringResource(R.string.ui_grid_view)
                                        },
                                )
                            }
                        }
                        IconButton(
                            modifier = Modifier.dpadFocusHighlight(),
                            onClick = {
                                // channelUrl may already be a full URL, so it must be normalized rather than
                                // pasted behind /channel/ — that produced a nested, unopenable share link.
                                val shareUrl = youtubeChannelUrl(uiState.header?.id ?: channelUrl) ?: channelUrl
                                val shareIntent =
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareUrl)
                                    }
                                context.startActivity(Intent.createChooser(shareIntent, null))
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = stringResource(R.string.share),
                            )
                        }
                    },
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    uiState.isLoading -> {
                        GlideLoadingIndicator()
                    }

                    uiState.error != null -> {
                        GlideErrorState(
                            error = uiState.error ?: stringResource(R.string.failed_to_load_channel),
                            onRetry = { viewModel.loadChannel(channelUrl) },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }

                    uiState.header != null -> {
                        ChannelContent(
                            uiState = uiState,
                            communityUiState = communityUiState,
                            tabStates = tabStates,
                            showShortsTab = showShorts && showShortsTab,
                            onFilterSelected = viewModel::selectTabFilter,
                            subscribedChannelIds = subscribedChannelIds,
                            onSubscribeChannel = viewModel::setChannelSubscription,
                            onVideoClick = onVideoClick,
                            onChannelClick = onChannelClick,
                            onShortClick = { videoId ->
                                onShortClick(videoId, tabStates[ChannelTabKind.Shorts]?.selected?.firstOrNull() ?: 0)
                            },
                            onPlaylistClick = onPlaylistClick,
                            onSubscribeClick = { viewModel.toggleSubscription() },
                            onUnsubscribeClick = { viewModel.unsubscribe() },
                            autoDownloadEnabled = autoDownloadEnabled,
                            onAutoDownloadChange = viewModel::setAutoDownload,
                            onTabSelected = { viewModel.selectTab(it) },
                            onSearchToggle = { viewModel.setSearchActive(!uiState.searchActive) },
                            onSearchQueryChange = { viewModel.searchInChannel(it) },
                            onLoadMoreSearch = viewModel::loadMoreSearch,
                            onCommunityPostComments = viewModel::openCommunityPostComments,
                            onCommunityPostLike = viewModel::toggleCommunityPostLike,
                            onCommunityPostShare = { post ->
                                val shareIntent =
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/post/${post.id}")
                                    }
                                context.startActivity(
                                    Intent.createChooser(
                                        shareIntent,
                                        context.getString(R.string.share_community_post),
                                    ),
                                )
                            },
                            onLoadMoreCommunityPosts = viewModel::loadMoreCommunityPosts,
                            onRetryCommunityPosts = viewModel::retryCommunityPosts,
                            onRetryTabLoad = viewModel::retryTabLoad,
                            initialScrollIndex = viewModel.listScrollIndex,
                            initialScrollOffset = viewModel.listScrollOffset,
                            onScrollChanged = { idx, off -> viewModel.saveScrollPosition(idx, off) },
                            onCollapsedTitleVisibilityChange = { showCollapsedChannelTitle = it },
                        )
                    }
                }
            }
        }

        if (communityUiState.activePost != null && dpad) {
            // TV: side panel with focus trap and letter keyboard, never the phone
            // bottom sheet with inline fields a remote cannot type into.
            TvSidePanelSurface(
                title = null,
                onClose = null,
                keepsFocus = { communityUiState.activePost != null },
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                ShortsTvCommentsPanel(
                    comments = sortedCommunityComments,
                    isLoading = communityUiState.isLoadingComments,
                    selectedFilter = communityCommentSort,
                    totalText = null,
                    timedOnly = false,
                    onTimedChange = null,
                    onFilterChanged = { communityCommentSort = it },
                    onLoadReplies = viewModel::loadCommunityCommentReplies,
                    onLoadMoreReplies = viewModel::loadMoreCommunityCommentReplies,
                    highlightCommentId = communityUiState.highlightCommentId,
                    isSignedIn = YouTube.isSignedIn(),
                    canPostComment =
                        YouTube.isSignedIn() &&
                            communityUiState.commentCreateParams.isNotEmpty(),
                    onPostComment = { text, onResult ->
                        viewModel.postCommunityPostComment(text, onResult)
                    },
                    onToggleLike = viewModel::toggleCommunityCommentLike,
                    onToggleDislike = viewModel::toggleCommunityCommentDislike,
                    onPostReply = { comment, text, onResult ->
                        viewModel.postCommunityCommentReply(comment, text, onResult)
                    },
                    onEditComment = { comment, text, onResult ->
                        viewModel.editCommunityComment(comment, text, onResult)
                    },
                    onDeleteComment = { comment, onResult ->
                        viewModel.deleteCommunityComment(comment, onResult)
                    },
                    onAuthorClick = { authorChannelId ->
                        if (authorChannelId.isNotBlank()) {
                            viewModel.closeCommunityPostComments()
                            onChannelClick(authorChannelId)
                        }
                    },
                    onClose = viewModel::closeCommunityPostComments,
                    isLoadingMore = communityUiState.isLoadingMoreComments,
                    onLoadMore = viewModel::loadMoreCommunityPostComments,
                    hasMore = communityUiState.commentsContinuation != null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else if (communityUiState.activePost != null) {
            GlideCommentsBottomSheet(
                comments = sortedCommunityComments,
                isLoading = communityUiState.isLoadingComments,
                highlightCommentId = communityUiState.highlightCommentId,
                onDismiss = viewModel::closeCommunityPostComments,
                selectedFilter = communityCommentSort,
                onFilterChanged = { communityCommentSort = it },
                isLoadingMore = communityUiState.isLoadingMoreComments,
                onLoadMore = viewModel::loadMoreCommunityPostComments,
                hasMore = communityUiState.commentsContinuation != null,
                onLoadReplies = viewModel::loadCommunityCommentReplies,
                onLoadMoreReplies = viewModel::loadMoreCommunityCommentReplies,
                onAuthorClick = { authorChannelId ->
                    if (authorChannelId.isNotBlank()) onChannelClick(authorChannelId)
                },
                canPostComment =
                    YouTube.isSignedIn() &&
                        communityUiState.commentCreateParams.isNotEmpty(),
                onPostComment = { text, onResult ->
                    viewModel.postCommunityPostComment(text, onResult)
                },
                onToggleLike = viewModel::toggleCommunityCommentLike,
                onToggleDislike = viewModel::toggleCommunityCommentDislike,
                onPostReply = { comment, text, onResult ->
                    viewModel.postCommunityCommentReply(comment, text, onResult)
                },
                onEditComment = { comment, text, onResult ->
                    viewModel.editCommunityComment(comment, text, onResult)
                },
                onDeleteComment = { comment, onResult ->
                    viewModel.deleteCommunityComment(comment, onResult)
                },
                onRequireSignIn =
                    if (!YouTube.isSignedIn()) {
                        {
                            io.github.shivytyahoo.glidetube.ui.screens.settings.account
                                .launchGoogleSignIn(context)
                        }
                    } else {
                        null
                    },
                commentPostingUnavailable = YouTube.isSignedIn(),
                onVoteUnavailable =
                    if (!YouTube.isSignedIn()) {
                        {
                            io.github.shivytyahoo.glidetube.ui.screens.settings.account
                                .launchGoogleSignIn(context)
                        }
                    } else {
                        null
                    },
            )
        }
    }

    if (uiState.showSignInPrompt && dpad) {
        // TV sign-in is the same WebView flow as everywhere else.
        TvSignInDialog(onDismiss = viewModel::dismissSignInPrompt)
    } else if (uiState.showSignInPrompt) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSignInPrompt,
            title = { Text(stringResource(R.string.sign_in_to_subscribe_title)) },
            text = { Text(stringResource(R.string.sign_in_to_subscribe_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.dismissSignInPrompt()
                        io.github.shivytyahoo.glidetube.ui.screens.settings.account
                            .launchGoogleSignIn(context)
                    },
                    modifier = Modifier.dpadFocusHighlight(),
                ) {
                    Text(stringResource(R.string.sign_in))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissSignInPrompt, modifier = Modifier.dpadFocusHighlight()) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
