package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.tv.components.TvLetterKeyboard

/**
 * The TV comment composer: the typed text above the app's own letter keyboard. The system
 * keyboard never rises for a remote-focused field on this TV, so the composer never offers
 * the list's text field — typing happens here, on keys the D-pad drives, and Post submits.
 */
@Composable
internal fun TvCommentComposer(
    onPost: (String, (Boolean) -> Unit) -> Unit,
    onCancel: () -> Unit,
    onPosted: () -> Unit,
    modifier: Modifier = Modifier,
    submitLabel: String = stringResource(R.string.post_comment),
    titleText: String = stringResource(R.string.write_a_comment),
    initialText: String = "",
    placeholderText: String = stringResource(R.string.add_comment_placeholder),
    failureText: String = stringResource(R.string.comment_post_failed),
) {
    var text by rememberSaveable(initialText) { mutableStateOf(initialText) }
    var posting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val firstKeyRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    LaunchedEffect(Unit) { firstKeyRequester.requestFocus() }
    LaunchedEffect(text) { scrollState.scrollTo(scrollState.maxValue) }
    Column(modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onCancel,
                modifier = Modifier.dpadFocusHighlight(CircleShape),
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                )
            }
        }
        Text(
            text = text.ifBlank { placeholderText },
            style = MaterialTheme.typography.bodyLarge,
            color =
                if (text.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp, max = 96.dp)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (failed) {
            Text(
                text = failureText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
            )
        }
        TvLetterKeyboard(
            onKey = { ch ->
                text += ch
                failed = false
            },
            onSpace = {
                text += " "
                failed = false
            },
            onBackspace = { text = text.dropLast(1) },
            onClear = { text = "" },
            onSubmit = {
                if (text.isBlank() || posting) return@TvLetterKeyboard
                posting = true
                onPost(text.trim()) { posted ->
                    posting = false
                    if (posted) {
                        onPosted()
                    } else {
                        failed = true
                    }
                }
            },
            submitLabel = submitLabel,
            allowCaseToggle = true,
            punctuation = ".,!?'-",
            keyWidth = 54.dp,
            initialFocusRequester = firstKeyRequester,
            modifier = Modifier.weight(1f).padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        )
        if (posting) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                Spacer(Modifier.weight(1f))
            }
        }
    }
}
