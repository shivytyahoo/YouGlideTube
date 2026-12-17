package io.github.shivytyahoo.glidetube.ui.components.shared

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * One request to type text on a D-pad surface, where the system keyboard never rises for a
 * remote-focused field. The TV shell provides the handler behind [LocalDpadTextEntry] and
 * answers with its letter keyboard; [onSubmit] receives the typed text once.
 */
class DpadTextEntryRequest(
    val title: String,
    val initialText: String,
    val submitLabel: String? = null,
    val onSubmit: (String) -> Unit,
)

/** Opens the shell's letter keyboard for a [DpadTextEntryRequest]; null where typing is native. */
val LocalDpadTextEntry = staticCompositionLocalOf<((DpadTextEntryRequest) -> Unit)?> { null }

/**
 * A text field that stays honest on a D-pad: with a letter keyboard provided it renders as a
 * focusable row showing the current value and opens that keyboard on select, instead of a
 * field the remote can focus but never type into. Everywhere else it is the plain
 * [OutlinedTextField] it replaces, pixel for pixel.
 */
@Composable
fun GlideDpadTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    singleLine: Boolean = false,
    enabled: Boolean = true,
    isError: Boolean = false,
    leadingIcon: ImageVector? = null,
) {
    val openKeyboard = LocalDpadTextEntry.current
    if (!LocalDpadNavigation.current || openKeyboard == null) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it) } },
            singleLine = singleLine,
            enabled = enabled,
            isError = isError,
            leadingIcon =
                leadingIcon?.let { icon ->
                    {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                        )
                    }
                },
            modifier = modifier,
        )
        return
    }
    val shape = MaterialTheme.shapes.extraSmall
    val borderColor =
        when {
            isError -> MaterialTheme.colorScheme.error
            enabled -> MaterialTheme.colorScheme.outline
            else -> MaterialTheme.colorScheme.outlineVariant
        }
    Surface(
        onClick = {
            openKeyboard(
                DpadTextEntryRequest(
                    title = label,
                    initialText = value,
                    onSubmit = onValueChange,
                ),
            )
        },
        enabled = enabled,
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, borderColor),
        modifier =
            modifier
                .dpadFocusHighlight(shape)
                .semantics {
                    contentDescription = if (value.isBlank()) label else "$label: $value"
                },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leadingIcon?.let { icon ->
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp).padding(end = 4.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                        if (isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box {
                    Text(
                        text = value.ifBlank { placeholder.orEmpty() },
                        style = MaterialTheme.typography.bodyLarge,
                        color =
                            if (value.isBlank()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        maxLines = if (singleLine) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
