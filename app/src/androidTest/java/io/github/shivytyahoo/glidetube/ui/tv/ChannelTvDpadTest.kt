/*
 * Maintained by Shivyt | YouGlideTube
 *
 * This file is part of YouGlideTube (https://github.com/shivytyahoo/YouGlideTube).
 */

package io.github.shivytyahoo.glidetube.ui.tv

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelFilterGroup
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelFilterOption
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelFilterBar
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import org.junit.Rule
import org.junit.Test

/**
 * Guards the TV channel profile D-pad path: on the Videos and Playlists tabs the filter bar
 * (sort dropdown "Latest") sits over the pager's grid, and Down from it must reach the first
 * item and then walk the whole list — every video/playlist below the fold must be reachable
 * with the remote alone.
 */
@OptIn(ExperimentalFoundationApi::class)
class ChannelTvDpadTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun setChannelContent(
        itemTagPrefix: String,
        tabFocus: FocusRequester,
        contentFocus: FocusRequester,
        itemCount: Int = 20,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDpadNavigation provides true) {
                MaterialTheme {
                    // ChannelContent's D-pad geometry: the header (tab + filter bar) is laid
                    // over a full-size pager whose page is the tab's grid, wired with the same
                    // contentFocus the fix routes Down into.
                    Box(Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = rememberPagerState(pageCount = { 1 }),
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .padding(top = 120.dp)
                                    .focusRequester(contentFocus),
                            userScrollEnabled = false,
                        ) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize().dpadFocusGroup(),
                            ) {
                                items(itemCount) { index ->
                                    Box(
                                        Modifier
                                            .size(200.dp, 120.dp)
                                            .clickable {}
                                            .testTag("${itemTagPrefix}_$index"),
                                    )
                                }
                            }
                        }
                        Column(Modifier.fillMaxWidth()) {
                            Box(
                                Modifier
                                    .width(200.dp)
                                    .height(44.dp)
                                    .focusRequester(tabFocus)
                                    .focusable()
                                    .testTag("tab_videos"),
                            )
                            ChannelFilterBar(
                                filterGroups =
                                    listOf(
                                        ChannelFilterGroup(
                                            title = null,
                                            isDropdown = true,
                                            options =
                                                listOf(
                                                    ChannelFilterOption("Latest", selected = true),
                                                    ChannelFilterOption("Popular"),
                                                    ChannelFilterOption("Oldest"),
                                                ),
                                        ),
                                    ),
                                selected = listOf(0),
                                onFilterSelected = { _, _ -> },
                                contentFocus = contentFocus,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun pressDownOnFocusedChip() {
        composeRule.onNodeWithText("Latest").performKeyInput {
            keyDown(Key.DirectionDown)
            keyUp(Key.DirectionDown)
        }
    }

    private fun focusSortChip(itemTagPrefix: String = "video") {
        val tabFocus = FocusRequester()
        val contentFocus = FocusRequester()
        setChannelContent(itemTagPrefix, tabFocus = tabFocus, contentFocus = contentFocus)
        composeRule.runOnIdle { tabFocus.requestFocus() }
        composeRule.onNodeWithTag("tab_videos").assertIsFocused()

        composeRule.onNodeWithTag("tab_videos").performKeyInput {
            keyDown(Key.DirectionDown)
            keyUp(Key.DirectionDown)
        }
        composeRule.onNodeWithText("Latest").assertIsFocused()
    }

    @Test
    fun downFromSortChipFocusesFirstVideo() {
        focusSortChip()
        pressDownOnFocusedChip()
        composeRule.onNodeWithTag("video_0").assertIsFocused()
    }

    @Test
    fun downWalksTheWholeVideosTab() {
        focusSortChip()
        pressDownOnFocusedChip()
        composeRule.onNodeWithTag("video_0").assertIsFocused()

        repeat(9) { row ->
            composeRule.onNodeWithTag("video_${row * 2}").performKeyInput {
                keyDown(Key.DirectionDown)
                keyUp(Key.DirectionDown)
            }
        }
        composeRule.onNodeWithTag("video_18").assertIsFocused()
        composeRule.onNodeWithTag("video_18").assertIsDisplayed()
    }

    @Test
    fun downFromSortChipFocusesFirstPlaylist() {
        focusSortChip(itemTagPrefix = "playlist")

        pressDownOnFocusedChip()
        composeRule.onNodeWithTag("playlist_0").assertIsFocused()
    }

    @Test
    fun upFromFirstVideoReturnsToSortChip() {
        focusSortChip()
        pressDownOnFocusedChip()
        composeRule.onNodeWithTag("video_0").assertIsFocused()

        composeRule.onNodeWithTag("video_0").performKeyInput {
            keyDown(Key.DirectionUp)
            keyUp(Key.DirectionUp)
        }
        composeRule.onNodeWithText("Latest").assertIsFocused()
    }
}
