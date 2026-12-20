package io.github.shivytyahoo.glidetube.ui.components.channel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.innertube.pages.channel.ChannelFilterGroup
import io.github.shivytyahoo.glidetube.ui.components.shared.DpadSelectedFocus
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideDropdownFilterChip
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideFilterChip
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSearchField
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadDownKeyTo
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight

/**
 * A tab's filter bar. YouTube ships two controls here and they are not interchangeable: a sort menu
 * opens a dropdown, and the remaining filters are chips. Rendering the menu as chips would show
 * "Latest Popular Oldest" alongside "Members only" as if all five were the same kind of switch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelFilterBar(
    filterGroups: List<ChannelFilterGroup>,
    selected: List<Int>,
    searchActive: Boolean = false,
    searchQuery: String = "",
    showListControls: Boolean = true,
    onFilterSelected: (groupIndex: Int, optionIndex: Int) -> Unit,
    onSearchToggle: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    /** This tab's own grid, for routing Down from the bar's controls on a D-pad. */
    contentFocus: FocusRequester,
    /** The bar's first control, so Down from the tab row and Up from the grid land here. */
    filterFocus: FocusRequester = androidx.compose.runtime.remember { FocusRequester() },
) {
    // The bar is laid over the pager's scrolling content, so on a D-pad Down from its
    // controls is routed into that content explicitly, by key interception: focusProperties
    // on this Row never reached the chips inside it, so Down used to fall back to a
    // geometric search that parked focus on a neighbouring pager page and the grid below
    // Latest/Oldest was never reached.
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .dpadDownKeyTo(contentFocus)
                .padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (searchActive && showListControls) {
            GlideSearchField(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = stringResource(R.string.channel_search_hint),
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                focusRequester = filterFocus,
            )
            IconButton(onClick = onSearchToggle, modifier = Modifier.dpadFocusHighlight()) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.channel_search_close),
                    modifier = Modifier.size(22.dp),
                )
            }
            return@Row
        }

        // One lazy item per control: a group emitted as a single item would draw its chips with no
        // gap, because the row's spacing only separates items.
        val controls =
            remember(filterGroups) {
                filterGroups.flatMapIndexed { groupIndex, group ->
                    if (group.isDropdown) {
                        listOf(groupIndex to -1)
                    } else {
                        group.options.indices.map { optionIndex -> groupIndex to optionIndex }
                    }
                }
            }

        Box(modifier = Modifier.weight(1f)) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = controls,
                    key = { (groupIndex, optionIndex) -> "f_${groupIndex}_$optionIndex" },
                ) { (groupIndex, optionIndex) ->
                    val firstControl =
                        if (groupIndex == controls.first().first && optionIndex == controls.first().second) {
                            Modifier.focusRequester(filterFocus)
                        } else {
                            Modifier
                        }
                    val group = filterGroups[groupIndex]
                    val chosen = selected.getOrElse(groupIndex) { -1 }
                    if (optionIndex < 0) {
                        ChannelFilterDropdown(
                            group = group,
                            selectedIndex = chosen,
                            onSelected = { option -> onFilterSelected(groupIndex, option) },
                            modifier = firstControl,
                        )
                    } else {
                        val option = group.options[optionIndex]
                        GlideFilterChip(
                            label = option.label,
                            selected = optionIndex == chosen,
                            onClick = { onFilterSelected(groupIndex, optionIndex) },
                            modifier = firstControl,
                        )
                    }
                }
            }
        }

        if (!showListControls) return@Row
        IconButton(
            onClick = onSearchToggle,
            modifier =
                Modifier
                    .then(if (controls.isEmpty()) Modifier.focusRequester(filterFocus) else Modifier)
                    .dpadFocusHighlight(),
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.channel_search_open),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelFilterDropdown(
    group: ChannelFilterGroup,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    // Filters are single-choice across groups: picking a chip clears this menu, and
    // the menu must not keep showing the server default as if it still applied.
    val activeIndex = selectedIndex
    val label =
        group.title ?: group.options
            .getOrNull(activeIndex.coerceAtLeast(0))
            ?.label
            .orEmpty()

    Box {
        GlideDropdownFilterChip(
            label = label,
            selected = selectedIndex >= 0,
            onClick = { expanded = true },
            modifier = modifier,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            group.options.forEachIndexed { index, option ->
                DpadSelectedFocus(selected = index == activeIndex) {
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        modifier = Modifier.dpadFocusHighlight(),
                        onClick = {
                            expanded = false
                            onSelected(index)
                        },
                        leadingIcon =
                            if (index == activeIndex) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }
}
