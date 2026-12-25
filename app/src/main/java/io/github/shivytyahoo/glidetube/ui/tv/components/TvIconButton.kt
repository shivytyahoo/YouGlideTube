package io.github.shivytyahoo.glidetube.ui.tv.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusRing
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift

/** Color set for [TvIconButton]; defaults come from the active theme. */
@Immutable
data class TvIconButtonColors(
    val container: Color,
    val content: Color,
    val activeContainer: Color,
    val activeContent: Color,
)

/**
 * Round focusable icon button for TV transport rows and toolbars.
 * [active] marks a latched toggle (captions on, autoplay on, …).
 * [colors] overrides the theme-token defaults for surfaces with their own
 * color system (e.g. the palette-tinted music player).
 * [buttonSize] and [iconSize] let one button stand out, such as play/pause in
 * a transport row; both default to the standard TV icon-button size.
 */
@Composable
fun TvIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    focusRequester: FocusRequester? = null,
    colors: TvIconButtonColors? = null,
    buttonSize: Dp = 56.dp,
    iconSize: Dp = 28.dp,
    onFocusChanged: (Boolean) -> Unit = {},
    /** While true the icon is replaced by a spinner, as on a buffering play/pause. */
    loading: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val resolved =
        colors ?: TvIconButtonColors(
            container = MaterialTheme.colorScheme.surfaceContainerHigh,
            content = MaterialTheme.colorScheme.onSurface,
            activeContainer = MaterialTheme.colorScheme.primary,
            activeContent = MaterialTheme.colorScheme.onPrimary,
        )
    val contentColor =
        when {
            !enabled -> resolved.content.copy(alpha = 0.38f)
            active -> resolved.activeContent
            else -> resolved.content
        }

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier =
            modifier
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .onFocusChanged { onFocusChanged(it.isFocused) }
                .dpadFocusRing(CircleShape)
                .focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
        shape = CircleShape,
        color = if (active) resolved.activeContainer else resolved.container,
        contentColor = contentColor,
        interactionSource = interactionSource,
    ) {
        Box(
            modifier = Modifier.size(buttonSize),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(iconSize),
                    color = contentColor,
                    strokeWidth = 3.dp,
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}
