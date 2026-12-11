package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.model.SponsorBlockSegment
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.ui.components.shared.ChannelAvatarImage
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaPlaybackControls
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaSeekBar
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.PlayerControlActions
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.ScrimEdge
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.playerEdgeScrim
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContent
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContentSecondary
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimEdgeGradient
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import io.github.shivytyahoo.glidetube.utils.formatDuration
import org.schabi.newpipe.extractor.stream.StreamSegment

private val AvatarSize = 28.dp
private val ChannelNameMaxWidth = 240.dp
private val ChannelButtonPadding = PaddingValues(start = 6.dp, end = 16.dp)
private val TransportWidth = 320.dp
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
    val onSubscribe: () -> Unit = {},
    val isSubscribed: Boolean = false,
)

/**
 * TV's player controls, built from the phone player's parts: its edge scrim behind everything, the
 * title block, the current chapter and the phone's seek bar, then the music player's M3E transport and
 * a connected group of tonal buttons for the panels.
 */
@Composable
internal fun BoxScope.TvPlayerControls(
    visible: Boolean,
    seekOnly: Boolean,
    video: Video,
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
    onSeekBarFocusChanged: (Boolean) -> Unit,
    upNextShown: Boolean,
    upNext: @Composable () -> Unit,
    onChannelClick: () -> Unit,
    /** The Like button's count, as the phone's like pill shows it; null hides the count. */
    likeCountText: String? = null,
) {
    val dimens = LocalTvDimens.current
    val channelFocusRequester = remember { FocusRequester() }
    val channelLinked = video.channelId.isNotBlank()
    val motion = MaterialTheme.motionScheme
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
            // The title lives in the top-left overlay now; the controls below the scrubber are
            // three groups: channel, description and subscribe on the left, transport in the
            // centre, and the actions on the right.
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
                            .fillMaxWidth()
                            .focusRequester(seekBarFocusRequester)
                            .onFocusChanged { onSeekBarFocusChanged(it.isFocused) }
                            // Up from the seek bar goes to the channel button above it.
                            .focusProperties { if (channelLinked && !upNextShown) up = channelFocusRequester },
                )
                TvPlayerTimes(positionMs = displayedPositionMs, durationMs = durationMs, scrubbing = scrubTargetMs != null)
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
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (channelLinked) {
                                TvPlayerChannelButton(video = video, onClick = onChannelClick, focusRequester = channelFocusRequester)
                                TvPlayerTextButton(
                                    text = stringResource(R.string.description),
                                    icon = Icons.Outlined.Info,
                                    onClick = utilityActions.onInfo,
                                )
                                TvPlayerTextButton(
                                    text =
                                        stringResource(
                                            if (utilityActions.isSubscribed) R.string.subscribed else R.string.subscribe,
                                        ),
                                    onClick = utilityActions.onSubscribe,
                                )
                            } else {
                                TvPlayerTextButton(
                                    text = stringResource(R.string.description),
                                    icon = Icons.Outlined.Info,
                                    onClick = utilityActions.onInfo,
                                )
                            }
                        }
                        MediaPlaybackControls(
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            onPreviousClick = playActions.onPrevious,
                            onPlayPauseToggle = playActions.onPlayPause,
                            onNextClick = playActions.onNext,
                            playPauseFocusRequester = playPauseFocusRequester,
                            modifier = Modifier.width(TransportWidth),
                        )
                        TvPlayerUtilities(
                            isLive = isLive,
                            subtitlesAvailable = subtitlesAvailable,
                            subtitlesOn = subtitlesOn,
                            actions = utilityActions,
                            likeCountText = likeCountText,
                            modifier = Modifier.weight(1f),
                        )
                    }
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

/** A labelled tonal button in the left control group, such as Description or Subscribe. */
@Composable
private fun TvPlayerTextButton(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        interactionSource = interactionSource,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = Modifier.focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                modifier = Modifier.size(20.dp).padding(end = 8.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvPlayerChannelButton(
    video: Video,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
) {
    val interactionSource = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        interactionSource = interactionSource,
        contentPadding = ChannelButtonPadding,
        modifier =
            Modifier
                .focusRequester(focusRequester)
                .focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
    ) {
        ChannelAvatarImage(
            url = video.channelThumbnailUrl,
            contentDescription = null,
            modifier =
                Modifier
                    .size(AvatarSize)
                    .clip(CircleShape),
        )
        Text(
            text = video.channelName,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).widthIn(max = ChannelNameMaxWidth),
        )
    }
}

/** Elapsed and total time, recomposed once a second at most. */
@Composable
private fun TvPlayerTimes(
    positionMs: () -> Long,
    durationMs: () -> Long,
    scrubbing: Boolean,
) {
    val positionSeconds by remember { derivedStateOf { (positionMs() / 1_000L).toInt() } }
    val durationSeconds by remember { derivedStateOf { (durationMs() / 1_000L).toInt() } }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = formatDuration(positionSeconds.coerceAtLeast(0)),
            style = MaterialTheme.typography.labelLarge,
            color = if (scrubbing) MaterialTheme.colorScheme.primary else PlayerScrimContent,
        )
        Text(
            text = formatDuration(durationSeconds.coerceAtLeast(0)),
            style = MaterialTheme.typography.labelLarge,
            color = PlayerScrimContentSecondary,
        )
    }
}
