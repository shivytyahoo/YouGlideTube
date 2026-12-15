package io.github.shivytyahoo.glidetube.ui.components.shared

import android.app.Application
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.shivytyahoo.glidetube.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Pins the shared settings rows: the accessibility roles the old hand-rolled `Surface` rows never
 * had, and the row heights, which Material 3's one-line/two-line minimums decide rather than the
 * content padding we hand them.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class GlideRowsTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun string(id: Int) = context.getString(id)

    private fun setRow(content: @Composable () -> Unit) {
        rule.setContent { MaterialTheme { content() } }
        rule.waitForIdle()
    }

    private fun rowHeight(tag: String = ROW_TAG): Dp {
        val bounds = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        return bounds.bottom - bounds.top
    }

    private fun hasRole(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    @Test
    fun selectionRowIsARadioButtonThatReportsItsSelection() {
        var clicked = false
        setRow {
            GlideSelectionRow(
                title = "1080p",
                selected = true,
                onClick = { clicked = true },
                modifier = Modifier.testTag(ROW_TAG),
            )
        }

        rule.onNodeWithTag(ROW_TAG).assert(hasRole(Role.RadioButton))
        rule.onNodeWithTag(ROW_TAG).assertIsSelected()
        rule.onNodeWithText("1080p").assertIsDisplayed()

        rule.onNodeWithTag(ROW_TAG).performClick()
        rule.waitForIdle()
        assertThat(clicked).isTrue()
    }

    @Test
    fun unselectedSelectionRowReportsItsSelection() {
        setRow {
            GlideSelectionRow(
                title = "720p",
                selected = false,
                onClick = {},
                modifier = Modifier.testTag(ROW_TAG),
            )
        }

        rule.onNodeWithTag(ROW_TAG).assertIsNotSelected()
    }

    @Test
    fun selectionRowIsAOneLineRowWithoutSupportingText() {
        setRow {
            GlideSelectionRow(
                title = "1080p",
                selected = true,
                onClick = {},
                modifier = Modifier.testTag(ROW_TAG),
            )
        }

        assertThat(rowHeight()).isEqualTo(ONE_LINE_ROW_HEIGHT)
    }

    @Test
    fun selectionRowWithSupportingTextIsATwoLineRow() {
        setRow {
            GlideSelectionRow(
                title = "1080p",
                selected = true,
                onClick = {},
                modifier = Modifier.testTag(ROW_TAG),
                supportingText = "English",
            )
        }

        rule.onNodeWithText("English").assertExists()
        assertThat(rowHeight()).isAtLeast(TWO_LINE_ROW_HEIGHT)
    }

    @Test
    fun navRowShowsItsTrailingValueAndFiresOnClick() {
        var clicked = false
        setRow {
            GlideNavRow(
                title = string(R.string.playback_speed),
                onClick = { clicked = true },
                modifier = Modifier.testTag(ROW_TAG),
                leadingIcon = Icons.Filled.Speed,
                trailingText = string(R.string.normal),
            )
        }

        rule.onNodeWithText(string(R.string.playback_speed)).assertExists()
        rule.onNodeWithText(string(R.string.normal)).assertExists()
        assertThat(rowHeight()).isEqualTo(ONE_LINE_ROW_HEIGHT)

        rule.onNodeWithTag(ROW_TAG).performClick()
        rule.waitForIdle()
        assertThat(clicked).isTrue()
    }

    @Test
    fun navRowWithoutATrailingValueRendersOnlyTheChevron() {
        setRow {
            GlideNavRow(
                title = string(R.string.cast_to_tv),
                onClick = {},
                modifier = Modifier.testTag(ROW_TAG),
                leadingIcon = Icons.Filled.Cast,
            )
        }

        rule.onNodeWithText(string(R.string.cast_to_tv)).assertExists()
        assertThat(rowHeight()).isEqualTo(ONE_LINE_ROW_HEIGHT)
    }

    @Test
    fun switchRowIsASwitchThatTogglesFromAnywhereInTheRow() {
        var toggled: Boolean? = null
        setRow {
            GlideSwitchRow(
                title = string(R.string.loop_video),
                checked = false,
                onCheckedChange = { toggled = it },
                modifier = Modifier.testTag(ROW_TAG),
                leadingIcon = Icons.Rounded.Repeat,
            )
        }

        rule.onNodeWithTag(ROW_TAG).assert(hasRole(Role.Switch))
        rule.onNodeWithTag(ROW_TAG).assertIsOff()
        assertThat(rowHeight()).isEqualTo(ONE_LINE_ROW_HEIGHT)

        rule.onNodeWithTag(ROW_TAG).performClick()
        rule.waitForIdle()
        assertThat(toggled).isTrue()
    }

    @Test
    fun checkedSwitchRowReportsItsState() {
        setRow {
            GlideSwitchRow(
                title = string(R.string.loop_video),
                checked = true,
                onCheckedChange = {},
                modifier = Modifier.testTag(ROW_TAG),
            )
        }

        rule.onNodeWithTag(ROW_TAG).assertIsOn()
    }

    @Test
    fun disabledSwitchRowIsInertAndAnnouncedAsDisabled() {
        var toggled = false
        setRow {
            GlideSwitchRow(
                title = string(R.string.autoplay_next),
                checked = false,
                onCheckedChange = { toggled = true },
                modifier = Modifier.testTag(ROW_TAG),
                enabled = false,
            )
        }

        rule.onNodeWithTag(ROW_TAG).assertIsNotEnabled()
        rule.onNodeWithTag(ROW_TAG).performClick()
        rule.waitForIdle()
        assertThat(toggled).isFalse()
    }

    @Test
    fun sectionHeaderRendersItsLabel() {
        setRow { GlideSectionHeader(text = string(R.string.audio_effects)) }

        rule.onNodeWithText(string(R.string.audio_effects)).assertIsDisplayed()
    }

    @Test
    fun audioTrackRowKeepsTheTrackLabelAndBitrateLine() {
        setRow {
            MediaAudioTrackRow(
                label = "English",
                selected = true,
                onClick = {},
                modifier = Modifier.testTag(ROW_TAG),
                supportingText = audioTrackBitrateLabel(128_000),
            )
        }

        rule.onNodeWithText("English").assertExists()
        rule.onNodeWithText("128 ${string(R.string.kbps)}").assertExists()
        rule.onNodeWithTag(ROW_TAG).assertIsSelected()
    }

    @Test
    fun audioTrackBitrateLabelIsDroppedBelowOneKilobit() {
        var label: String? = "unset"
        setRow { label = audioTrackBitrateLabel(999) }

        assertThat(label).isNull()
    }

    @Test
    fun audioTrackFallbackLabelNumbersTracksFromOne() {
        var label = ""
        setRow { label = audioTrackFallbackLabel(1) }

        assertThat(label).isEqualTo(
            context.getString(
                R.string.audio_track_number_template,
                string(R.string.audio_track),
                2,
            ),
        )
    }

    @Test
    fun playbackSpeedLabelSpellsNormalAndTheMultiplierTheSameWay() {
        var normal = ""
        var fast = ""
        setRow {
            normal = playbackSpeedLabel(1.0f)
            fast = playbackSpeedLabel(1.5f)
        }

        assertThat(normal).isEqualTo(string(R.string.normal))
        assertThat(fast).isEqualTo(
            context.getString(R.string.playback_speed_multiplier, "1.5"),
        )
    }

    @Test
    fun choiceDialogOpensWithFocusOnTheSelectedOptionOnTv() {
        // The region/quality dialogs left the remote's cursor invisible and unplaced: on a
        // D-pad the dialog now opens focused on the current choice.
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDpadNavigation provides true) {
                    GlideChoiceDialog(
                        title = "Select Region",
                        options =
                            listOf(
                                GlideChoice("UK", "United Kingdom"),
                                GlideChoice("US", "United States"),
                                GlideChoice("UY", "Uruguay"),
                            ),
                        selected = "US",
                        onSelect = {},
                        onDismiss = {},
                    )
                }
            }
        }
        rule.waitUntil(timeoutMillis = 10_000) { focusedWithText("United States") }
    }

    @Test
    fun qualitySelectorOpensWithFocusOnThePlayingQualityOnTv() {
        rule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDpadNavigation provides true) {
                    MediaQualitySelectorContent(
                        options =
                            listOf(
                                MediaQualitySelectorOption(item = "auto", height = 0, label = "Auto", selected = false),
                                MediaQualitySelectorOption(item = "1080", height = 1080, label = "1080p", selected = true),
                                MediaQualitySelectorOption(item = "720", height = 720, label = "720p", selected = false),
                            ),
                        groupedByResolution = false,
                        onOptionSelected = {},
                    )
                }
            }
        }
        rule.waitUntil(timeoutMillis = 10_000) { focusedWithText("1080p") }
    }

    /** Focus may sit on the row node above the text node; either counts as the row focused. */
    private fun focusedWithText(text: String): Boolean {
        var node =
            runCatching { rule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode() }
                .getOrNull() ?: return false
        while (true) {
            if (node.config.getOrElse(SemanticsProperties.Focused) { false }) return true
            node = node.parent ?: return false
        }
    }

    private companion object {
        const val ROW_TAG = "row"

        /** Material 3's one-line list item minimum; it overrides the row's own content padding. */
        val ONE_LINE_ROW_HEIGHT = 56.dp

        /** Material 3's two-line list item minimum; a segmented item grows past it with its padding. */
        val TWO_LINE_ROW_HEIGHT = 72.dp
    }
}
