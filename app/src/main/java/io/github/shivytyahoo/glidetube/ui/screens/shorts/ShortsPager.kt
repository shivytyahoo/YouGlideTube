package io.github.shivytyahoo.glidetube.ui.screens.shorts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.Dp
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.ShortVideo
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsReelActions
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsReelPage
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsReelSettings
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsSettingsSheetState
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsSheetInsetState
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
                                if (railHasFocus) return@onKeyEvent false
                                if (event.key == Key.DirectionRight) {
                                    railFocusRequester.requestFocus()
                                    return@onKeyEvent true
                                }
                                val target =
                                    when (event.key) {
                                        Key.DirectionUp -> pagerState.currentPage - 1
                                        Key.DirectionDown -> pagerState.currentPage + 1
                                        else -> return@onKeyEvent false
                                    }
                                if (target !in 0 until pagerState.pageCount) return@onKeyEvent false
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
        ShortsReelPage(
            short = short,
            isActive = page == pagerState.currentPage,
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

    if (isLoadingMore && !isInPip) {
        LinearProgressIndicator(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
        )
    }
}
