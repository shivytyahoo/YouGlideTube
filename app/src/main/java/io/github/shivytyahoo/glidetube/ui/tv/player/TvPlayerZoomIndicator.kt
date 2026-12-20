package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.screens.player.state.PlayerScreenState
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContent
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimPanel
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import kotlinx.coroutines.delay

/** Hides the read-out on its own after each resize press, as the phone's zoom effect does. */
@Composable
internal fun TvZoomIndicatorEffect(screenState: PlayerScreenState) {
    LaunchedEffect(screenState.zoomIndicatorSequence) {
        if (!screenState.showZoomIndicator) return@LaunchedEffect
        delay(if (screenState.zoomScale > 1.02f) 900 else 600)
        screenState.showZoomIndicator = false
    }
}

/**
 * The resize read-out, as the phone player's zoom pill: the mode just cycled to. The TV needs
 * one of its own — on a 16:9 screen a 16:9 video looks identical in Fit and Zoom to fill, so
 * without it that press has no visible answer at all.
 */
@Composable
internal fun BoxScope.TvPlayerZoomIndicator(screenState: PlayerScreenState) {
    val label =
        when (screenState.resizeMode) {
            1 -> stringResource(R.string.resize_zoom_fill)
            2 -> stringResource(R.string.resize_zoom_2x)
            3 -> stringResource(R.string.resize_stretch)
            else -> stringResource(R.string.resize_fit)
        }
    AnimatedVisibility(
        visible = screenState.showZoomIndicator,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = LocalTvDimens.current.overscanVertical),
    ) {
        Surface(
            color = PlayerScrimPanel,
            shape = CircleShape,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = PlayerScrimContent,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
