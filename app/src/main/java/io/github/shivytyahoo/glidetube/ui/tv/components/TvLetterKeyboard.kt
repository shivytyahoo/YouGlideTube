package io.github.shivytyahoo.glidetube.ui.tv.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusRing
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift
import kotlinx.coroutines.launch

private val TvLetterKeyWidth = 60.dp
private val TvLetterKeyHeight = 46.dp
private val TvLetterKeyMinHeight = 24.dp
private val TvLetterKeySpacing = 8.dp
private val TvLetterKeyMinSpacing = 4.dp

/**
 * The key height that fits [rowCount] rows into [availableHeight]: full height on a
 * tall TV, scaled down on 480dp and 360dp panels so the submit row is never clipped,
 * and never below the minimum a remote target can shrink to (the column scrolls then).
 */
internal fun tvLetterKeyHeight(
    availableHeight: Dp,
    rowCount: Int,
): Dp {
    if (rowCount <= 0 || availableHeight == Dp.Infinity) return TvLetterKeyHeight
    val spacing = tvLetterKeySpacing(availableHeight, rowCount)
    return ((availableHeight - spacing * (rowCount - 1)) / rowCount)
        .coerceIn(TvLetterKeyMinHeight, TvLetterKeyHeight)
}

/** The key width that fits six keys into [availableWidth], never wider than [preferred]. */
internal fun tvLetterKeyWidth(
    availableWidth: Dp,
    preferred: Dp,
    spacing: Dp,
): Dp {
    if (availableWidth == Dp.Infinity) return preferred
    return ((availableWidth - spacing * 5) / 6).coerceIn(TvLetterKeyMinWidth, preferred)
}

private val TvLetterKeyMinWidth = 36.dp

internal fun tvLetterKeySpacing(
    availableHeight: Dp,
    rowCount: Int,
): Dp {
    if (rowCount <= 1 || availableHeight == Dp.Infinity) return TvLetterKeySpacing
    if (availableHeight >= TvLetterKeyHeight * rowCount + TvLetterKeySpacing * (rowCount - 1)) {
        return TvLetterKeySpacing
    }
    // On the shortest panels the gaps give way before the keys do: nine minimum-height
    // rows fit a 360dp comment panel only once the spacing shrinks below its usual floor.
    val roomForGaps = availableHeight - TvLetterKeyMinHeight * rowCount
    return (roomForGaps / (rowCount - 1)).coerceIn(0.dp, TvLetterKeyMinSpacing)
}

/**
 * The TV letter keyboard: letters and digits in a remote-driven grid, with space, delete,
 * clear and a submit key under them. It answers to the D-pad alone, so typing never depends
 * on the TV raising a system keyboard — the failure the search screen kept shipping.
 *
 * [allowCaseToggle] adds a case key beside the submit key and starts in lowercase;
 * [punctuation] adds one row of punctuation keys. Both stay off for search, which keeps
 * its exact layout; the comment composer turns both on.
 */
@Composable
internal fun TvLetterKeyboard(
    onKey: (Char) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    submitLabel: String = stringResource(R.string.search),
    allowCaseToggle: Boolean = false,
    punctuation: String = "",
    keyWidth: Dp = TvLetterKeyWidth,
    initialFocusRequester: FocusRequester? = null,
) {
    var uppercase by rememberSaveable { mutableStateOf(!allowCaseToggle) }
    val rows = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".chunked(6)
    val rowCount = rows.size + (if (punctuation.isNotEmpty()) 1 else 0) + 2
    BoxWithConstraints(modifier = modifier) {
        val keyHeight = tvLetterKeyHeight(maxHeight, rowCount)
        val spacing = tvLetterKeySpacing(maxHeight, rowCount)
        // Six keys and their gaps share the width on offer: at 640 dp the fixed 60 dp
        // keys crowded out the suggestions beside them.
        val scaledKeyWidth = tvLetterKeyWidth(maxWidth, keyWidth, spacing)
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            rows.forEachIndexed { rowIndex, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    row.forEachIndexed { index, ch ->
                        val shown = if (uppercase || !ch.isLetter()) ch else ch.lowercaseChar()
                        TvLetterKey(
                            label = shown.toString(),
                            modifier =
                                Modifier
                                    .width(scaledKeyWidth)
                                    .then(
                                        if (rowIndex == 0 && index == 0 && initialFocusRequester != null) {
                                            Modifier.focusRequester(initialFocusRequester)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            onClick = { onKey(shown) },
                            keyHeight = keyHeight,
                        )
                    }
                }
            }
            if (punctuation.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    punctuation.forEach { ch ->
                        TvLetterKey(
                            label = ch.toString(),
                            modifier = Modifier.width(scaledKeyWidth),
                            onClick = { onKey(ch) },
                            keyHeight = keyHeight,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                TvLetterKey(
                    label = stringResource(R.string.search_key_space),
                    modifier = Modifier.width(scaledKeyWidth * 2 + spacing),
                    onClick = onSpace,
                    keyHeight = keyHeight,
                )
                TvLetterKey(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Backspace,
                            contentDescription = stringResource(R.string.search_key_delete),
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    modifier = Modifier.width(scaledKeyWidth * 2 + spacing),
                    onClick = onBackspace,
                    keyHeight = keyHeight,
                )
                TvLetterKey(
                    label = stringResource(R.string.clear),
                    modifier = Modifier.width(scaledKeyWidth * 2 + spacing),
                    onClick = onClear,
                    keyHeight = keyHeight,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
                if (allowCaseToggle) {
                    TvLetterKey(
                        label =
                            stringResource(
                                if (uppercase) R.string.tv_keyboard_lowercase else R.string.tv_keyboard_uppercase,
                            ),
                        modifier = Modifier.width(scaledKeyWidth * 2 + spacing),
                        onClick = { uppercase = !uppercase },
                        keyHeight = keyHeight,
                    )
                }
                TvLetterKey(
                    label = submitLabel,
                    modifier =
                        Modifier.width(
                            if (allowCaseToggle) {
                                scaledKeyWidth * 4 + spacing * 3
                            } else {
                                scaledKeyWidth * 6 + spacing * 5
                            },
                        ),
                    onClick = onSubmit,
                    keyHeight = keyHeight,
                )
            }
        }
    }
}

/** One key of the TV letter keyboard: a focusable surface in the TV buttons' own style. */
@Composable
private fun TvLetterKey(
    modifier: Modifier = Modifier,
    label: String? = null,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    keyHeight: Dp = TvLetterKeyHeight,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Surface(
        onClick = onClick,
        modifier =
            modifier
                .bringIntoViewRequester(bringIntoView)
                .onFocusChanged { if (it.isFocused) scope.launch { bringIntoView.bringIntoView() } }
                .dpadFocusRing(RoundedCornerShape(10.dp))
                .focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        interactionSource = interactionSource,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(keyHeight),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                icon()
            } else {
                Text(text = label.orEmpty(), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
