package io.github.shivytyahoo.glidetube.ui.screens.playlists

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.account.AccountPlaylistIds
import io.github.shivytyahoo.glidetube.data.account.AccountPlaylists
import io.github.shivytyahoo.glidetube.data.account.toPlaylistInfo
import io.github.shivytyahoo.glidetube.data.engagement.LikedMediaUseCase
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.local.WatchLaterCleanup
import io.github.shivytyahoo.glidetube.data.local.dao.DownloadCollectionSummary
import io.github.shivytyahoo.glidetube.data.local.entity.DownloadCollectionKind
import io.github.shivytyahoo.glidetube.data.model.PlaylistInfo
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.music.YouTubeMusicService
import io.github.shivytyahoo.glidetube.data.playlist.playlistMove
import io.github.shivytyahoo.glidetube.data.repository.RemotePlaylistPage
import io.github.shivytyahoo.glidetube.data.repository.YouTubePlaylistRepository
import io.github.shivytyahoo.glidetube.data.repository.walkPlaylistPages
import io.github.shivytyahoo.glidetube.data.video.BackgroundDownloadQueuer
import io.github.shivytyahoo.glidetube.data.video.DownloadBatch
import io.github.shivytyahoo.glidetube.data.video.downloader.collection.CollectionSpec
import io.github.shivytyahoo.glidetube.data.video.downloader.collection.DownloadedCollections
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.ui.components.library.PlaylistSortOrder
import io.github.shivytyahoo.glidetube.ui.components.library.sortedForPlaylist
import io.github.shivytyahoo.glidetube.ui.components.shared.quickactions.QuickActionUndo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

private const val SHARING_TIMEOUT_MS = 5_000L

/**
 * One playlist page, account-only: Watch later is the account's WL, Liked videos the account's
 * LL, and every other playlist is read from (and written to) the account. Nothing is stored
 * locally; "your" playlists are the ones on the account's playlist list.
 */
@HiltViewModel
class PlaylistDetailViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val playlistRepository: YouTubePlaylistRepository,
        private val accountPlaylists: AccountPlaylists,
        private val playerPreferences: PlayerPreferences,
        private val watchLaterCleanup: WatchLaterCleanup,
        private val likedMedia: LikedMediaUseCase,
        private val downloadQueuer: BackgroundDownloadQueuer,
        private val collections: DownloadedCollections,
        savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        val playlistId: String = checkNotNull(savedStateHandle["playlistId"])
        private val sharing = SharingStarted.WhileSubscribed(stopTimeoutMillis = SHARING_TIMEOUT_MS)

        private val _uiState = MutableStateFlow(PlaylistDetailUiState())
        val uiState: StateFlow<PlaylistDetailUiState> = _uiState.asStateFlow()

        // Videos with a remove still running; only touched on the main thread.
        private val removingIds = mutableSetOf<String>()

        // Moves run one at a time on the server; rapid drags queue instead of racing.
        private val reorderMutex = Mutex()
        private var reorderGeneration = 0

        private val isTv: Boolean by lazy { TvMemoryPolicy.isTv(context) }

        // TV paging: the token for the next page, the first page (for the complete-list
        // cache once the last page lands), and how many pages have been walked.
        private var nextContinuation: String? = null
        private var firstPageForCache: RemotePlaylistPage? = null
        private var pagesWalked = 0
        private val completeMutex = Mutex()

        private val _messages = Channel<PlaylistUiMessage>(Channel.BUFFERED)
        val messages: Flow<PlaylistUiMessage> = _messages.receiveAsFlow()

        private val _isCreating = MutableStateFlow(false)
        val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

        val sortOrder: StateFlow<PlaylistSortOrder> =
            combine(
                playerPreferences.playlistSortOrder(playlistId),
                _uiState.map { it.isLocalPlaylist to it.isLikes }.distinctUntilChanged(),
            ) { stored, (isLocal, isLikes) ->
                PlaylistSortOrder
                    .fromStorageValue(stored)
                    .takeIf { it in PlaylistSortOrder.availableFor(isLocal, isLikes) } ?: PlaylistSortOrder.defaultFor(isLikes)
            }.stateIn(viewModelScope, sharing, PlaylistSortOrder.MANUAL)

        val sortedVideos: StateFlow<List<Video>> =
            combine(_uiState.map { it.videos }, sortOrder) { videos, order ->
                videos.sortedForPlaylist(order)
            }.flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, sharing, emptyList())

        /** Your account playlists, for "Add all to playlist". */
        val userCreatedPlaylists: StateFlow<List<PlaylistInfo>> =
            accountPlaylists.playlists
                .map { list -> list.map { it.toPlaylistInfo() } }
                .stateIn(viewModelScope, sharing, emptyList())

        /** This playlist as a downloaded collection, or null when it was never downloaded as one. */
        val downloadedCollection: StateFlow<DownloadCollectionSummary?> =
            collections
                .observe(
                    playlistId,
                ).stateIn(viewModelScope, sharing, null)

        /** The running or just-finished "Download all" for this playlist. */
        val downloadBatch: StateFlow<DownloadBatch?> =
            downloadQueuer.batches
                .map { it[playlistId] }
                .stateIn(viewModelScope, sharing, null)

        init {
            accountPlaylists.ensureLoaded()
            loadPlaylist()
            viewModelScope.launch {
                downloadQueuer.batches
                    .map { it[playlistId] }
                    .filterNotNull()
                    .filter { it.isFinished }
                    .collect { batch ->
                        _messages.send(
                            if (batch.queued > 0) {
                                PlaylistUiMessage(stringRes = R.string.playlist_downloads_queued, args = listOf(batch.queued, batch.total))
                            } else {
                                PlaylistUiMessage(stringRes = R.string.playlist_download_queue_empty)
                            },
                        )
                        downloadQueuer.clearBatch(playlistId)
                    }
            }
        }

        fun downloadPlaylist() {
            viewModelScope.launch {
                _uiState.first { !it.isLoading }
                // Download-all needs the whole list: on TV the remaining pages load now,
                // on demand, instead of having been walked when the page opened.
                val videos = ensureCompleteVideos()
                val state = _uiState.value
                if (videos.isEmpty()) {
                    _messages.send(PlaylistUiMessage(stringRes = R.string.ui_playlist_empty))
                    return@launch
                }
                _messages.send(
                    PlaylistUiMessage(pluralRes = R.plurals.ui_downloading_videos, count = videos.size, args = listOf(videos.size)),
                )
                val isLocal = state.isLocalPlaylist || state.isWatchLater || state.isLikes
                val spec =
                    CollectionSpec(
                        id = playlistId,
                        kind = if (isLocal) DownloadCollectionKind.LOCAL_PLAYLIST else DownloadCollectionKind.VIDEO_PLAYLIST,
                        title = state.playlistName,
                        author = state.ownerName,
                        thumbnailUrl = state.thumbnailUrl.ifBlank { videos.first().thumbnailUrl },
                    )
                downloadQueuer.queueCollection(spec, videos, complete = isLocal || nextContinuation == null)
            }
        }

        fun setSortOrder(order: PlaylistSortOrder) {
            viewModelScope.launch {
                playerPreferences.setPlaylistSortOrder(playlistId, order.storageValue)
            }
        }

        fun retry() {
            nextContinuation = null
            firstPageForCache = null
            pagesWalked = 0
            _uiState.update { it.copy(isLoading = true, errorMessage = null, hasMorePages = false) }
            loadPlaylist()
        }

        /** The next page, asked for by scrolling near the end (TV page-on-scroll). */
        fun loadMore() {
            val continuation = nextContinuation ?: return
            if (_uiState.value.isLoadingMore || _uiState.value.isLoading) return
            _uiState.update { it.copy(isLoadingMore = true) }
            viewModelScope.launch {
                val page = playlistRepository.nextPage(playlistId, continuation)
                if (page == null) {
                    // A failed page ends paging with the partial list usable, the same
                    // outcome the eager walk had; reopening retries from the first page.
                    nextContinuation = null
                    _uiState.update { it.copy(isLoadingMore = false, hasMorePages = false) }
                    return@launch
                }
                pagesWalked++
                nextContinuation = page.second
                val appended = (_uiState.value.videos + page.first).distinctBy { it.id }
                _uiState.update {
                    it.copy(
                        videos = appended,
                        isLoadingMore = false,
                        hasMorePages = page.second != null,
                    )
                }
                if (_uiState.value.isWatchLater) sweepWatched(page.first)
                if (page.second == null) finishPaging(appended)
            }
        }

        /**
         * Every video, walking the remaining pages now. Play-all, shuffle, the queue,
         * download-all and add-all call this when the user asks for the whole list, so
         * opening the page on TV never walks thousands of videos up front.
         */
        suspend fun ensureCompleteVideos(): List<Video> =
            completeMutex.withLock {
                val continuation = nextContinuation ?: return@withLock _uiState.value.videos
                _uiState.update { it.copy(isLoadingMore = true) }
                val walk =
                    walkPlaylistPages(
                        firstVideos = _uiState.value.videos,
                        firstToken = continuation,
                        maxPages = (YouTubePlaylistRepository.PAGE_LIMIT - pagesWalked).coerceAtLeast(1),
                        nextPage = { playlistRepository.nextPage(playlistId, it) },
                        onPage = { videos -> _uiState.update { it.copy(videos = videos) } },
                    )
                nextContinuation = null
                _uiState.update {
                    it.copy(videos = walk.videos, isLoadingMore = false, hasMorePages = false)
                }
                if (walk.finished) finishPaging(walk.videos)
                walk.videos
            }

        private fun finishPaging(videos: List<Video>) {
            val first = firstPageForCache
            if (first != null) {
                playlistRepository.rememberComplete(playlistId, first.copy(videos = videos))
                _uiState.update { it.copy(hidesUnavailable = first.hidesUnavailable(videos.size)) }
            }
            if (_uiState.value.isWatchLater || _uiState.value.isLikes) {
                accountPlaylists.updateEntry(
                    playlistId,
                    videos.size,
                    videos.firstOrNull()?.thumbnailUrl.orEmpty(),
                )
            }
        }

        /** Saves this playlist to the account's library. */
        fun saveToLibrary() {
            viewModelScope.launch {
                val result = if (YouTube.isSignedIn()) YouTube.likePlaylist(playlistId, true, params = _uiState.value.likeParams) else null
                // A failed save used to end in silence: no toast, no state
                // change, and the user tapping again saw nothing happen.
                if (result?.isFailure != false) {
                    _messages.send(PlaylistUiMessage(stringRes = R.string.failed_to_save_to_library))
                    return@launch
                }
                accountPlaylists.markSaved(playlistId)
                _uiState.update { it.copy(isLocalPlaylist = true, isSaved = true) }
                accountPlaylists.refresh(force = true)
                val saved =
                    if (_uiState.value.isFromMusic) {
                        R.string.toast_saved_playlist_to_music_library
                    } else {
                        R.string.ui_playlist_saved_to_library
                    }
                _messages.send(PlaylistUiMessage(stringRes = saved))
            }
        }

        /** Takes this playlist out of the account's library. */
        fun unsaveFromLibrary() {
            viewModelScope.launch {
                // The page carries no Save button: YouTube renders none for
                // your own playlists, and the server answers removelike with
                // 403 "does not have permission" (report 24). Nothing to call.
                if (_uiState.value.hasSaveButton == false) {
                    accountPlaylists.markSaved(playlistId)
                    _uiState.update { it.copy(isLocalPlaylist = true, isSaved = true) }
                    _messages.send(PlaylistUiMessage(stringRes = R.string.ui_playlist_still_in_library))
                    return@launch
                }
                val result =
                    if (YouTube.isSignedIn()) {
                        YouTube.likePlaylist(
                            playlistId,
                            false,
                            params = _uiState.value.removeLikeParams,
                        )
                    } else {
                        null
                    }
                // A failed unlike leaves the playlist saved: the old code toasted
                // "removed" either way, and the merge kept the row regardless.
                if (result?.isFailure != false) {
                    _messages.send(PlaylistUiMessage(stringRes = R.string.ui_playlist_unsave_failed))
                    return@launch
                }
                accountPlaylists.markUnsaved(playlistId)
                accountPlaylists.refresh(force = true)
                if (accountPlaylists.playlists.value.any { it.id == playlistId }) {
                    // The server kept listing it after a successful unlike: an own
                    // playlist stays in the library by ownership — only Delete
                    // removes it. Put the bookmark back instead of lying.
                    accountPlaylists.markSaved(playlistId)
                    _uiState.update { it.copy(isLocalPlaylist = true, isSaved = true) }
                    _messages.send(PlaylistUiMessage(stringRes = R.string.ui_playlist_still_in_library))
                } else {
                    _uiState.update { it.copy(isLocalPlaylist = false, isSaved = false) }
                    _messages.send(PlaylistUiMessage(stringRes = R.string.ui_playlist_removed_from_library))
                }
            }
        }

        fun removeVideo(videoId: String) = removeVideos(setOf(videoId))

        fun removeVideos(videoIds: Set<String>) {
            if (videoIds.isEmpty()) return
            if (_uiState.value.isLikes) {
                unlikeVideos(videoIds)
                return
            }
            // A second tap while a video's remove is still running would race it against
            // a stale page (report 16: one tap, then 200, two 400s and noSetVideoId).
            val fresh = videoIds.filter { removingIds.add(it) }
            if (fresh.isEmpty()) return
            viewModelScope.launch {
                // Rows whose remove never confirmed (the server refused, or the call
                // was cut short by leaving the page — report 17: the third diwali
                // remove was cancelled mid-flight) come back here, so the list never
                // lies about what the server still holds.
                val succeededIds = mutableSetOf<String>()
                var removed: List<Video> = emptyList()
                var before: List<Video> = emptyList()
                try {
                    removed = _uiState.value.videos.filter { it.id in fresh }
                    if (removed.isEmpty()) return@launch
                    // Rows vanish at once: the server round trip takes ~1s, and a row
                    // that stays visible that long gets tapped again.
                    before = _uiState.value.videos
                    _uiState.update { state -> state.copy(videos = state.videos.filterNot { it.id in fresh }) }
                    // One request for the whole selection: one call per video let
                    // the server refuse the later edits, so only the first left.
                    succeededIds += playlistRepository.removeVideos(playlistId, removed.map { it.id }.toSet())
                    val succeeded = removed.filter { it.id in succeededIds }
                    if (succeeded.isEmpty()) return@launch
                    _messages.send(
                        PlaylistUiMessage(
                            pluralRes = R.plurals.playlist_videos_removed,
                            count = succeeded.size,
                            args = listOf(succeeded.size),
                            undo = QuickActionUndo.PlaylistRemoval(playlistId = playlistId, videos = succeeded),
                        ),
                    )
                    // The Library card keeps the old count and thumbnail until the
                    // account list is re-read (report 17: diwali showed "3 videos"
                    // outside after all three were removed inside).
                    accountPlaylists.refresh(force = true)
                } finally {
                    removingIds.removeAll(fresh)
                    val unconfirmed = removed.filter { it.id !in succeededIds }
                    if (unconfirmed.isNotEmpty()) {
                        val unconfirmedIds = unconfirmed.map { it.id }.toSet()
                        _uiState.update { state ->
                            val restored = state.videos.toMutableList()
                            before.forEachIndexed { index, video ->
                                if (video.id in unconfirmedIds && restored.none { it.id == video.id }) {
                                    restored.add(index.coerceAtMost(restored.size), video)
                                }
                            }
                            state.copy(videos = restored)
                        }
                    }
                    if (succeededIds.isNotEmpty()) {
                        val remaining = _uiState.value.videos
                        accountPlaylists.updateEntry(
                            playlistId,
                            videoCount = remaining.size,
                            thumbnailUrl = remaining.firstOrNull()?.thumbnailUrl.orEmpty(),
                        )
                    }
                }
            }
        }

        private fun unlikeVideos(videoIds: Set<String>) {
            viewModelScope.launch {
                val infos =
                    _uiState.value.videos
                        .filter { it.id in videoIds }
                        .map {
                            io.github.shivytyahoo.glidetube.data.local.LikedVideoInfo(
                                videoId = it.id,
                                title = it.title,
                                thumbnail = it.thumbnailUrl,
                                channelName = it.channelName,
                                channelId = it.channelId.takeIf(String::isNotBlank),
                                durationSeconds = it.duration,
                                isMusic = it.isMusic,
                            )
                        }
                val removed = likedMedia.unlike(infos)
                if (removed.isEmpty()) return@launch
                _uiState.update { state -> state.copy(videos = state.videos.filterNot { it.id in videoIds }) }
                _messages.send(
                    PlaylistUiMessage(
                        pluralRes = R.plurals.liked_videos_removed,
                        count = removed.size,
                        args = listOf(removed.size),
                        undo = QuickActionUndo.Unlike(removed),
                    ),
                )
            }
        }

        /**
         * [orderedKeys] are playlistSetVideoIds (falling back to video id where the
         * server sent none): the same video can sit in a playlist twice, and keying
         * by video id made such a list impossible to reorder at all.
         */
        fun reorderVideos(orderedKeys: List<String>) {
            val current = _uiState.value.videos

            fun Video.key() = playlistSetVideoId ?: id
            val move = playlistMove(current.map { it.key() }, orderedKeys) ?: return
            val moved = current.firstOrNull { it.key() == move.first } ?: return
            val setVideoId = moved.playlistSetVideoId ?: return
            val successorSetVideoId =
                move.second?.let { successorKey ->
                    current.firstOrNull { it.key() == successorKey }?.playlistSetVideoId ?: return
                }
            val byKey = current.associateBy { it.key() }
            val reordered = orderedKeys.mapNotNull { byKey[it] }
            if (reordered.size != current.size) return
            _uiState.update { it.copy(videos = reordered) }
            val generation = ++reorderGeneration
            viewModelScope.launch {
                reorderMutex.withLock {
                    val result = YouTube.movePlaylistVideo(playlistId, setVideoId, successorSetVideoId)
                    if (result.isFailure) {
                        // The server refused: put the list back rather than show an order
                        // it does not hold — unless a newer drag already built on this
                        // one, whose optimistic order a blind revert would clobber.
                        if (generation == reorderGeneration) {
                            _uiState.update { it.copy(videos = current) }
                        }
                        playlistRepository.invalidateComplete(playlistId)
                        _messages.send(PlaylistUiMessage(stringRes = R.string.playlist_reorder_failed))
                    } else {
                        playlistRepository.invalidateComplete(playlistId)
                    }
                }
            }
        }

        /** Renames only: the account API has no description edit, so the dialog hides that field. */
        fun updatePlaylist(name: String) {
            val previousName = _uiState.value.playlistName
            _uiState.update { it.copy(playlistName = name) }
            viewModelScope.launch {
                if (YouTube.renamePlaylist(playlistId, name).isSuccess) {
                    accountPlaylists.refresh(force = true)
                } else {
                    _uiState.update { it.copy(playlistName = previousName) }
                    _messages.send(PlaylistUiMessage(stringRes = R.string.toast_failed_to_rename_playlist))
                }
            }
        }

        fun deletePlaylist() {
            viewModelScope.launch {
                // The tombstone goes first and the server call follows: the
                // playlist vanishes the moment Delete is tapped, instead of
                // lingering in the list for the whole round trip. A refused
                // delete puts it back, so a failure never looks like success.
                accountPlaylists.removePlaylist(playlistId)
                if (YouTube.deletePlaylist(playlistId).isSuccess) {
                    accountPlaylists.refresh(force = true)
                } else {
                    accountPlaylists.unremovePlaylist(playlistId)
                    accountPlaylists.refresh(force = true)
                    _messages.send(PlaylistUiMessage(stringRes = R.string.toast_failed_to_delete_playlist))
                }
            }
        }

        fun mergeIntoPlaylist(targetPlaylistId: String) {
            viewModelScope.launch {
                val targetName =
                    userCreatedPlaylists.value
                        .firstOrNull { it.id == targetPlaylistId }
                        ?.name
                        .orEmpty()
                _messages.send(mergeVideosIntoPlaylist(playlistRepository, ensureCompleteVideos(), targetPlaylistId, targetName))
            }
        }

        /** Makes an account playlist and copies every video here onto it. */
        fun createAndMerge(
            name: String,
            onDone: () -> Unit = {},
        ) {
            if (_isCreating.value) return
            _isCreating.value = true
            viewModelScope.launch {
                try {
                    _messages.send(createVideoPlaylistAndMerge(accountPlaylists, ensureCompleteVideos(), name))
                    accountPlaylists.refresh(force = true)
                } finally {
                    _isCreating.value = false
                    onDone()
                }
            }
        }

        private fun loadPlaylist() {
            viewModelScope.launch {
                when (playlistId) {
                    AccountPlaylistIds.WATCH_LATER -> loadSpecial(isWatchLater = true)
                    AccountPlaylistIds.LIKED_VIDEOS -> loadSpecial(isWatchLater = false)
                    else -> loadRemotePlaylist()
                }
            }
        }

        /** Watch later and Liked videos: the account's own lists, with their built-in names. */
        private suspend fun loadSpecial(isWatchLater: Boolean) {
            _uiState.update {
                it.copy(
                    playlistName =
                        context.getString(
                            if (isWatchLater) R.string.watch_later else R.string.liked_videos_playlist,
                        ),
                    description = "",
                    isPrivate = true,
                    isLocalPlaylist = true,
                    isSaved = false,
                    isWatchLater = isWatchLater,
                    isLikes = !isWatchLater,
                    isLoading = true,
                    errorMessage = null,
                )
            }
            if (isTv) {
                loadSpecialFirstPage(isWatchLater)
                return
            }
            val videos = playlistRepository.complete(playlistId)?.videos
            if (videos == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (YouTube.isSignedIn()) context.getString(R.string.playlist_load_failed) else null,
                    )
                }
                return
            }
            _uiState.update {
                it.copy(
                    videos = videos,
                    thumbnailUrl = videos.firstOrNull()?.thumbnailUrl.orEmpty(),
                    isLoading = false,
                )
            }
            if (isWatchLater) sweepWatched(videos)
            // The page's own rows are the truth for this list: the aggregation
            // can carry a stale 0 for it, which is what the card showed.
            accountPlaylists.updateEntry(
                playlistId,
                _uiState.value.videos.size,
                _uiState.value.videos
                    .firstOrNull()
                    ?.thumbnailUrl
                    .orEmpty(),
            )
        }

        /** Watch later / Liked on TV: first page now, the rest on scroll. */
        private suspend fun loadSpecialFirstPage(isWatchLater: Boolean) {
            val page = playlistRepository.cachedComplete(playlistId) ?: playlistRepository.firstPage(playlistId)
            if (page == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (YouTube.isSignedIn()) context.getString(R.string.playlist_load_failed) else null,
                    )
                }
                return
            }
            firstPageForCache = page
            nextContinuation = page.continuation
            pagesWalked = 1
            _uiState.update {
                it.copy(
                    videos = page.videos,
                    thumbnailUrl =
                        page.thumbnailUrl.ifBlank {
                            page.videos
                                .firstOrNull()
                                ?.thumbnailUrl
                                .orEmpty()
                        },
                    isLoading = false,
                    hasMorePages = page.continuation != null,
                    hidesUnavailable = page.continuation == null && page.hidesUnavailable(),
                )
            }
            if (isWatchLater) sweepWatched(page.videos)
            accountPlaylists.updateEntry(
                playlistId,
                page.videoCount ?: _uiState.value.videos.size,
                _uiState.value.videos
                    .firstOrNull()
                    ?.thumbnailUrl
                    .orEmpty(),
            )
            if (page.continuation == null) finishPaging(_uiState.value.videos)
        }

        private suspend fun sweepWatched(videos: List<Video>) {
            val removed = watchLaterCleanup.sweep(videos)
            if (removed.isEmpty()) return
            _uiState.update { state -> state.copy(videos = state.videos.filterNot { video -> removed.any { it.id == video.id } }) }
            _messages.send(
                PlaylistUiMessage(
                    pluralRes = R.plurals.watch_later_watched_removed,
                    count = removed.size,
                    args = listOf(removed.size),
                    undo = QuickActionUndo.PlaylistRemoval(playlistId = playlistId, videos = removed),
                ),
            )
        }

        private suspend fun loadRemotePlaylist() {
            val page = playlistRepository.cachedComplete(playlistId) ?: playlistRepository.firstPage(playlistId)
            if (page != null) {
                val inLibrary = accountPlaylists.playlists.value.any { it.id == playlistId }
                _uiState.update {
                    it.copy(
                        playlistName = page.title,
                        ownerName = page.ownerName,
                        isCourse = page.isCourse,
                        description = page.description,
                        isPrivate = false,
                        videos = page.videos,
                        thumbnailUrl = page.thumbnailUrl,
                        isLocalPlaylist = inLibrary,
                        isSaved = inLibrary,
                        likeParams = page.likeParams,
                        removeLikeParams = page.removeLikeParams,
                        hasSaveButton = page.likeParams != null || page.removeLikeParams != null,
                        isWatchLater = false,
                        isLoading = false,
                        // On TV the rest loads on scroll; walking every page here
                        // retained thousands of videos before the user asked for them.
                        isLoadingMore = page.continuation != null && !isTv,
                        hasMorePages = page.continuation != null && isTv,
                        hidesUnavailable = page.continuation == null && page.hidesUnavailable(),
                        errorMessage = null,
                    )
                }
                // The page's own count is the truth for this playlist: the
                // aggregation can carry a stale 0 for it, which is what the
                // Library card showed while the page listed videos.
                accountPlaylists.updateEntry(playlistId, page.videoCount ?: page.videos.size, page.thumbnailUrl)
                if (isTv && page.continuation != null) {
                    firstPageForCache = page
                    nextContinuation = page.continuation
                    pagesWalked = 1
                } else {
                    page.continuation?.let { loadRemainingPages(page, it) }
                }
                return
            }

            val musicDetails = runCatching { YouTubeMusicService.fetchPlaylistDetails(playlistId) }.getOrNull()
            if (musicDetails != null) {
                _uiState.update {
                    it.copy(
                        playlistName = musicDetails.title,
                        ownerName = musicDetails.author.takeIf(String::isNotBlank),
                        description = musicDetails.description.orEmpty(),
                        isPrivate = false,
                        videos = musicDetails.tracks.map { track -> track.toPlaylistVideo() },
                        thumbnailUrl = musicDetails.thumbnailUrl,
                        isLocalPlaylist = false,
                        isSaved = false,
                        isFromMusic = true,
                        isWatchLater = false,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
                return
            }

            collections.offline(playlistId)?.let { offline ->
                _uiState.update {
                    it.copy(
                        playlistName = offline.collection.title,
                        ownerName = offline.collection.author.takeIf(String::isNotBlank),
                        videos = offline.videos,
                        thumbnailUrl = offline.collection.thumbnailUrl,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
                return
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = context.getString(R.string.playlist_load_failed),
                )
            }
        }

        /** Appends the pages after the first as they arrive, so the list is usable while it grows. */
        private suspend fun loadRemainingPages(
            first: RemotePlaylistPage,
            firstToken: String,
        ) {
            val walk =
                walkPlaylistPages(
                    firstVideos = first.videos,
                    firstToken = firstToken,
                    maxPages = YouTubePlaylistRepository.PAGE_LIMIT,
                    nextPage = { playlistRepository.nextPage(playlistId, it) },
                    onPage = { videos -> _uiState.update { it.copy(videos = videos) } },
                )
            _uiState.update {
                it.copy(isLoadingMore = false, hidesUnavailable = walk.finished && first.hidesUnavailable(walk.videos.size))
            }
            if (walk.finished) playlistRepository.rememberComplete(playlistId, first.copy(videos = walk.videos))
        }
    }

private fun io.github.shivytyahoo.glidetube.data.music.model.MusicTrack.toPlaylistVideo(): Video =
    Video(
        id = videoId,
        title = title,
        channelName = artist,
        channelId = channelId,
        thumbnailUrl = thumbnailUrl,
        duration = duration,
        viewCount = views,
        uploadDate = "",
        isMusic = true,
    )
