/*
 * Maintained by Shivyt | YouGlideTube
 *
 * This file is part of YouGlideTube (https://github.com/shivytyahoo/YouGlideTube).
 */

package io.github.shivytyahoo.glidetube.ui.components.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R

private val StateIconContainerSize = 96.dp
private val StateIconSize = 44.dp

/**
 * Failure state for any surface, with a single retry affordance.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GlideErrorState(
    error: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    /** Offered only when a fresh YouTube session may get past the error; null hides the action. */
    onResetSession: (() -> Unit)? = null,
) {
    // On a D-pad the error takes focus on Retry, so the remote is never left hunting for it.
    val retryFocusRequester = remember { FocusRequester() }
    val dpad = LocalDpadNavigation.current
    LaunchedEffect(Unit) {
        if (dpad) runCatching { retryFocusRequester.requestFocus() }
    }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlideStateIcon(icon = Icons.Outlined.Error, tint = MaterialTheme.colorScheme.error)
            Text(
                text = error,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Button(
                onClick = onRetry,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.dpadFocusHighlight().focusRequester(retryFocusRequester),
            ) {
                Text(stringResource(R.string.action_retry))
            }
            if (onResetSession != null) {
                OutlinedButton(
                    onClick = onResetSession,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.dpadFocusHighlight(),
                ) {
                    Text(stringResource(R.string.diagnostics_reset_session))
                }
            }
        }
    }
}

/**
 * Empty state for any surface. [icon] and [subtitle] are optional so a bare
 * "nothing here yet" line stays a one-liner at the call site.
 */
@Composable
fun GlideEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
    /** A focusable way onward, so an empty state is never a dead end for the remote. */
    onRetry: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                GlideStateIcon(icon = icon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            action?.invoke()
            if (onRetry != null) {
                Button(onClick = onRetry, modifier = Modifier.dpadFocusHighlight()) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        }
    }
}

/**
 * The icon of an empty, error or message state, on the state container shape.
 */
@Composable
fun GlideStateIcon(
    icon: ImageVector,
    tint: Color,
) {
    Surface(
        shape = flowActionShape(),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.size(StateIconContainerSize),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(StateIconSize),
                tint = tint,
            )
        }
    }
}
