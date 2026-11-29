package io.github.shivytyahoo.glidetube.ui.screens.car

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.repository.YouTubeRepository
import io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One page of video search results for the car screen; no pagination in the test build. */
internal sealed interface CarVideoSearchState {
    data object Idle : CarVideoSearchState

    data object Loading : CarVideoSearchState

    data class Results(
        val videos: List<Video>,
    ) : CarVideoSearchState

    data object Error : CarVideoSearchState
}

/**
 * State for the car video screen: the safety notice, the video search and the video on screen.
 * Playback itself runs through [VideoPlayerViewModel] in the activity, over the shared
 * [EnhancedPlayerManager], so the phone and the car play the same video.
 */
@HiltViewModel
internal class CarVideoViewModel
    @Inject
    constructor(
        private val repository: YouTubeRepository,
        private val playerManager: EnhancedPlayerManager,
        private val preferences: PlayerPreferences,
    ) : ViewModel() {
        val playerState: StateFlow<EnhancedPlayerState> = playerManager.playerState

        // Null while the stored acknowledgement loads, so the notice never flashes
        // on a later launch before the stored value arrives.
        private val _noticeAcknowledged = MutableStateFlow<Boolean?>(null)
        val noticeAcknowledged: StateFlow<Boolean?> = _noticeAcknowledged.asStateFlow()

        private val _query = MutableStateFlow("")
        val query: StateFlow<String> = _query.asStateFlow()

        private val _searchState = MutableStateFlow<CarVideoSearchState>(CarVideoSearchState.Idle)
        val searchState: StateFlow<CarVideoSearchState> = _searchState.asStateFlow()

        private val _currentVideo = MutableStateFlow<Video?>(null)
        val currentVideo: StateFlow<Video?> = _currentVideo.asStateFlow()

        init {
            viewModelScope.launch {
                preferences.carVideoNoticeAcknowledged.collect { _noticeAcknowledged.value = it }
            }
        }

        fun acknowledgeNotice() {
            _noticeAcknowledged.value = true
            viewModelScope.launch {
                preferences.setCarVideoNoticeAcknowledged(true)
            }
        }

        fun onQueryChange(value: String) {
            _query.value = value
        }

        fun search() {
            val query = _query.value.trim()
            if (query.isEmpty()) return
            _searchState.value = CarVideoSearchState.Loading
            viewModelScope.launch {
                repository
                    .searchVideoPage(query)
                    .onSuccess { (videos, _) ->
                        _searchState.value = CarVideoSearchState.Results(videos)
                    }.onFailure {
                        _searchState.value = CarVideoSearchState.Error
                    }
            }
        }

        fun selectVideo(video: Video) {
            _currentVideo.value = video
        }

        fun backToSearch() {
            _currentVideo.value = null
        }

        fun togglePlayPause() {
            if (playerManager.playerState.value.isPlaying) playerManager.pause() else playerManager.play()
        }

        fun seekTo(positionMs: Long) {
            playerManager.seekTo(positionMs)
        }

        fun currentPositionMs(): Long = playerManager.getCurrentPosition()

        fun durationMs(): Long = playerManager.getDuration()
    }
