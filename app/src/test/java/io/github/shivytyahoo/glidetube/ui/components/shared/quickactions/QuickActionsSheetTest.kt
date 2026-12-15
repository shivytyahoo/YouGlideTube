package io.github.shivytyahoo.glidetube.ui.components.shared.quickactions

import android.app.Application
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Regression for the 2026-12-15 crash: a quick-actions sheet whose content is shorter than half
 * the screen must open without the anchored-draggable layout throwing. With a partially-expanded
 * stop the sheet targeted PartiallyExpanded while its anchors held only Hidden and Expanded.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class QuickActionsSheetTest {
    @get:Rule
    val rule = createComposeRule()

    private var page by mutableStateOf<Any?>("menu")

    @Test
    fun `short content opens without crashing`() {
        rule.setContent {
            MaterialTheme {
                QuickActionsSheet(onDismiss = {}) {
                    Text("Short menu")
                }
            }
        }

        rule.onNodeWithText("Short menu").assertExists()
    }

    @Test
    fun `switching from a tall page to a short page does not crash`() {
        rule.setContent {
            MaterialTheme {
                QuickActionsSheet(onDismiss = {}, page = page) {
                    if (page == "menu") {
                        Text("Tall menu")
                        Spacer(Modifier.height(700.dp))
                    } else {
                        Text("Short page")
                    }
                }
            }
        }
        rule.onNodeWithText("Tall menu").assertExists()

        rule.runOnIdle { page = "short" }

        rule.onNodeWithText("Short page").assertExists()
    }
}
