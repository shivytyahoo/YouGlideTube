package io.github.shivytyahoo.glidetube.ui.screens.shorts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.ShortVideo
import io.github.shivytyahoo.glidetube.player.shorts.ShortsPlayerPool
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsPauseIndicator
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsReelActions
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsReelPage
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsReelSettings
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsSettingsSheetState
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsSheetInsetState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The Shorts reel itself: the vertical pager, its playback effects, and the TV
 * D-pad routing. Up/down page between shorts, Right moves focus onto the rail
 * explicitly — directional search from the fullscreen pager node never finds it —
 * and while the rail holds focus the pager yields up/down, so a page never
 * changes under it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BoxScope.ShortsPager(
    shorts: List<ShortVideo>,
    currentIndex: Int,
    isLoadingMore: Boolean,
    isInPip: Boolean,
    shortsTargetHeight: Int?,
    playerPreferences: PlayerPreferences,
    viewModel: ShortsViewModel,
    reelSettings: ShortsReelSettings,
    settingsSheet: ShortsSettingsSheetState,
    sheetInsets: ShortsSheetInsetState,
    screenSheetOpen: Boolean,
    bottomNavOverlayPadding: Dp,
    enableDpadPaging: Boolean,
    pagerFocusRequester: FocusRequester,
    railFocusRequester: FocusRequester,
    railHasFocus: Boolean,
    onRailFocusChanged: (Boolean) -> Unit,
    metadataFocusRequester: FocusRequester,
    metadataHasFocus: Boolean,
    onMetadataFocusChanged: (Boolean) -> Unit,
    onChannelClick: (String) -> Unit,
    onCommentsClick: (ShortVideo) -> Unit,
    onDescriptionClick: (ShortVideo) -> Unit,
    onShareClick: (ShortVideo) -> Unit,
    onSoundClick: (ShortVideo) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = currentIndex, pageCount = { shorts.size })
    ShortsPipActionEffect(pagerState = pagerState, isInPip = isInPip)

    LaunchedEffect(pagerState.currentPage) { viewModel.updateCurrentIndex(pagerState.currentPage) }
    LaunchedEffect(pagerState.settledPage) {
        if (settingsSheet.isOpen && settingsSheet.targetIndex != pagerState.settledPage) settingsSheet.close()
    }

    ShortsPagerPlaybackEffects(
        pagerState = pagerState,
        shorts = shorts,
        targetHeight = shortsTargetHeight,
        playerPreferences = playerPreferences,
        viewModel = viewModel,
    )

    LaunchedEffect(enableDpadPaging) {
        if (enableDpadPaging) pagerFocusRequester.requestFocus()
    }
    // Auto-advance (and D-pad paging) must not drop focus: whichever zone held it on
    // the old reel — rail, metadata or the pager itself — takes it on the new one.
    var lastFocusZone by remember { mutableStateOf(0) } // 0 pager, 1 rail, 2 metadata
    LaunchedEffect(railHasFocus, metadataHasFocus) {
        if (railHasFocus) {
            lastFocusZone = 1
        } else if (metadataHasFocus) {
            lastFocusZone = 2
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        if (!enableDpadPaging || screenSheetOpen) return@LaunchedEffect
        when (lastFocusZone) {
            1 -> runCatching { railFocusRequester.requestFocus() }
            2 -> runCatching { metadataFocusRequester.requestFocus() }
            else -> runCatching { pagerFocusRequester.requestFocus() }
        }
    }
    // TV playback feedback for OK / media keys, mirroring the phone tap indicator.
    var showPlaybackIndicator by remember { mutableStateOf(false) }
    var indicatorIsPlaying by remember { mutableStateOf(true) }
    LaunchedEffect(showPlaybackIndicator) {
        if (showPlaybackIndicator) {
            delay(600)
            showPlaybackIndicator = false
        }
    }

    fun playbackFeedback() {
        indicatorIsPlaying = ShortsPlayerPool.getInstance().isPlaying()
        showPlaybackIndicator = true
    }
    VerticalPager(
        state = pagerState,
        modifier =
            modifier
                .fillMaxSize()
                .then(
                    if (enableDpadPaging) {
                        Modifier
                            .focusRequester(pagerFocusRequester)
                            .focusable()
                            .onKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                                if (screenSheetOpen) return@onKeyEvent false
                                // Playback keys work wherever focus rests on the reel;
                                // a focused rail/metadata button consumes OK itself, so
                                // only the pager's own OK reaches here as a toggle.
                                val pool = ShortsPlayerPool.getInstance()
                                when (event.key) {
                                    Key.MediaPlayPause -> {
                                        pool.togglePlayPause()
                                        playbackFeedback()
                                        return@onKeyEvent true
                                    }

                                    Key.MediaPlay -> {
                                        pool.play()
                                        playbackFeedback()
                                        return@onKeyEvent true
                                    }

                                    Key.MediaPause -> {
                                        pool.pause()
                                        playbackFeedback()
                                        return@onKeyEvent true
                                    }

                                    Key.MediaFastForward -> {
                                        val duration = pool.playbackDuration()
                                        pool.seekTo(
                                            (pool.playbackPosition() + TV_SEEK_STEP_MS)
                                                .coerceAtMost(if (duration > 0) duration else Long.MAX_VALUE),
                                        )
                                        playbackFeedback()
                                        return@onKeyEvent true
                                    }

                                    Key.MediaRewind -> {
                                        pool.seekTo((pool.playbackPosition() - TV_SEEK_STEP_MS).coerceAtLeast(0L))
                                        playbackFeedback()
                                        return@onKeyEvent true
                                    }

                                    else -> {
                                        Unit
                                    }
                                }
                                if (railHasFocus || metadataHasFocus) return@onKeyEvent false
                                if (
                                    event.key == Key.DirectionCenter || event.key == Key.Enter ||
                                    event.key == Key.Spacebar
                                ) {
                                    pool.togglePlayPause()
                                    playbackFeedback()
                                    return@onKeyEvent true
                                }
                                if (event.key == Key.DirectionRight) {
                                    railFocusRequester.requestFocus()
                                    return@onKeyEvent true
                                }
                                if (event.key == Key.DirectionLeft) {
                                    metadataFocusRequester.requestFocus()
                                    return@onKeyEvent true
                                }
                                val target =
                                    when (event.key) {
                                        Key.DirectionUp -> pagerState.currentPage - 1
                                        Key.DirectionDown -> pagerState.currentPage + 1
                                        else -> return@onKeyEvent false
                                    }
                                // At either end the key is consumed: letting it fall through
                                // handed focus to an off-screen page or out of the reel.
                                if (target !in 0 until pagerState.pageCount) return@onKeyEvent true
                                scope.launch { pagerState.animateScrollToPage(target) }
                                true
                            }
                    } else {
                        Modifier
                    },
                ),
        beyondViewportPageCount = 1,
        key = { shorts[it].id },
    ) { page ->
        val short = shorts[page]
        val isActivePage = page == pagerState.currentPage
        ShortsReelPage(
            // Adjacent pages stay composed (beyondViewportPageCount) with their rail and
            // metadata clickable: without this, directional search landed on an
            // off-screen page's chrome and focus vanished. Only the active reel's
            // chrome joins the D-pad ring; touch is untouched.
            modifier =
                if (enableDpadPaging && !isActivePage) {
                    Modifier.focusProperties { canFocus = false }.focusGroup()
                } else {
                    Modifier
                },
            short = short,
            isActive = isActivePage,
            pageIndex = page,
            viewModel = viewModel,
            settings = reelSettings,
            sheetInsets = sheetInsets,
            screenSheetOpen = screenSheetOpen,
            bottomNavOverlayPadding = bottomNavOverlayPadding,
            enableDpadPaging = enableDpadPaging,
            railFocusRequester = railFocusRequester,
            pagerFocusRequester = pagerFocusRequester,
            onRailFocusChanged = onRailFocusChanged,
            metadataFocusRequester = metadataFocusRequester,
            onMetadataFocusChanged = onMetadataFocusChanged,
            actions =
                ShortsReelActions(
                    onChannelClick = { onChannelClick(short.channelId) },
                    onCommentsClick = { onCommentsClick(short) },
                    onDescriptionClick = { onDescriptionClick(short) },
                    onShareClick = { onShareClick(short) },
                    onMoreClick = { settingsSheet.open(page, short.id) },
                    onSoundClick = { onSoundClick(short) },
                    onVideoEnded = {
                        scope.launch {
                            if (page < pagerState.pageCount - 1) pagerState.animateScrollToPage(page + 1)
                        }
                    },
                ),
        )
    }

    if (enableDpadPaging) {
        ShortsPauseIndicator(
            visible = showPlaybackIndicator,
            isPlaying = indicatorIsPlaying,
            modifier = Modifier.align(Alignment.Center),
        )
    }
    if (isLoadingMore && !isInPip) {
        LinearProgressIndicator(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
        )
    }
}

private const val TV_SEEK_STEP_MS = 10_000L
