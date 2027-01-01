package io.github.shivytyahoo.glidetube.ui.tv.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.HomeFeedColumns
import io.github.shivytyahoo.glidetube.data.local.SearchFilter
import io.github.shivytyahoo.glidetube.data.local.availableWith
import io.github.shivytyahoo.glidetube.data.model.Channel
import io.github.shivytyahoo.glidetube.data.model.Playlist
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.music.model.MusicTrack
import io.github.shivytyahoo.glidetube.data.shorts.queue.ShortsQueueSource
import io.github.shivytyahoo.glidetube.innertube.pages.MoodAndGenres
import io.github.shivytyahoo.glidetube.ui.OnTabReselected
import io.github.shivytyahoo.glidetube.ui.components.search.SearchFilterDialog
import io.github.shivytyahoo.glidetube.ui.components.search.SearchSuggestionsPanel
import io.github.shivytyahoo.glidetube.ui.components.search.SearchTopBarActions
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideConnectedToggleGroup
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSearchField
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideToggleOption
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaKind
import io.github.shivytyahoo.glidetube.ui.components.shared.quickactions.sharedQuickActionsViewModel
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicSearchBody
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicSearchViewModel
import io.github.shivytyahoo.glidetube.ui.screens.search.SearchResultsBody
import io.github.shivytyahoo.glidetube.ui.screens.search.SearchViewModel
import io.github.shivytyahoo.glidetube.ui.screens.search.rememberSearchState
import io.github.shivytyahoo.glidetube.ui.screens.search.rememberSearchSubmitter
import io.github.shivytyahoo.glidetube.ui.tv.components.TvIconButton
import io.github.shivytyahoo.glidetube.ui.tv.components.TvLetterKeyboard
import io.github.shivytyahoo.glidetube.ui.tv.components.TvScreenFrame
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

private val KindSelectorWidth = 320.dp

/**
 * TV search: the query, voice search and the Videos and Music switch across the top, the
 * letter keyboard and suggestions while typing, and the results under them. The system
 * keyboard is opt-in only — OK on the field raises it — and never appears on entry, on
 * submit, or on returning from a result. Both kinds read the one query, so switching
 * kind keeps what was typed.
 */
@Composable
fun TvSearchScreen(
    viewModel: SearchViewModel,
    onVideoClick: (Video) -> Unit,
    onShortsQueue: (ShortsQueueSource) -> Unit,
    shortsEnabled: Boolean,
    onChannelClick: (Channel) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>, String?) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenMusicPlaylist: (String) -> Unit,
    onOpenMood: (MoodAndGenres.Item) -> Unit,
    onOpenMoods: () -> Unit,
    initialKind: MediaKind = MediaKind.Videos,
    initialQuery: String = "",
    modifier: Modifier = Modifier,
    musicViewModel: MusicSearchViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val dimens = LocalTvDimens.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    val uiState by viewModel.uiState.collectAsState()
    val musicUiState by musicViewModel.uiState.collectAsState()
    val musicQuery by musicViewModel.query.collectAsState()
    val state = rememberSearchState(viewModel)
    val quickActions = sharedQuickActionsViewModel()
    val submitVideo = rememberSearchSubmitter(viewModel, state, quickActions)
    val pagingItems = viewModel.searchResults.collectAsLazyPagingItems()
    val gridState = rememberLazyGridState()
    // The kind is keyed to the entry point: arriving from Music starts on Music, arriving from
    // the rail starts on Videos, and a kind the user picked by hand is kept while the entry
    // point does not change.
    var kind by rememberSaveable(initialKind) { mutableStateOf(initialKind) }
    val text = state.textFieldState
    val kinds = MediaKind.entries.map { GlideToggleOption(it, stringResource(it.labelRes), it.icon) }

    // Music typing is its own state: the video search's typing flag says nothing about
    // whether the music keyboard should be up.
    var musicTyping by rememberSaveable(initialKind) {
        mutableStateOf(initialKind == MediaKind.Music && initialQuery.isBlank())
    }
    var showFilters by remember { mutableStateOf(false) }
    // Submitting (typed, suggestion, history or voice) lands the remote on the results'
    // first stop, the filter bar, instead of leaving it on the field or the keyboard.
    val resultsFocus = remember { FocusRequester() }
    var focusResultsPending by remember { mutableStateOf(false) }

    // As on the phone: a query edited over finished results goes back to those results first.
    BackHandler(enabled = kind != MediaKind.Music && state.isTyping && uiState.query.isNotBlank()) { state.stopTyping() }
    BackHandler(enabled = kind == MediaKind.Music && musicTyping && musicQuery.isNotBlank()) {
        musicTyping = false
    }

    // Rail reselect scrolls back to the top and refreshes, as tapping Search again does
    // on the phone.
    OnTabReselected("search") {
        gridState.scrollToItem(0)
        pagingItems.refresh()
    }

    fun submit() {
        softwareKeyboard?.hide()
        val query = text.text.toString()
        if (kind == MediaKind.Music) {
            musicTyping = false
            musicViewModel.performSearch(query)
        } else {
            submitVideo(query, uiState.filters)
            if (query.isNotBlank()) focusResultsPending = true
        }
    }

    fun submitPicked(
        query: String,
        filters: SearchFilter,
    ) {
        softwareKeyboard?.hide()
        submitVideo(query, filters)
        if (query.isNotBlank()) focusResultsPending = true
    }

    fun clearQuery() {
        text.clearText()
        if (kind == MediaKind.Music) {
            musicViewModel.clearSearch()
            musicTyping = true
        }
    }

    // A history or suggestion pick inside the music body sets the music query directly;
    // mirror it into the shared field and drop the keyboard, or the two diverge.
    fun onMusicPicked() {
        val picked = musicViewModel.query.value
        if (picked.isNotBlank() && text.text.toString() != picked) {
            text.setTextAndPlaceCursorAtEnd(picked)
        }
        musicTyping = false
        softwareKeyboard?.hide()
    }

    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Entry and return-from-a-result share this effect: with results already up,
        // focus goes back to them; with none, to the field. The system keyboard is
        // never raised here — typing is the letter keyboard, and OK on the field is
        // the deliberate way to ask for the system one.
        if (uiState.query.isNotBlank() && !state.isTyping) {
            focusResultsPending = true
        } else {
            runCatching { fieldFocus.requestFocus() }
        }
    }
    LaunchedEffect(focusResultsPending, state.isTyping, uiState.query) {
        if (!focusResultsPending || state.isTyping || uiState.query.isBlank()) return@LaunchedEffect
        repeat(RESULTS_FOCUS_ATTEMPTS) {
            if (runCatching { resultsFocus.requestFocus() }.getOrDefault(false)) {
                focusResultsPending = false
                return@LaunchedEffect
            }
            delay(RESULTS_FOCUS_RETRY_MS)
        }
        focusResultsPending = false
    }

    // A query carried in from elsewhere (a hashtag tap, a search link) runs once, exactly
    // like a typed search. The flag is keyed to the query, so a second carried query runs too.
    var initialQueryConsumed by rememberSaveable(initialQuery) { mutableStateOf(false) }
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank() && !initialQueryConsumed) {
            initialQueryConsumed = true
            text.setTextAndPlaceCursorAtEnd(initialQuery)
            submit()
        }
    }

    LaunchedEffect(state) {
        snapshotFlow { text.text.toString() }
            .drop(1)
            .collect(musicViewModel::onQueryChange)
    }

    // Voice search runs the platform recognizer in-process. The activity route this used
    // before opens the TV's "Speak to search" overlay, which on this TV takes focus,
    // shows nothing typeable and hears nothing — while the same TV's recognizer service
    // works fine for every other app. Listening state lives on the mic button itself.
    var listening by remember { mutableStateOf(false) }
    val recognizerHolder = remember { arrayOfNulls<SpeechRecognizer>(1) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { recognizerHolder[0]?.destroy() }
            recognizerHolder[0] = null
        }
    }

    fun beginListening() {
        runCatching { recognizerHolder[0]?.destroy() }
        val recognizer =
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }
                .onFailure {
                    Toast
                        .makeText(context, R.string.voice_search_unavailable_tv, Toast.LENGTH_LONG)
                        .show()
                }.getOrNull() ?: return
        recognizerHolder[0] = recognizer
        recognizer.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    listening = false
                }

                override fun onError(error: Int) {
                    listening = false
                    if (
                        error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        Toast
                            .makeText(context, R.string.voice_search_unavailable_tv, Toast.LENGTH_LONG)
                            .show()
                    }
                }

                override fun onResults(results: Bundle?) {
                    listening = false
                    results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.takeIf(String::isNotBlank)
                        ?.let { spoken ->
                            text.setTextAndPlaceCursorAtEnd(spoken)
                            submit()
                        }
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit

                override fun onEvent(
                    eventType: Int,
                    params: Bundle?,
                ) = Unit
            },
        )
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
        listening = true
        runCatching { recognizer.startListening(intent) }
            .onFailure { listening = false }
    }

    val micPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                beginListening()
            } else {
                Toast
                    .makeText(context, R.string.voice_search_unavailable_tv, Toast.LENGTH_LONG)
                    .show()
            }
        }

    fun onMicClick() {
        when {
            listening -> {
                runCatching { recognizerHolder[0]?.stopListening() }
                listening = false
            }

            !SpeechRecognizer.isRecognitionAvailable(context) -> {
                Toast
                    .makeText(context, R.string.voice_search_unavailable_tv, Toast.LENGTH_LONG)
                    .show()
                runCatching { fieldFocus.requestFocus() }
            }

            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED -> {
                beginListening()
            }

            else -> {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    TvScreenFrame(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                // At 640 dp wide the fixed 320 dp kind switch starved the field; it shrinks
                // with the panel so the query stays readable.
                val kindSelectorWidth = if (maxWidth < 760.dp) 216.dp else KindSelectorWidth
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SearchBarHorizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlideSearchField(
                        state = text,
                        placeholder = stringResource(R.string.search_videos_channels_placeholder),
                        onSearch = { submit() },
                        modifier =
                            Modifier
                                .weight(1f)
                                .onPreviewKeyEvent { event ->
                                    // Focus alone must not reopen typing on TV: the shell hands
                                    // focus back to this field whenever the content under it
                                    // loses focus (a submitted search included), and reading that
                                    // as "start typing" bounced every attempt to open a result
                                    // straight back to the keyboard. OK on the field is the
                                    // deliberate way back into typing.
                                    if (
                                        event.key == Key.DirectionCenter &&
                                        event.type == KeyEventType.KeyUp &&
                                        !(if (kind == MediaKind.Music) musicTyping else state.isTyping)
                                    ) {
                                        if (kind == MediaKind.Music) musicTyping = true else state.startTyping()
                                        true
                                    } else {
                                        false
                                    }
                                },
                        focusRequester = fieldFocus,
                    )
                    TvIconButton(
                        icon = Icons.Rounded.Mic,
                        contentDescription = stringResource(R.string.voice_search_cd),
                        active = listening,
                        onClick = { onMicClick() },
                    )
                    if (kind != MediaKind.Music && uiState.query.isNotBlank() && !state.isTyping) {
                        SearchTopBarActions(
                            activeFilterCount = uiState.filters.activeCount,
                            isGridMode = false,
                            onOpenFilters = { showFilters = true },
                            onToggleGridMode = {},
                            showGridToggle = false,
                        )
                    }
                    GlideConnectedToggleGroup(
                        options = kinds,
                        selected = kind,
                        onSelected = { picked ->
                            kind = picked
                            if (picked == MediaKind.Music) {
                                // Keep what was typed: hand the field to music, and show the
                                // keyboard unless those exact results are already up.
                                musicViewModel.onQueryChange(text.text.toString())
                                musicTyping =
                                    !musicUiState.isSearching ||
                                    text.text.toString() != musicViewModel.query.value
                            } else if (text.text.toString() != uiState.query) {
                                state.startTyping()
                            }
                        },
                        modifier = Modifier.width(kindSelectorWidth),
                    )
                }
            }
            // Typing on a TV cannot rest on the system keyboard: some TVs never raise it for
            // a remote-focused field (this one included — two builds of focus fixes did not
            // move it). While typing, the left half is the app's own letter grid, driven
            // entirely by the remote; the system keyboard, where a TV does raise it, is a
            // bonus on top, never the only way in.
            val typing = if (kind == MediaKind.Music) musicTyping else uiState.query.isBlank() || state.isTyping
            if (kind == MediaKind.Music) {
                if (typing) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(start = 16.dp, top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        TvLetterKeyboard(
                            modifier = Modifier.fillMaxWidth(0.52f),
                            onKey = { ch -> text.setTextAndPlaceCursorAtEnd(text.text.toString() + ch) },
                            onSpace = { text.setTextAndPlaceCursorAtEnd(text.text.toString() + " ") },
                            onBackspace = {
                                val current = text.text.toString()
                                if (current.isNotEmpty()) {
                                    text.setTextAndPlaceCursorAtEnd(current.dropLast(1))
                                }
                            },
                            onClear = { clearQuery() },
                            onSubmit = { submit() },
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            MusicSearchBody(
                                viewModel = musicViewModel,
                                onTrackClick = onPlayTrack,
                                onAlbumClick = onOpenAlbum,
                                onArtistClick = onOpenArtist,
                                onChannelClick = onOpenChannel,
                                onPlaylistClick = onOpenMusicPlaylist,
                                onMoodClick = onOpenMood,
                                onMoodsSeeAll = onOpenMoods,
                                dismissSearchInput = { onMusicPicked() },
                                onSuggestionPicked = { onMusicPicked() },
                            )
                        }
                    }
                } else {
                    MusicSearchBody(
                        viewModel = musicViewModel,
                        onTrackClick = onPlayTrack,
                        onAlbumClick = onOpenAlbum,
                        onArtistClick = onOpenArtist,
                        onChannelClick = onOpenChannel,
                        onPlaylistClick = onOpenMusicPlaylist,
                        onMoodClick = onOpenMood,
                        onMoodsSeeAll = onOpenMoods,
                        dismissSearchInput = { onMusicPicked() },
                        onSuggestionPicked = { onMusicPicked() },
                    )
                }
            } else if (typing) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 16.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    TvLetterKeyboard(
                        modifier = Modifier.fillMaxWidth(0.52f),
                        onKey = { ch -> text.setTextAndPlaceCursorAtEnd(text.text.toString() + ch) },
                        onSpace = { text.setTextAndPlaceCursorAtEnd(text.text.toString() + " ") },
                        onBackspace = {
                            val current = text.text.toString()
                            if (current.isNotEmpty()) {
                                text.setTextAndPlaceCursorAtEnd(current.dropLast(1))
                            }
                        },
                        onClear = { clearQuery() },
                        onSubmit = { submit() },
                    )
                    SearchSuggestionsPanel(
                        query = state.query,
                        history = state.matchingHistory,
                        suggestions = state.suggestions,
                        onSubmit = { suggestion ->
                            text.setTextAndPlaceCursorAtEnd(suggestion)
                            submitPicked(suggestion, uiState.filters)
                        },
                        onHistorySelect = { item ->
                            text.setTextAndPlaceCursorAtEnd(item.query)
                            submitPicked(item.query, item.filters?.availableWith(shortsEnabled) ?: uiState.filters)
                        },
                        onFill = text::setTextAndPlaceCursorAtEnd,
                        onDeleteHistoryItem = state::deleteHistoryItem,
                        onClearHistory = state::clearHistory,
                        deepGlide = state.deepGlide,
                        onDeepGlideChange = state::setDeepGlideEnabled,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                SearchResultsBody(
                    viewModel = viewModel,
                    filters = uiState.filters,
                    shortsEnabled = shortsEnabled,
                    // TV results are always the grid; the phone's list mode and column
                    // count do not leak onto the panel.
                    isGridMode = false,
                    feedColumns = HomeFeedColumns.AUTO,
                    pagingItems = pagingItems,
                    gridState = gridState,
                    quickActions = quickActions,
                    onVideoClick = onVideoClick,
                    onChannelClick = onChannelClick,
                    onPlaylistClick = onPlaylistClick,
                    onShortsQueue = onShortsQueue,
                    dismissKeyboard = state::stopTyping,
                    maxAutoColumns = dimens.feedMaxColumns,
                    minCellWidth = dimens.feedCardMinWidth,
                    resultsFocusRequester = resultsFocus,
                )
            }
        }
        if (showFilters) {
            SearchFilterDialog(
                filter = uiState.filters,
                shortsEnabled = shortsEnabled,
                onApply = {
                    showFilters = false
                    viewModel.updateFilters(it)
                },
                onDismiss = { showFilters = false },
            )
        }
    }
}

/** The phone pages under the bar keep a 16 dp margin; the bar lines up with them. */
private val SearchBarHorizontalPadding = 16.dp

private const val RESULTS_FOCUS_ATTEMPTS = 30
private const val RESULTS_FOCUS_RETRY_MS = 50L
