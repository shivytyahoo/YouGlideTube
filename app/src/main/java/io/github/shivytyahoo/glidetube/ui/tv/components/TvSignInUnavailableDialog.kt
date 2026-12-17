package io.github.shivytyahoo.glidetube.ui.tv.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight

/**
 * The TV answer to a sign-in prompt: there is no TV sign-in flow yet, and the phone's
 * login activity must never launch on a TV. The dismiss button takes focus on open so
 * the remote can always leave.
 */
@Composable
fun TvSignInUnavailableDialog(onDismiss: () -> Unit) {
    val dismissFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { dismissFocus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tv_signin_unavailable_title)) },
        text = { Text(stringResource(R.string.tv_signin_unavailable_text)) },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.focusRequester(dismissFocus).dpadFocusHighlight(),
            ) {
                Text(stringResource(R.string.dismiss))
            }
        },
    )
}
