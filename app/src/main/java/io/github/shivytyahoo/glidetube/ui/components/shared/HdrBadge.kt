package io.github.shivytyahoo.glidetube.ui.components.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.player.state.HdrBadgeState
import io.github.shivytyahoo.glidetube.player.state.displaySupportsHdr

/**
 * The HDR badge for the watch player: a small pill in the video's top-left corner, shown only
 * while an HDR track is playing on a display that can actually show HDR — and only briefly, for
 * a few seconds after the HDR video starts or switches to HDR. The state layer owns that timing
 * and the Show HDR badge setting, so by the time [state] reaches here it is already the badge
 * to render. It is a plain [MediaTextBadge] with no click handling and no focus, so it never
 * blocks the controls above it or steals D-pad focus on TV.
 */
@Composable
fun HdrBadge(
    state: HdrBadgeState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Re-checked whenever the playing track changes: a new video is the only moment the display
    // could have changed without a recomposition already happening for it.
    val hdrSupported = remember(state) { context.displaySupportsHdr() }
    if (!hdrSupported || state == HdrBadgeState.NONE) return
    MediaTextBadge(
        text =
            if (state == HdrBadgeState.HDR_60) {
                stringResource(R.string.hdr_badge_60fps)
            } else {
                stringResource(R.string.hdr_badge)
            },
        modifier = modifier,
    )
}
