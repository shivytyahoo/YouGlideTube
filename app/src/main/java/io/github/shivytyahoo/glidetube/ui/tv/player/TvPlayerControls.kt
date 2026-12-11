package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.SponsorBlockSegment
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaSeekBar
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.PlayerControlActions
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.ScrimEdge
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.playerEdgeScrim
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContent
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContentSecondary
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimEdgeGradient
import io.github.shivytyahoo.glidetube.ui.tv.components.TvIconButton
import io.github.shivytyahoo.glidetube.ui.tv.components.TvIconButtonColors
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import io.github.shivytyahoo.glidetube.utils.formatDuration
import org.schabi.newpipe.extractor.stream.StreamSegment

private val TransportSpacing = 12.dp
private val TransportPlaySize = 72.dp
private val TransportPlayIconSize = 40.dp
private val SeekTimeSpacing = 12.dp
private val ScrimLeadIn = 48.dp
private val UpNextLeadIn = 48.dp
private val SeekLeadIn = 64.dp

/** The panels and toggles the TV control row opens; the play actions come in [PlayerControlActions]. */
internal class TvPlayerUtilityActions(
    val onCaptions: () -> Unit,
    val onSave: () -> Unit,
    val onComments: () -> Unit,
    val onLiveChat: () -> Unit,
    val onInfo: () -> Unit,
    val onSettings: () -> Unit,
    val onDownload: () -> Unit,
    val onLike: () -> Unit,
    val onDislike: () -> Unit,
    val isLiked: Boolean = false,
    val isDisliked: Boolean = false,
    val onResize: () -> Unit = {},
    /** The phone player's mode, plus the TV-only stretch mode: 0 fit, 1 zoom to fill, 2 two-x, 3 stretch. */
    val resizeMode: Int = 0,
)

/**
 * TV's player controls, laid out like the official TV player's bottom bar: the seek bar spans the
 * width with the elapsed and total time at its ends, the transport sits at the bottom-left with a
 * large round play/pause, and the actions sit at the bottom-right as separate round buttons. The
 * title, channel and subscribe live in the top-left overlay; the focused button's name is one line
 * under the bar. No animation runs while the bar is visible beyond the shared focus lift.
 */
@Composable
internal fun BoxScope.TvPlayerControls(
    visible: Boolean,
    seekOnly: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isLive: Boolean,
    subtitlesAvailable: Boolean,
    subtitlesOn: Boolean,
    positionMs: () -> Long,
    durationMs: () -> Long,
    scrubTargetMs: Long?,
    bufferedFraction: Float,
    chapters: List<StreamSegment>,
    sponsorSegments: List<SponsorBlockSegment>,
    sponsorColors: Map<String, Color>,
    playActions: PlayerControlActions,
    utilityActions: TvPlayerUtilityActions,
    seekBarFocusRequester: FocusRequester,
    playPauseFocusRequester: FocusRequester,
    channelFocusRequester: FocusRequester,
    channelLinked: Boolean,
    onSeekBarFocusChanged: (Boolean) -> Unit,
    upNextShown: Boolean,
    upNext: @Composable () -> Unit,
    /** The Like button's count, as the phone's like pill shows it; null hides the count. */
    likeCountText: String? = null,
) {
    val dimens = LocalTvDimens.current
    val motion = MaterialTheme.motionScheme
    var focusedLabel by remember { mutableStateOf<String?>(null) }
    val reportFocus: (String, Boolean) -> Unit = { label, focused ->
        focusedLabel = nextFocusedUtilityLabel(focusedLabel, label, focused)
    }
    // Labels are read here, in composition: the focus callbacks run outside it.
    val previousLabel = stringResource(R.string.previous)
    val playPauseLabel = stringResource(if (isPlaying) R.string.pause else R.string.play)
    val nextLabel = stringResource(R.string.next)
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter = fadeIn(motion.defaultEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it / 4 },
        exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { it / 4 },
    ) {
        // The phone player's edge scrim (D4: the one gradient the redesign allows, in the player). It starts
        // well above the title so the text sits on enough of it over a bright frame. The up-next row needs
        // that height for its cards, so while it is open the title steps aside. Seeking with the controls
        // hidden shows the seek bar alone, on a shallow scrim.
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .playerEdgeScrim(ScrimEdge.Bottom, PlayerScrimEdgeGradient)
                    .padding(
                        start = dimens.overscanHorizontal,
                        end = dimens.overscanHorizontal,
                        top =
                            when {
                                seekOnly -> SeekLeadIn
                                upNextShown -> UpNextLeadIn
                                else -> ScrimLeadIn
                            },
                        bottom = dimens.overscanVertical,
                    ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val displayedPositionMs = { scrubTargetMs ?: positionMs() }
            val chapterTitle by remember(chapters) {
                derivedStateOf {
                    val positionSeconds = displayedPositionMs() / 1_000L
                    chapters.lastOrNull { it.startTimeSeconds <= positionSeconds }?.title
                }
            }
            chapterTitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelLarge,
                    color = PlayerScrimContentSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!isLive) {
                // Whole seconds only, so the bar recomposes at most once a second; the scrub
                // target is a key because the displayed position lambda closes over it.
                val positionSeconds by remember(scrubTargetMs) {
                    derivedStateOf { ((scrubTargetMs ?: positionMs()) / 1_000L).toInt() }
                }
                val durationSeconds by remember { derivedStateOf { (durationMs() / 1_000L).toInt() } }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatDuration(positionSeconds.coerceAtLeast(0)),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (scrubTargetMs != null) MaterialTheme.colorScheme.primary else PlayerScrimContent,
                    )
                    MediaSeekBar(
                        value = {
                            val duration = durationMs()
                            if (duration > 0) (displayedPositionMs().toFloat() / duration).coerceIn(0f, 1f) else 0f
                        },
                        onValueChange = {},
                        chapters = chapters,
                        sponsorSegments = sponsorSegments,
                        sponsorColors = sponsorColors,
                        duration = durationMs(),
                        bufferedValue = bufferedFraction,
                        modifier =
                            Modifier
                                .weight(1f)
                                .padding(horizontal = SeekTimeSpacing)
                                .focusRequester(seekBarFocusRequester)
                                .onFocusChanged { onSeekBarFocusChanged(it.isFocused) }
                                // Up from the seek bar goes to the channel button above it.
                                .focusProperties { if (channelLinked && !upNextShown) up = channelFocusRequester },
                    )
                    Text(
                        text = formatDuration(durationSeconds.coerceAtLeast(0)),
                        style = MaterialTheme.typography.labelLarge,
                        color = PlayerScrimContentSecondary,
                    )
                }
            }
            AnimatedVisibility(
                visible = !seekOnly,
                enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
                exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(TransportSpacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvIconButton(
                                icon = Icons.Rounded.SkipPrevious,
                                contentDescription = previousLabel,
                                onClick = playActions.onPrevious,
                                onFocusChanged = { focused -> reportFocus(previousLabel, focused) },
                            )
                            TvIconButton(
                                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = playPauseLabel,
                                onClick = playActions.onPlayPause,
                                focusRequester = playPauseFocusRequester,
                                colors =
                                    TvIconButtonColors(
                                        container = MaterialTheme.colorScheme.primary,
                                        content = MaterialTheme.colorScheme.onPrimary,
                                        activeContainer = MaterialTheme.colorScheme.primary,
                                        activeContent = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                buttonSize = TransportPlaySize,
                                iconSize = TransportPlayIconSize,
                                onFocusChanged = { focused -> reportFocus(playPauseLabel, focused) },
                                loading = isBuffering,
                            )
                            TvIconButton(
                                icon = Icons.Rounded.SkipNext,
                                contentDescription = nextLabel,
                                onClick = playActions.onNext,
                                onFocusChanged = { focused -> reportFocus(nextLabel, focused) },
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TvPlayerUtilities(
                            isLive = isLive,
                            subtitlesAvailable = subtitlesAvailable,
                            subtitlesOn = subtitlesOn,
                            actions = utilityActions,
                            likeCountText = likeCountText,
                            onFocusChanged = reportFocus,
                        )
                    }
                    Text(
                        text = focusedLabel.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = PlayerScrimContent,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        minLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    // The row opens on Down from the controls, so it is composed only once someone asks for it.
                    if (upNextShown) {
                        upNext()
                    } else {
                        Text(
                            text = stringResource(R.string.up_next),
                            style = MaterialTheme.typography.labelLarge,
                            color = PlayerScrimContentSecondary,
                        )
                    }
                }
            }
        }
    }
}
