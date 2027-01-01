package io.github.shivytyahoo.glidetube.ui.tv.components

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.flow.filter

/**
 * The focus trap for a TV bottom sheet: focus enters the sheet when it opens and is
 * pulled back whenever it drops out (a reload, a content swap, a recomposition) while
 * [isOpen] holds — the same loop [TvSidePanelSurface] runs, so a request that races
 * the sheet's enter animation is retried instead of stranding the remote on the page
 * behind it. Disabled, the content draws exactly as it would without the trap.
 */
@Composable
internal fun TvSheetFocusTrap(
    enabled: Boolean,
    isOpen: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val focusRequester = remember { FocusRequester() }
    var sheetHasFocus by remember { mutableStateOf(false) }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusGroup()
                .focusProperties { onExit = { cancelFocusChange() } }
                .onFocusChanged { sheetHasFocus = it.hasFocus },
    ) {
        content()
    }
    val currentIsOpen by androidx.compose.runtime.rememberUpdatedState(isOpen)
    LaunchedEffect(Unit) {
        snapshotFlow { currentIsOpen && !sheetHasFocus }
            .filter { it }
            .collect { focusRequester.requestFocus() }
    }
}
