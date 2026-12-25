package io.github.shivytyahoo.glidetube.ui.components.channel

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalDpadNavigation
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadDownKeyTo
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusRing
import io.github.shivytyahoo.glidetube.ui.theme.extendedColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelTabRow(
    selectedIndex: Int,
    tabs: List<String>,
    onTabSelected: (Int) -> Unit,
    /** Where Down from the tabs goes: the filter bar when one shows, else the tab's content. */
    downFocus: FocusRequester? = null,
    /** The open tab, so Up out of the content can land back on it. */
    selectedTabFocus: FocusRequester = remember { FocusRequester() },
) {
    val dpad = LocalDpadNavigation.current
    // A scrollable tab row sizes its divider to the tabs, which on a tablet ends mid-screen.
    // Down is intercepted by key, as in the filter bar: a geometric search from the tabs
    // enters the pager group and can park focus on a neighbouring page instead of the
    // open tab's content.
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (downFocus != null) Modifier.dpadDownKeyTo(downFocus) else Modifier),
    ) {
        SecondaryScrollableTabRow(
            selectedTabIndex = selectedIndex,
            // A remote comes into the row on the open tab, not on whichever tab is nearest.
            modifier =
                if (dpad) {
                    Modifier.focusProperties { onEnter = { selectedTabFocus.requestFocus() } }.focusGroup()
                } else {
                    Modifier
                },
            edgePadding = 0.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onSurface,
            indicator = {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(selectedIndex),
                    height = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
            divider = {},
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedIndex == index,
                    onClick = { onTabSelected(index) },
                    modifier =
                        Modifier
                            .height(44.dp)
                            // Select on focus on a D-pad: Down is routed to the
                            // settled tab's content, so a focused-but-unselected
                            // tab would send Down into the wrong tab entirely.
                            .onFocusChanged { state ->
                                if (dpad && state.isFocused && selectedIndex != index) {
                                    onTabSelected(index)
                                }
                            }.dpadFocusRing()
                            .then(if (selectedIndex == index) Modifier.focusRequester(selectedTabFocus) else Modifier),
                    selectedContentColor = MaterialTheme.colorScheme.onSurface,
                    unselectedContentColor = MaterialTheme.extendedColors.textSecondary,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selectedIndex == index) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.surfaceVariant,
            thickness = 0.5.dp,
        )
    }
}
