package io.github.shivytyahoo.glidetube.ui.components.shared

import android.app.Application
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The channel tab bars route Down into the tab's content by key interception. The previous
 * wiring put focusProperties on the bar's Row, which never bound to the chips inside it, so
 * Down fell back to a geometric search into the pager and the cards below Latest/Oldest
 * were unreachable on TV. These tests drive the replacement helpers on plain focusable
 * nodes — the pager/grid entry itself cannot be driven under Robolectric (see
 * ChannelTvDpadFocusTest), so the routing mechanism is what is guarded here.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w960dp-h540dp")
class GlideDpadRoutingTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun downFromBarControlReachesContent() {
        rule.setContent {
            CompositionLocalProvider(LocalDpadNavigation provides true) {
                MaterialTheme {
                    val chip = remember { FocusRequester() }
                    val content = remember { FocusRequester() }
                    LaunchedEffect(Unit) { chip.requestFocus() }
                    Column {
                        Row(modifier = Modifier.dpadDownKeyTo(content)) {
                            Box(
                                Modifier
                                    .size(120.dp, 40.dp)
                                    .focusRequester(chip)
                                    .focusable()
                                    .testTag("chip"),
                            )
                        }
                        Box(
                            Modifier
                                .size(200.dp, 120.dp)
                                .focusRequester(content)
                                .focusable()
                                .testTag("content"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("chip").assertIsFocused()
        rule.onNodeWithTag("chip").performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onNodeWithTag("content").assertIsFocused()
    }

    @Test
    fun downFallsThroughWhenTargetIsNotAttached() {
        // Empty or loading content has no focus target yet: the key must not be
        // swallowed, or Down from the bar would park the remote there.
        rule.setContent {
            CompositionLocalProvider(LocalDpadNavigation provides true) {
                MaterialTheme {
                    val chip = remember { FocusRequester() }
                    val missing = remember { FocusRequester() }
                    val below = remember { FocusRequester() }
                    LaunchedEffect(Unit) { chip.requestFocus() }
                    Column {
                        Row(modifier = Modifier.dpadDownKeyTo(missing)) {
                            Box(
                                Modifier
                                    .size(120.dp, 40.dp)
                                    .focusRequester(chip)
                                    .focusable()
                                    .testTag("chip"),
                            )
                        }
                        Box(
                            Modifier
                                .size(200.dp, 120.dp)
                                .focusRequester(below)
                                .focusable()
                                .testTag("below"),
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("chip").assertIsFocused()
        rule.onNodeWithTag("chip").performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        rule.onNodeWithTag("below").assertIsFocused()
    }

    @Test
    fun upOutOfContentGroupReturnsToBar() {
        rule.setContent {
            CompositionLocalProvider(LocalDpadNavigation provides true) {
                MaterialTheme {
                    val chip = remember { FocusRequester() }
                    val content = remember { FocusRequester() }
                    LaunchedEffect(Unit) { content.requestFocus() }
                    Column {
                        Box(
                            Modifier
                                .size(120.dp, 40.dp)
                                .focusRequester(chip)
                                .focusable()
                                .testTag("chip"),
                        )
                        Box(
                            Modifier
                                .dpadUpExitTo(chip)
                                .focusGroup(),
                        ) {
                            Box(
                                Modifier
                                    .size(200.dp, 120.dp)
                                    .focusRequester(content)
                                    .focusable()
                                    .testTag("content"),
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithTag("content").assertIsFocused()
        rule.onNodeWithTag("content").performKeyInput { pressKey(Key.DirectionUp) }
        rule.waitForIdle()
        rule.onNodeWithTag("chip").assertIsFocused()
    }
}
