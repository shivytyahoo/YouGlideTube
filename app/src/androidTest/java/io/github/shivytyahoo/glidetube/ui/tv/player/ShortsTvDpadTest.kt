/*
 * Maintained by Shivyt | YouGlideTube
 *
 * This file is part of YouGlideTube (https://github.com/shivytyahoo/YouGlideTube).
 */

package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import io.github.shivytyahoo.glidetube.data.model.Comment
import io.github.shivytyahoo.glidetube.ui.components.shared.CommentSortFilter
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shorts.ShortsActionRail
import io.github.shivytyahoo.glidetube.ui.tv.components.TvSidePanelSurface
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Guards the TV Shorts remote path: the rail is reachable from the pager, Down walks
 * the rail instead of paging, the comments panel traps focus, a reply opens the
 * letter keyboard, and comment/reply likes are focusable and clickable when the
 * section carried vote endpoints.
 */
class ShortsTvDpadTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun comment(
        id: String,
        likeAction: String? = null,
        replyParams: String? = null,
        replies: List<Comment> = emptyList(),
        replyCount: Int = 0,
    ) = Comment(
        id = id,
        author = "author $id",
        authorThumbnail = "",
        text = "text $id",
        likeCount = 1,
        publishedTime = "1h",
        replies = replies,
        replyCount = replyCount,
        likeAction = likeAction,
        replyParams = replyParams,
    )

    private fun setRailContent(
        pagerRequester: FocusRequester,
        railRequester: FocusRequester,
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDpadNavigation provides true) {
                MaterialTheme {
                    Box(Modifier.fillMaxSize()) {
                        // The pager's own stand-in: Right hands focus to the rail
                        // explicitly, exactly as ShortsPager's key handler does.
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag("pager")
                                .focusRequester(pagerRequester)
                                .focusable()
                                .onKeyEvent { event ->
                                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                                        railRequester.requestFocus()
                                        true
                                    } else {
                                        false
                                    }
                                },
                        )
                        ShortsActionRail(
                            isLiked = false,
                            likeLabel = "12",
                            onLikeClick = {},
                            commentLabel = "3",
                            onCommentsClick = {},
                            isSaved = false,
                            saveLabel = "",
                            onSaveClick = {},
                            shareLabel = "",
                            onShareClick = {},
                            moreLabel = "",
                            onMoreClick = {},
                            channelAvatarUrl = "",
                            channelName = "channel",
                            isDiscSpinning = false,
                            railFocusRequester = railRequester,
                            pagerFocusRequester = pagerRequester,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun rightFromPagerFocusesTheRailAndDownWalksIt() {
        val pagerRequester = FocusRequester()
        val railRequester = FocusRequester()
        setRailContent(pagerRequester, railRequester)

        composeRule.runOnIdle { pagerRequester.requestFocus() }
        composeRule.onNodeWithTag("pager").assertIsFocused()

        composeRule.onNodeWithTag("pager").performKeyInput {
            keyDown(Key.DirectionRight)
            keyUp(Key.DirectionRight)
        }
        composeRule.onNodeWithContentDescription("Like").assertIsFocused()

        composeRule.onNodeWithContentDescription("Like").performKeyInput {
            keyDown(Key.DirectionDown)
            keyUp(Key.DirectionDown)
        }
        composeRule.onNodeWithContentDescription("Comments").assertIsFocused()
        composeRule.onNodeWithTag("pager").assertIsNotFocused()
    }

    @Test
    fun leftFromTheRailReturnsToThePager() {
        val pagerRequester = FocusRequester()
        val railRequester = FocusRequester()
        setRailContent(pagerRequester, railRequester)

        composeRule.runOnIdle { railRequester.requestFocus() }
        composeRule.onNodeWithContentDescription("Like").assertIsFocused()

        composeRule.onNodeWithContentDescription("Like").performKeyInput {
            keyDown(Key.DirectionLeft)
            keyUp(Key.DirectionLeft)
        }
        composeRule.onNodeWithTag("pager").assertIsFocused()
    }

    private fun setPanelContent(
        comments: List<Comment>,
        onToggleLike: (Comment) -> Unit = {},
        onPostReply: (Comment, String, (Boolean) -> Unit) -> Unit = { _, _, onResult -> onResult(true) },
    ) {
        composeRule.setContent {
            CompositionLocalProvider(LocalDpadNavigation provides true) {
                MaterialTheme {
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag("pager")
                                .focusable(),
                        )
                        TvSidePanelSurface(
                            title = null,
                            onClose = null,
                            keepsFocus = { true },
                            modifier = Modifier.align(Alignment.CenterEnd),
                        ) {
                            ShortsTvCommentsPanel(
                                comments = comments,
                                isLoading = false,
                                selectedFilter = CommentSortFilter.TOP,
                                totalText = "2",
                                timedOnly = false,
                                onTimedChange = {},
                                onFilterChanged = {},
                                onLoadReplies = {},
                                onLoadMoreReplies = {},
                                canPostComment = true,
                                onPostComment = { _, onResult -> onResult(true) },
                                onToggleLike = onToggleLike,
                                onToggleDislike = {},
                                onPostReply = onPostReply,
                                onEditComment = { _, _, onResult -> onResult(true) },
                                onDeleteComment = { _, onResult -> onResult(true) },
                                onAuthorClick = {},
                                onClose = {},
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun openingCommentsMovesFocusIntoThePanelAndTrapsIt() {
        setPanelContent(listOf(comment("c1", likeAction = "like_ep", replyParams = "reply_tok")))
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Close").assertIsFocused()
        composeRule.onNodeWithTag("pager").assertIsNotFocused()

        composeRule.onNodeWithContentDescription("Close").performKeyInput {
            keyDown(Key.DirectionRight)
            keyUp(Key.DirectionRight)
        }
        composeRule.onNodeWithContentDescription("Close").assertIsFocused()
        composeRule.onNodeWithTag("pager").assertIsNotFocused()

        composeRule.onNodeWithContentDescription("Close").performKeyInput {
            keyDown(Key.DirectionDown)
            keyUp(Key.DirectionDown)
        }
        composeRule.onNodeWithTag("pager").assertIsNotFocused()
        composeRule.onNodeWithContentDescription("Close").assertIsNotFocused()
    }

    @Test
    fun replyOpensTheLetterKeyboardAndSubmits() {
        val posted = mutableListOf<Pair<String, String>>()
        setPanelContent(
            comments = listOf(comment("c1", likeAction = "like_ep", replyParams = "reply_tok")),
            onPostReply = { parent, text, onResult ->
                posted += parent.id to text
                onResult(true)
            },
        )
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Reply").performClick()
        composeRule.onNodeWithText("a").assertIsDisplayed()
        composeRule.onNodeWithText("a").performClick()
        composeRule.onNodeWithText("Reply").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("c1" to "a"), posted)
    }

    @Test
    fun commentAndReplyLikesAreFocusableAndClickableWhenVotingIsAvailable() {
        val liked = mutableListOf<String>()
        val reply = comment("r1", likeAction = "reply_like")
        val top = comment("c1", likeAction = "like_ep", replies = listOf(reply), replyCount = 1)
        setPanelContent(comments = listOf(top), onToggleLike = { liked += it.id })
        composeRule.waitForIdle()

        composeRule.onAllNodesWithContentDescription("Like").assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("Like")[0].performClick()
        composeRule.onAllNodesWithContentDescription("Like")[0].assertIsFocused()
        assertEquals(listOf("c1"), liked)

        composeRule.onNodeWithText("View 1 reply").performClick()
        composeRule.onAllNodesWithContentDescription("Like").assertCountEquals(2)
        composeRule.onAllNodesWithContentDescription("Like")[1].performClick()
        composeRule.onAllNodesWithContentDescription("Like")[1].assertIsFocused()
        assertEquals(listOf("c1", "r1"), liked)
    }
}
