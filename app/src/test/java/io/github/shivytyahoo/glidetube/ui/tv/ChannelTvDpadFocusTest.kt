/*
 * Maintained by Shivyt | YouGlideTube
 *
 * This file is part of YouGlideTube (https://github.com/shivytyahoo/YouGlideTube).
 */

package io.github.shivytyahoo.glidetube.ui.tv

import android.app.Application
import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelFilterGroup
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelFilterOption
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelFilterBar
import io.github.shivytyahoo.glidetube.ui.components.channel.ChannelTabRow
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusGroup
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

/**
 * Guards the TV channel profile D-pad path with the per-tab wiring ChannelContent uses: each
 * tab's grid owns its own FocusRequester, and the filter bar routes Down into the settled tab's
 * requester. The 1.1.6 wiring attached one requester to the pager, which resolves to the first
 * composed page's grid — the wrong tab while the pager still holds its neighbour after a tab
 * switch, so Down from the bar parked focus on an off-screen page and the Videos/Playlists
 * grids never received it. These tests drive the same geometry (multi-page pager, header that
 * folds away while content holds focus, real filter bar and tab row) and fail on that wiring:
 * the mid-animation test presses Down while both pages are still composed.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w960dp-h540dp")
class ChannelTvDpadFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private val tabs = listOf("Home", "Videos", "Shorts", "Playlists", "About")
    private val filterTabs = setOf("Videos", "Shorts", "Playlists")

    private var focusManager: FocusManager? = null

    @Composable
    private fun MiniChannel(useFold: Boolean) {
        val scope = rememberCoroutineScope()
        val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
        val settledTab = tabs.getOrElse(pagerState.settledPage) { tabs.first() }
        val showFilterBar = settledTab in filterTabs
        // One requester per tab, owned by that tab's grid — the wiring under test.
        val tabContentFocus = remember { mutableMapOf<String, FocusRequester>() }

        fun contentFocusFor(tab: String) = tabContentFocus.getOrPut(tab) { FocusRequester() }

        focusManager = LocalFocusManager.current

        // Focus enters the screen the way a remote does: on the header above the tab row, and
        // Down hands it to the row, whose onEnter picks the selected tab.
        val entryFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos {}
            entryFocus.requestFocus()
        }

        var collapsingHeaderHeightPx by remember { mutableFloatStateOf(0f) }
        var stickySectionHeightPx by remember { mutableFloatStateOf(0f) }
        var headerOffsetPx by remember { mutableFloatStateOf(0f) }
        var contentHasFocus by remember { mutableStateOf(false) }

        val density = LocalDensity.current
        val visibleHeaderHeightDp =
            with(density) {
                (collapsingHeaderHeightPx + stickySectionHeightPx + headerOffsetPx)
                    .coerceAtLeast(stickySectionHeightPx)
                    .toDp()
            }
        val headerMeasured = collapsingHeaderHeightPx > 0f
        if (useFold) {
            LaunchedEffect(contentHasFocus, collapsingHeaderHeightPx) {
                val target = if (contentHasFocus) -collapsingHeaderHeightPx else 0f
                animate(headerOffsetPx, target) { value, _ -> headerOffsetPx = value }
            }
        }

        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            HorizontalPager(
                state = pagerState,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(top = visibleHeaderHeightDp)
                        .onFocusChanged { contentHasFocus = it.hasFocus }
                        .graphicsLayer { alpha = if (headerMeasured) 1f else 0f },
                verticalAlignment = Alignment.Top,
                userScrollEnabled = false,
            ) { page ->
                val tag = tabs[page].lowercase()
                if (tabs[page] == "About") {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("About this channel")
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier =
                            Modifier
                                .fillMaxSize()
                                // Home has no filter bar and enters geometrically, as in the app;
                                // every other grid owns its tab's Down target.
                                .then(if (tabs[page] == "Home") Modifier else Modifier.focusRequester(contentFocusFor(tag)))
                                .dpadFocusGroup(),
                        contentPadding = PaddingValues(top = 0.dp, bottom = 32.dp),
                    ) {
                        items(20) { index ->
                            Box(
                                Modifier
                                    .size(200.dp, 120.dp)
                                    .clickable {}
                                    .testTag("${tag}_$index"),
                            )
                        }
                    }
                }
            }

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(x = 0, y = headerOffsetPx.roundToInt()) },
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(entryFocus)
                            .focusable()
                            .testTag("channel_header")
                            .onSizeChanged { collapsingHeaderHeightPx = it.height.toFloat() },
                ) {
                    Text("Channel", modifier = Modifier.padding(16.dp))
                }
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onSizeChanged { stickySectionHeightPx = it.height.toFloat() },
                ) {
                    ChannelTabRow(
                        selectedIndex = pagerState.currentPage,
                        tabs = tabs,
                        onTabSelected = { idx ->
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                    )
                    if (showFilterBar) {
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
                            contentFocus = contentFocusFor(settledTab.lowercase()),
                        )
                    }
                }
            }
        }
    }

    private fun setContent(useFold: Boolean = true) {
        rule.setContent {
            CompositionLocalProvider(LocalDpadNavigation provides true) {
                MaterialTheme {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(960.dp, 540.dp))) {
                        MiniChannel(useFold = useFold)
                    }
                }
            }
        }
    }

    private fun moveFocus(direction: FocusDirection) {
        rule.runOnUiThread { focusManager!!.moveFocus(direction) }
        // A frame of clock time, so this also settles under a manual clock (the tab-switch
        // test drives time itself) instead of relying on waitForIdle alone.
        rule.mainClock.advanceTimeBy(16)
        rule.waitForIdle()
    }

    /** Diagnostic: names every focused node after a Down move, in the failure message. */
    private fun dumpFocusAfterDown(context: String) {
        val focusedMatcher =
            SemanticsMatcher("isFocused") { node ->
                node.config.getOrElse(SemanticsProperties.Focused) { false }
            }
        val focused = rule.onAllNodes(focusedMatcher).fetchSemanticsNodes()
        val homeFocused =
            focused.any { node ->
                node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.any { it.text == "Home" }
            }
        if (!homeFocused) {
            val describe =
                focused.joinToString("; ") { node ->
                    val text =
                        node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString(",") { it.text }
                    val tag = node.config.getOrElse(SemanticsProperties.TestTag) { "?" }
                    "text=[$text] tag=[$tag] bounds=${node.boundsInRoot}"
                }
            throw AssertionError("$context: Down did not reach Home; focused nodes: $describe")
        }
    }

    /** Focus the Home tab, move to [targetTab] and open it, then Down onto the sort chip. */
    private fun focusSortChip(
        targetTab: String,
        afterClick: () -> Unit = { rule.waitForIdle() },
    ) {
        // Entry focus lands on the header on composition; Down enters the tab row, whose onEnter
        // hands focus to the selected tab. (The "Channel" text is a leaf of the focusable header
        // box, so the assertion reads the box's tag, not the text.)
        rule.onNodeWithTag("channel_header").assertIsFocused()
        moveFocus(FocusDirection.Down)
        dumpFocusAfterDown("focusSortChip")
        rule.onNodeWithText("Home").assertIsFocused()
        val steps = tabs.indexOf(targetTab)
        repeat(steps) { moveFocus(FocusDirection.Right) }
        rule.onNodeWithText(targetTab).assertIsFocused()
        rule.onNodeWithText(targetTab).performClick()
        afterClick()
        // The click only selects the tab — focus stays on it, so Down reaches the sort chip.
        moveFocus(FocusDirection.Down)
        rule.onNodeWithText("Latest").assertIsFocused()
    }

    @Test
    fun downFromSortChipFocusesFirstVideo() {
        setContent()
        focusSortChip("Videos")
        moveFocus(FocusDirection.Down)
        rule.onNodeWithTag("videos_0").assertIsFocused()
    }

    @Test
    fun downWalksTheWholeVideosTab() {
        setContent()
        focusSortChip("Videos")
        moveFocus(FocusDirection.Down)
        rule.onNodeWithTag("videos_0").assertIsFocused()
        repeat(6) { moveFocus(FocusDirection.Down) }
        rule.onNodeWithTag("videos_18").assertIsFocused()
        rule.onNodeWithTag("videos_18").assertIsDisplayed()
    }

    @Test
    fun upFromFirstVideoReturnsToSortChip() {
        setContent()
        focusSortChip("Videos")
        moveFocus(FocusDirection.Down)
        rule.onNodeWithTag("videos_0").assertIsFocused()
        moveFocus(FocusDirection.Up)
        rule.onNodeWithText("Latest").assertIsFocused()
    }

    @Test
    fun downFromSortChipFocusesFirstPlaylist() {
        setContent()
        focusSortChip("Playlists")
        moveFocus(FocusDirection.Down)
        rule.onNodeWithTag("playlists_0").assertIsFocused()
    }

    @Test
    fun downDuringTabSwitchStillReachesTheSettledTabsGrid() {
        rule.mainClock.autoAdvance = false
        setContent(useFold = false)
        rule.mainClock.advanceTimeBy(1000)
        focusSortChip("Videos") {
            rule.mainClock.advanceTimeBy(1000)
            rule.waitForIdle()
        }
        // Back up to the tabs and start switching to Home. Mid-animation the pager still holds
        // both pages, and the bar shown is still the settled (Videos) tab's — so a pager-level
        // Down target would resolve to the Home page coming in, while the per-tab target must
        // land on the Videos grid the bar belongs to.
        moveFocus(FocusDirection.Up)
        rule.onNodeWithText("Videos").assertIsFocused()
        moveFocus(FocusDirection.Left)
        rule.onNodeWithText("Home").assertIsFocused()
        rule.onNodeWithText("Home").performClick()
        rule.mainClock.advanceTimeBy(100)
        moveFocus(FocusDirection.Down)
        rule.onNodeWithText("Latest").assertIsFocused()
        moveFocus(FocusDirection.Down)
        rule.onNodeWithTag("videos_0").assertIsFocused()
    }
}
