package io.github.shivytyahoo.glidetube.ui.tv.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift

private val TvLetterKeyWidth = 60.dp
private val TvLetterKeyHeight = 46.dp
private val TvLetterKeySpacing = 8.dp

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
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(TvLetterKeySpacing),
    ) {
        rows.forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(TvLetterKeySpacing)) {
                row.forEachIndexed { index, ch ->
                    val shown = if (uppercase || !ch.isLetter()) ch else ch.lowercaseChar()
                    TvLetterKey(
                        label = shown.toString(),
                        modifier =
                            Modifier
                                .width(keyWidth)
                                .then(
                                    if (rowIndex == 0 && index == 0 && initialFocusRequester != null) {
                                        Modifier.focusRequester(initialFocusRequester)
                                    } else {
                                        Modifier
                                    },
                                ),
                        onClick = { onKey(shown) },
                    )
                }
            }
        }
        if (punctuation.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(TvLetterKeySpacing)) {
                punctuation.forEach { ch ->
                    TvLetterKey(
                        label = ch.toString(),
                        modifier = Modifier.width(keyWidth),
                        onClick = { onKey(ch) },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(TvLetterKeySpacing)) {
            TvLetterKey(
                label = stringResource(R.string.search_key_space),
                modifier = Modifier.width(keyWidth * 2 + TvLetterKeySpacing),
                onClick = onSpace,
            )
            TvLetterKey(
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Backspace,
                        contentDescription = stringResource(R.string.search_key_delete),
                        modifier = Modifier.size(22.dp),
                    )
                },
                modifier = Modifier.width(keyWidth * 2 + TvLetterKeySpacing),
                onClick = onBackspace,
            )
            TvLetterKey(
                label = stringResource(R.string.clear),
                modifier = Modifier.width(keyWidth * 2 + TvLetterKeySpacing),
                onClick = onClear,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(TvLetterKeySpacing)) {
            if (allowCaseToggle) {
                TvLetterKey(
                    label =
                        stringResource(
                            if (uppercase) R.string.tv_keyboard_lowercase else R.string.tv_keyboard_uppercase,
                        ),
                    modifier = Modifier.width(keyWidth * 2 + TvLetterKeySpacing),
                    onClick = { uppercase = !uppercase },
                )
            }
            TvLetterKey(
                label = submitLabel,
                modifier =
                    Modifier.width(
                        if (allowCaseToggle) {
                            keyWidth * 4 + TvLetterKeySpacing * 3
                        } else {
                            keyWidth * 6 + TvLetterKeySpacing * 5
                        },
                    ),
                onClick = onSubmit,
            )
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
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        modifier = modifier.focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        interactionSource = interactionSource,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(TvLetterKeyHeight),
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
