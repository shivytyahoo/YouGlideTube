package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.LiveChatMessage
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift
import io.github.shivytyahoo.glidetube.ui.screens.player.dialogs.PlayerLiveChatColumn

/**
 * TV live chat: the shared message list with the inline text field replaced by a
 * "Write a message" action that opens the letter keyboard — the system keyboard never
 * rises on TV, so the shared composer could never be typed into. Back leaves the
 * keyboard first, then the panel, as in the comments panel.
 */
@Composable
internal fun TvLiveChatPanel(
    messages: List<LiveChatMessage>,
    isLoading: Boolean,
    onClose: () -> Unit,
    canSend: Boolean,
    onSendMessage: (String, (Boolean) -> Unit) -> Unit,
    onDeleteMessage: (LiveChatMessage, (Boolean) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    var composing by remember { mutableStateOf(false) }
    BackHandler(enabled = composing) { composing = false }
    Column(modifier.fillMaxSize()) {
        if (composing) {
            TvCommentComposer(
                onPost = onSendMessage,
                onCancel = { composing = false },
                onPosted = { composing = false },
                submitLabel = stringResource(R.string.send_live_chat_message),
                titleText = stringResource(R.string.live_chat),
                placeholderText = stringResource(R.string.live_chat_message_placeholder),
                failureText = stringResource(R.string.live_chat_send_failed),
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                PlayerLiveChatColumn(
                    messages = messages,
                    isLoading = isLoading,
                    onClose = onClose,
                    canSend = canSend,
                    onSendMessage = onSendMessage,
                    onDeleteMessage = onDeleteMessage,
                    showInlineComposer = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (canSend) {
                val interactionSource = remember { MutableInteractionSource() }
                Surface(
                    onClick = { composing = true },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
                            .focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    interactionSource = interactionSource,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Forum, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.live_chat_message_placeholder),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}
