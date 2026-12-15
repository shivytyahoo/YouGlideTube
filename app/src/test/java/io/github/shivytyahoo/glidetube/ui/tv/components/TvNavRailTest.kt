package io.github.shivytyahoo.glidetube.ui.tv.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.GlideTab
import io.github.shivytyahoo.glidetube.ui.tv.theme.GlideTvTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w960dp-h540dp")
class TvNavRailTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `notifications and settings stay inside a 540 dp TV viewport`() {
        assertFootInsideViewport(height = 540)
    }

    @Test
    fun `notifications and settings stay inside a 480 dp TV viewport`() {
        assertFootInsideViewport(height = 480)
    }

    @Test
    fun `notifications and settings stay inside a 360 dp TV viewport`() {
        assertFootInsideViewport(height = 360)
    }

    private fun assertFootInsideViewport(height: Int) {
        setRail(height)

        val notifications = rule.onNodeWithContentDescription("Notifications")
        val settings = rule.onNodeWithContentDescription("Settings")
        notifications.assertIsDisplayed()
        settings.assertIsDisplayed()

        val notificationsBounds = notifications.fetchSemanticsNode().boundsInRoot
        val settingsBounds = settings.fetchSemanticsNode().boundsInRoot
        val viewportBottom = with(rule.density) { height.dp.toPx() }
        assertThat(notificationsBounds.bottom).isLessThan(settingsBounds.top)
        assertThat(settingsBounds.bottom).isAtMost(viewportBottom)
    }

    private fun setRail(height: Int) {
        rule.setContent {
            GlideTvTheme {
                Box(modifier = Modifier.size(width = 960.dp, height = height.dp)) {
                    TvNavRail(
                        tabs = GlideTab.entries,
                        selectedRoute = GlideTab.Home.route,
                        onSelect = {},
                        onFocusChanged = {},
                        focusRequester = remember { FocusRequester() },
                        onOtherEntry = { false },
                        modifier = Modifier.fillMaxHeight(),
                        nowPlayingTitle = "A song",
                    )
                }
            }
        }
        rule.waitForIdle()
    }
}
