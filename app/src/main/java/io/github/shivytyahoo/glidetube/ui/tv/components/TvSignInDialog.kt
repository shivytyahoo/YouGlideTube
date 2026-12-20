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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.screens.settings.account.launchGoogleSignIn

/**
 * The TV sign-in prompt: the same WebView Google sign-in as everywhere else, with
 * guest mode one Back press away. The sign-in button takes focus on open.
 */
@Composable
fun TvSignInDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val signInFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { signInFocus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tv_signin_title)) },
        text = { Text(stringResource(R.string.tv_signin_text)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    launchGoogleSignIn(context)
                },
                modifier = Modifier.focusRequester(signInFocus).dpadFocusHighlight(),
            ) {
                Text(stringResource(R.string.sign_in))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.dpadFocusHighlight()) {
                Text(stringResource(R.string.dismiss))
            }
        },
    )
}
