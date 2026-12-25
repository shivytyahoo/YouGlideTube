package io.github.shivytyahoo.glidetube.ui.screens.channel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.Comment
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.model.distinctByNonBlankKey
import io.github.shivytyahoo.glidetube.data.video.ChannelAutoDownloadStore
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelTabKind
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.CommunityPost
import io.github.shivytyahoo.glidetube.innertube.pages.renderer.FeedItemOwner
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.ui.youtubeChannelBrowseId
import io.github.shivytyahoo.glidetube.ui.youtubeChannelUrl
import io.github.shivytyahoo.glidetube.utils.MemoryPressureShed
import io.github.shivytyahoo.glidetube.utils.PerformanceDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ChannelViewModel
    @Inject
    constructor(
        @ApplicationContext private val appContext: Context,
        private val playerPreferences: PlayerPreferences,
        private val accountSubscriptions: io.github.shivytyahoo.glidetube.data.account.AccountSubscriptions,
        private val channelAutoDownloadStore: ChannelAutoDownloadStore,
    ) : ViewModel() {
        /** Which channels the user follows, so a featured-channel row can show its real state. */
        val subscribedChannelIds: StateFlow<Set<String>> =
            accountSubscriptions.ids
                .map { accountIds -> if (YouTube.isSignedIn()) accountIds else emptySet() }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(GROUPS_SUBSCRIPTION_TIMEOUT_MS), emptySet())

        fun setChannelSubscription(
            channel: io.github.shivytyahoo.glidetube.data.model.Channel,
            subscribed: Boolean,
        ) {
            if (YouTube.isSignedIn()) {
                accountSubscriptions.setSubscribed(channel, subscribed)
            } else {
                // A featured row's Subscribe was a dead tap for a guest; ask
                // for the account the same way the header button does.
                _uiState.update { it.copy(showSignInPrompt = true) }
            }
        }

        val showShortsTab: StateFlow<Boolean> =
            playerPreferences.effectiveChannelShortsTabEnabled
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(GROUPS_SUBSCRIPTION_TIMEOUT_MS), true)

        private val _uiState = MutableStateFlow(ChannelUiState())
        val uiState: StateFlow<ChannelUiState> = _uiState.asStateFlow()

        /** Whether this channel is opted into "Save new videos". */
        val autoDownloadEnabled: StateFlow<Boolean> =
            combine(_uiState, channelAutoDownloadStore.optedIn) { state, opted ->
                state.channelId
                    ?.let { it in opted }
                    ?: false
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(GROUPS_SUBSCRIPTION_TIMEOUT_MS), false)

        fun setAutoDownload(enabled: Boolean) {
            viewModelScope.launch {
                val id = _uiState.value.channelId ?: return@launch
                val header = _uiState.value.header
                val title = header?.title.orEmpty()
                channelAutoDownloadStore.setOptedIn(id, title, enabled)
            }
        }

        private val communityController =
            ChannelCommunityController(
                viewModelScope,
                maxRetained = TvMemoryPolicy.retainedWindow(TvMemoryPolicy.isTv(appContext)),
            )
        private var requestedChannelUrl: String? = null

        /** Bumped per channel load, so a slower earlier load can never overwrite a newer channel. */
        private var loadGeneration = 0

        /**
         * A notification tap's post, named before the channel (and its tabs)
         * loaded. Held here and re-applied once the tabs resolve, because the
         * community controller's reset during load used to drop it.
         */
        private var pendingPostId: String? = null
        private var pendingHighlightCommentId: String? = null
        internal val communityUiState: StateFlow<ChannelCommunityUiState> = communityController.state

        private val tabController = ChannelTabController(viewModelScope, isTv = TvMemoryPolicy.isTv(appContext))
        internal val tabStates: StateFlow<Map<ChannelTabKind, ChannelTabState>> = tabController.states

        init {
            MemoryPressureShed.register(SHED_ID) { critical -> communityController.shedRetainedState(critical) }
            viewModelScope.launch {
                playerPreferences.aiFilterEnabled.collect { enabled ->
                    tabController.setAiFilterEnabled(enabled)
                }
            }
        }

        private fun channelOwner(): FeedItemOwner {
            val state = _uiState.value
            return FeedItemOwner(
                id = state.channelId.orEmpty(),
                name = state.header?.title.orEmpty(),
                avatarUrl = state.header?.avatarUrl.orEmpty(),
            )
        }

        fun selectTabFilter(
            kind: ChannelTabKind,
            groupIndex: Int,
            optionIndex: Int,
        ) = tabController.selectFilter(kind, _uiState.value.tabParams(kind), groupIndex, optionIndex)

        var listScrollIndex: Int = 0
            private set
        var listScrollOffset: Int = 0
            private set

        fun saveScrollPosition(
            index: Int,
            offset: Int,
        ) {
            listScrollIndex = index
            listScrollOffset = offset
        }

        companion object {
            private const val TAG = "ChannelViewModel"
            private const val SHED_ID = "channel-community"
            private const val GROUPS_SUBSCRIPTION_TIMEOUT_MS = 5_000L
        }

        /**
         *  PERFORMANCE OPTIMIZED: Load channel with timeout protection
         */
        fun loadChannel(channelUrl: String) {
            if (!shouldLoadChannel(_uiState.value, requestedChannelUrl, channelUrl)) return
            requestedChannelUrl = channelUrl
            val generation = ++loadGeneration
            accountSubscriptions.ensureLoaded()
            val directId = youtubeChannelBrowseId(channelUrl)
            val vanityUrl = youtubeChannelUrl(channelUrl)
            if (directId == null && vanityUrl == null) {
                _uiState.update { it.copy(error = appContext.getString(R.string.error_invalid_channel_url), isLoading = false) }
                return
            }

            _uiState.update { it.copy(isLoading = true, error = null) }
            viewModelScope.launch(PerformanceDispatcher.networkIO) {
                val browseId =
                    directId ?: YouTube.resolveChannelId(checkNotNull(vanityUrl)).getOrElse { error ->
                        Log.e(TAG, "Failed to resolve $vanityUrl", error)
                        if (generation == loadGeneration) {
                            _uiState.update {
                                it.copy(
                                    error = appContext.getString(R.string.error_channel_link_not_found),
                                    isLoading = false,
                                )
                            }
                        }
                        return@launch
                    }
                if (generation != loadGeneration) return@launch

                YouTube.channel(browseId).fold(
                    onSuccess = { page ->
                        if (generation != loadGeneration) return@fold
                        val header = page.header
                        // A walled or otherwise degraded browse still parses: the header comes back
                        // blank and no tabs resolve. That is a failed load, not an empty channel —
                        // surfacing it as an error with retry beats a blank page or a tab that
                        // spins for ever on content the browse never returned.
                        if (header.title.isBlank() && page.tabs.isEmpty()) {
                            Log.w(TAG, "Channel browse returned a blank header with no tabs for $browseId")
                            _uiState.update {
                                it.copy(
                                    error = appContext.getString(R.string.error_failed_to_load_channel),
                                    isLoading = false,
                                )
                            }
                            return@fold
                        }
                        val channelId = header.id.ifBlank { browseId }
                        _uiState.update {
                            it.copy(
                                channelId = channelId,
                                header = header,
                                tabs = page.tabs,
                                isLoading = false,
                            )
                        }
                        communityController.reset(channelId, header.title, header.avatarUrl)
                        loadSubscriptionState(channelId, header.subscribed)
                        onTabsResolved()
                        // Re-apply the notification tap now the tabs exist: the
                        // Community tab opens and its post comments follow.
                        pendingPostId?.let { postId ->
                            val highlight = pendingHighlightCommentId
                            pendingPostId = null
                            pendingHighlightCommentId = null
                            selectTab(ChannelTabKind.Posts)
                            communityController.openCommentsById(postId, highlight)
                        }
                    },
                    onFailure = { error ->
                        if (generation != loadGeneration) return@fold
                        Log.e(TAG, "Failed to load channel", error)
                        _uiState.update {
                            it.copy(
                                error = error.message ?: appContext.getString(R.string.error_failed_to_load_channel),
                                isLoading = false,
                            )
                        }
                    },
                )
            }
        }

        private fun onTabsResolved() {
            val state = _uiState.value
            val channelId = state.channelId ?: return
            tabController.reset(channelId, channelOwner())
            val first = state.selectedTab ?: state.tabs.firstOrNull()?.kind ?: return
            _uiState.update { it.copy(selectedTab = first) }
            ensureTabLoaded(first)
        }

        private fun ensureTabLoaded(kind: ChannelTabKind) {
            if (kind == ChannelTabKind.About) return
            if (kind == ChannelTabKind.Posts) {
                communityController.ensurePostsLoaded()
                return
            }
            if (kind == ChannelTabKind.Shorts) {
                // Read at load time, not once per channel, so turning the tab on while a channel is open still loads it.
                viewModelScope.launch {
                    if (playerPreferences.effectiveChannelShortsTabEnabled.first()) {
                        tabController.ensureLoaded(kind, _uiState.value.tabParams(kind))
                    }
                }
                return
            }
            tabController.ensureLoaded(kind, _uiState.value.tabParams(kind))
        }

        private var subStateJob: kotlinx.coroutines.Job? = null

        private fun loadSubscriptionState(
            channelId: String,
            accountState: Boolean? = null,
        ) {
            // Signed in, subscription state is the account's, held in ONE shared list. The
            // page header cross-checks that list (and paints fast); the list drives the button
            // from then on, so this page can never drift from the player or Shorts again.
            if (YouTube.isSignedIn()) {
                if (accountState != null) {
                    accountSubscriptions.noteState(channelId, accountState)
                    _uiState.update { it.copy(isSubscribed = accountState) }
                }
                subStateJob?.cancel()
                subStateJob =
                    viewModelScope.launch {
                        accountSubscriptions.isSubscribed(channelId).collect { subscribed ->
                            _uiState.update { it.copy(isSubscribed = subscribed) }
                        }
                    }
                return
            }
            // Signed out, subscriptions are account-only: the button starts unsubscribed.
            _uiState.update { it.copy(isSubscribed = false) }
        }

        fun toggleSubscription() {
            val state = _uiState.value
            val channelId = state.channelId ?: return
            if (YouTube.isSignedIn()) {
                // The real account action, through the shared list every surface reads.
                viewModelScope.launch {
                    accountSubscriptions.awaitLoaded()
                    val target = channelId !in accountSubscriptions.ids.value
                    accountSubscriptions.setSubscribed(
                        io.github.shivytyahoo.glidetube.data.model.Channel(
                            id = channelId,
                            name = state.header?.title.orEmpty(),
                            thumbnailUrl = state.header?.avatarUrl.orEmpty(),
                            subscriberCount = 0L,
                        ),
                        target,
                    )
                }
                return
            }
            // Signed out there is no local subscribe anymore — subscribing needs the account.
            _uiState.update { it.copy(showSignInPrompt = true) }
        }

        fun dismissSignInPrompt() {
            _uiState.update { it.copy(showSignInPrompt = false) }
        }

        fun unsubscribe() {
            val state = _uiState.value
            val channelId = state.channelId ?: return
            if (YouTube.isSignedIn()) {
                accountSubscriptions.setSubscribed(
                    io.github.shivytyahoo.glidetube.data.model.Channel(
                        id = channelId,
                        name = state.header?.title.orEmpty(),
                        thumbnailUrl = state.header?.avatarUrl.orEmpty(),
                        subscriberCount = 0L,
                    ),
                    false,
                )
                return
            }
        }

        fun selectTab(kind: ChannelTabKind) {
            _uiState.update { it.copy(selectedTab = kind) }
            ensureTabLoaded(kind)
        }

        fun openCommunityPostComments(post: CommunityPost) = communityController.openComments(post)

        fun openCommunityPostCommentsById(
            postId: String,
            highlightCommentId: String? = null,
        ) {
            if (_uiState.value.header == null) {
                pendingPostId = postId
                pendingHighlightCommentId = highlightCommentId
            }
            communityController.openCommentsById(postId, highlightCommentId)
        }

        fun closeCommunityPostComments() = communityController.closeComments()

        fun toggleCommunityPostLike(post: CommunityPost) {
            if (YouTube.isSignedIn()) {
                communityController.togglePostLike(post, onPostChanged = tabController::patchPost)
            } else {
                _uiState.update { it.copy(showSignInPrompt = true) }
            }
        }

        fun postCommunityPostComment(
            text: String,
            onResult: (Boolean) -> Unit,
        ) = communityController.postPostComment(text, onResult, onPostChanged = tabController::patchPost)

        fun toggleCommunityCommentLike(comment: Comment) = communityController.togglePostCommentVote(comment, like = true)

        fun toggleCommunityCommentDislike(comment: Comment) = communityController.togglePostCommentVote(comment, like = false)

        fun postCommunityCommentReply(
            comment: Comment,
            text: String,
            onResult: (Boolean) -> Unit,
        ) = communityController.postPostCommentReply(comment, text, onResult)

        fun editCommunityComment(
            comment: Comment,
            text: String,
            onResult: (Boolean) -> Unit,
        ) = communityController.editPostComment(comment, text, onResult)

        fun deleteCommunityComment(
            comment: Comment,
            onResult: (Boolean) -> Unit,
        ) = communityController.deletePostComment(comment, onResult)

        fun retryCommunityPosts() = communityController.retryPosts()

        /** Reloads one tab after its browse failed, so the tab shows its content instead of spinning. */
        fun retryTabLoad(kind: ChannelTabKind) {
            if (kind == ChannelTabKind.Posts) {
                retryCommunityPosts()
                return
            }
            tabController.retry(kind, _uiState.value.tabParams(kind))
        }

        fun loadMoreCommunityPosts() = communityController.loadMorePosts()

        fun loadMoreCommunityPostComments() = communityController.loadMoreComments()

        fun loadCommunityCommentReplies(comment: Comment) = communityController.loadReplies(comment, append = false)

        fun loadMoreCommunityCommentReplies(comment: Comment) = communityController.loadReplies(comment, append = true)

        // ── Channel search ────────────────────────────────────────────────────────

        private var searchJob: kotlinx.coroutines.Job? = null
        private var searchMoreJob: kotlinx.coroutines.Job? = null

        fun setSearchActive(active: Boolean) {
            if (!active) {
                searchJob?.cancel()
                searchMoreJob?.cancel()
            }
            _uiState.update {
                it.copy(
                    searchActive = active,
                    searchQuery = if (!active) "" else it.searchQuery,
                    searchResults = if (!active) emptyList() else it.searchResults,
                    searchContinuation = if (!active) null else it.searchContinuation,
                    isSearching = if (!active) false else it.isSearching,
                    isLoadingMoreSearch = if (!active) false else it.isLoadingMoreSearch,
                    searchErrorLog = null,
                )
            }
        }

        fun searchInChannel(query: String) {
            val channelId = _uiState.value.channelId ?: return
            val header = _uiState.value.header ?: return
            val trimmed = query.trim()

            _uiState.update {
                it.copy(
                    searchQuery = query,
                    searchErrorLog = null,
                )
            }

            if (trimmed.isBlank()) {
                searchJob?.cancel()
                searchMoreJob?.cancel()
                _uiState.update {
                    it.copy(
                        searchResults = emptyList(),
                        searchContinuation = null,
                        isSearching = false,
                        isLoadingMoreSearch = false,
                    )
                }
                return
            }

            // A slower earlier query must never overwrite a newer one.
            searchJob?.cancel()
            searchMoreJob?.cancel()
            searchJob =
                viewModelScope.launch(PerformanceDispatcher.networkIO) {
                    _uiState.update { it.copy(isSearching = true) }
                    try {
                        val result =
                            YouTube.channelSearch(
                                channelId = channelId,
                                channelName = header.title,
                                channelThumbnailUrl = header.avatarUrl,
                                query = trimmed,
                            )
                        // A slower earlier query must never overwrite a newer
                        // one, even if its cancellation landed after the fetch.
                        if (_uiState.value.channelId != channelId ||
                            _uiState.value.searchQuery.trim() != trimmed
                        ) {
                            return@launch
                        }
                        result.fold(
                            onSuccess = { page ->
                                _uiState.update {
                                    it.copy(
                                        searchResults = page.videos.distinctByNonBlankKey(Video::id),
                                        searchContinuation = page.continuation,
                                        isSearching = false,
                                        searchErrorLog = null,
                                    )
                                }
                            },
                            onFailure = { e ->
                                Log.e(TAG, "Channel search failed", e)
                                _uiState.update {
                                    it.copy(
                                        isSearching = false,
                                        searchErrorLog =
                                            buildChannelRequestErrorLog(
                                                operation = "channel_search",
                                                channelId = channelId,
                                                query = trimmed,
                                                error = e,
                                            ),
                                    )
                                }
                            },
                        )
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        // Cancellation is how a newer query supersedes this
                        // one; swallowing it painted a stale error over it.
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Channel search error", e)
                        _uiState.update {
                            it.copy(
                                isSearching = false,
                                searchErrorLog =
                                    buildChannelRequestErrorLog(
                                        operation = "channel_search",
                                        channelId = channelId,
                                        query = trimmed,
                                        error = e,
                                    ),
                            )
                        }
                    }
                }
        }

        /** The next page of channel search results, appended distinct by video id. */
        fun loadMoreSearch() {
            val state = _uiState.value
            val channelId = state.channelId ?: return
            val header = state.header ?: return
            val continuation = state.searchContinuation ?: return
            if (state.isLoadingMoreSearch || state.isSearching) return
            val query = state.searchQuery
            _uiState.update { it.copy(isLoadingMoreSearch = true) }
            searchMoreJob =
                viewModelScope.launch(PerformanceDispatcher.networkIO) {
                    val result =
                        YouTube.channelSearchContinuation(
                            channelId = channelId,
                            channelName = header.title,
                            channelThumbnailUrl = header.avatarUrl,
                            continuation = continuation,
                        )
                    result.fold(
                        onSuccess = { page ->
                            _uiState.update { current ->
                                if (current.channelId != channelId || current.searchQuery != query) {
                                    current
                                } else {
                                    current.copy(
                                        searchResults =
                                            TvMemoryPolicy.slideWindow(
                                                (current.searchResults + page.videos)
                                                    .distinctByNonBlankKey(Video::id),
                                                TvMemoryPolicy.retainedWindow(TvMemoryPolicy.isTv(appContext)),
                                            ),
                                        searchContinuation = page.continuation,
                                        isLoadingMoreSearch = false,
                                    )
                                }
                            }
                        },
                        onFailure = { e ->
                            Log.e(TAG, "Channel search continuation failed", e)
                            _uiState.update { it.copy(isLoadingMoreSearch = false) }
                        },
                    )
                }
        }

        override fun onCleared() {
            MemoryPressureShed.unregister(SHED_ID)
            super.onCleared()
        }
    }
