package io.github.shivytyahoo.glidetube.ui.tv.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.local.PlayerOverlayPreferences
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.local.SliderStyle
import io.github.shivytyahoo.glidetube.data.model.SponsorBlockSegment
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaSeekBar
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.PlayerControlActions
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.ScrimEdge
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.playerEdgeScrim
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContent
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContentSecondary
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimEdgeGradient
import io.github.shivytyahoo.glidetube.ui.tv.components.TvIconButton
import io.github.shivytyahoo.glidetube.ui.tv.components.TvIconButtonColors
import io.github.shivytyahoo.glidetube.ui.tv.player.state.TvOverlayMode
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

/** The expanded seek bar's row height, mirroring MediaSeekBar's expanded height. */
private val SeekRowHeight = 32.dp

/** The chapter title's height: one labelLarge line. */
private val ChapterTitleHeight = 20.dp

/** The focused button readout's height: one labelMedium line, kept by minLines = 1. */
private val FocusedLabelHeight = 16.dp

/** The LIVE row's height: one labelLarge line with its pill padding. */
private val LiveRowHeight = 32.dp

/** The gap between the bottom bar's rows, shared by its two columns. */
private val ControlsSpacing = 12.dp

/** The panels and toggles the TV control row opens; the play actions come in [PlayerControlActions]. */
internal class TvPlayerUtilityActions(
    val onCaptions: () -> Unit,
    val onSave: () -> Unit,
    val onComments: () -> Unit,
    val onLiveChat: () -> Unit,
    val onInfo: () -> Unit,
    val onSettings: () -> Unit,
    val onMore: () -> Unit = {},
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
 * Whether the top title block shows: with the transport or the seek bar alone, and never while
 * Up Next is open. The rail needs that height on a short screen, so the title steps aside
 * instead of letting the controls climb over it; it returns as soon as the rail closes.
 */
internal fun tvPlayerTitleVisible(
    mode: TvOverlayMode,
    upNextShown: Boolean,
): Boolean = (mode == TvOverlayMode.TRANSPORT || mode == TvOverlayMode.SEEK) && !upNextShown

/** How much of the top title block a screen height can carry beside the bottom bar. */
internal enum class TvTitleLayout { FULL, COMPACT, HIDDEN }

/**
 * At 360dp the title block and the controls cannot both fit, so the title steps aside
 * entirely; at 480dp (and at 540dp with a chapter line in the bar) only a one-line title
 * stays, without the meta line or the channel row. Taller screens keep the full block.
 */
internal fun tvPlayerTitleLayout(
    screenHeight: Dp,
    hasChapters: Boolean,
): TvTitleLayout =
    when {
        screenHeight <= 400.dp -> TvTitleLayout.HIDDEN
        screenHeight <= 480.dp -> TvTitleLayout.COMPACT
        hasChapters && screenHeight <= 560.dp -> TvTitleLayout.COMPACT
        else -> TvTitleLayout.FULL
    }

/** What asking for Up Next should do with the content the player currently holds. */
internal enum class TvUpNextRequest { SHOW, WAIT_FOR_LOAD, UNAVAILABLE }

/**
 * An empty rail is never shown: it would strand focus on a requester nothing attaches to,
 * block auto-hide, and swallow Down. While related videos are still loading the request is
 * remembered and honoured when they land; with nothing coming it is simply unavailable.
 */
internal fun tvUpNextRequest(
    hasContent: Boolean,
    isLoading: Boolean,
): TvUpNextRequest =
    when {
        hasContent -> TvUpNextRequest.SHOW
        isLoading -> TvUpNextRequest.WAIT_FOR_LOAD
        else -> TvUpNextRequest.UNAVAILABLE
    }

/** The bottom bar's row gap, tighter on short screens so the bar stays off the title. */
internal fun tvControlsSpacing(screenHeight: Dp): Dp = if (screenHeight <= 480.dp) 8.dp else ControlsSpacing

/** The scrim lead-in above the bar while Up Next is open, tighter on short screens. */
internal fun tvUpNextLeadIn(screenHeight: Dp): Dp = if (screenHeight <= 480.dp) 16.dp else UpNextLeadIn

/** The play/pause button's size, smaller on short screens. */
internal fun tvTransportPlaySize(screenHeight: Dp): Dp =
    when {
        screenHeight <= 400.dp -> 56.dp
        screenHeight <= 480.dp -> 64.dp
        else -> TransportPlaySize
    }

/**
 * The tallest the Up Next rail may grow: the screen minus everything else the bottom bar must
 * show while the rail is open — lead-in, chapter title, seek row, transport, the focused-button
 * readout and overscan. The rail scrolls inside the cap, so both its sections stay reachable on
 * a short screen instead of pushing the seek bar and transport up over the title. This assumes
 * the title is hidden while the rail is open (see [tvPlayerTitleVisible]); a screen shorter
 * than the chrome shows no rail rather than a broken one.
 */
internal fun tvUpNextMaxHeight(
    screenHeight: Dp,
    overscanVertical: Dp,
    hasChapters: Boolean,
    hasSeekBar: Boolean,
    /** A live stream swaps the seek row for its LIVE row, which takes the same room. */
    hasLiveRow: Boolean = false,
    /** Text rows grow with the viewer's font scale; the cap must reserve that growth. */
    fontScale: Float = 1f,
): Dp {
    val spacing = tvControlsSpacing(screenHeight)
    // One gap between each pair of the outer column's children: chapter title, seek or
    // live row, block.
    val outerChildren = (if (hasChapters) 1 else 0) + (if (hasSeekBar) 1 else 0) + (if (hasLiveRow) 1 else 0) + 1
    val chapterPart = if (hasChapters) ChapterTitleHeight * fontScale else 0.dp
    val seekPart = if (hasSeekBar) SeekRowHeight else 0.dp
    val livePart = if (hasLiveRow) LiveRowHeight * fontScale else 0.dp
    val chrome =
        tvUpNextLeadIn(screenHeight) + chapterPart + seekPart + livePart + spacing * (outerChildren - 1) +
            tvTransportPlaySize(screenHeight) + spacing + FocusedLabelHeight * fontScale + spacing +
            overscanVertical
    return (screenHeight - chrome).coerceAtLeast(0.dp)
}

/**
 * TV's player controls, laid out like the official TV player's bottom bar: the seek bar spans the
 * width with the elapsed and total time at its ends, the transport sits at the bottom-left with a
 * large round play/pause, and the actions sit at the bottom-right as separate round buttons. The
 * title, channel and subscribe live in the top-left overlay; the focused button's name is one line
 * under the bar. While Up Next is open the title steps aside and the rail is capped to the room
 * the screen has, scrolling inside it, so the bar can never climb over the title. No animation
 * runs while the bar is visible beyond the shared focus lift.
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
    /** Hoisted by the screen so reopening Up Next keeps its vertical scroll position. */
    upNextScrollState: ScrollState = rememberScrollState(),
    /** The screen's height: the Up Next rail is capped against it, so the bar never overflows it. */
    screenHeight: Dp,
    /** The rail, given the height cap it must fit and scroll inside. */
    upNext: @Composable (Dp) -> Unit,
    /** The Like button's count, as the phone's like pill shows it; null hides the count. */
    likeCountText: String? = null,
    isAtLiveEdge: Boolean = true,
    onGoLive: () -> Unit = {},
    showFrameStep: Boolean = false,
    onStepFrame: (Boolean) -> Unit = {},
) {
    var showRemaining by remember { mutableStateOf(false) }
    val dimens = LocalTvDimens.current
    val motion = MaterialTheme.motionScheme
    // The player-button toggles, fullscreen seek-bar width, slider style and frame-step
    // setting mean the same on TV as on a phone, so the bar reads them directly.
    val context = LocalContext.current
    val preferences = remember(context) { PlayerPreferences(context) }
    val overlayPreferences by preferences.overlayPreferences
        .collectAsStateWithLifecycle(initialValue = PlayerOverlayPreferences())
    val sliderStyle by preferences.sliderStyle.collectAsStateWithLifecycle(initialValue = SliderStyle.COMPACT)
    var focusedLabel by remember { mutableStateOf<String?>(null) }
    // The rail's cap, from this bar's own chrome: a live stream has no seek row, so its rail
    // gets that room back. Remembered on its inputs — never recomputed per frame.
    val fontScale = LocalDensity.current.fontScale
    val upNextMaxHeight =
        remember(screenHeight, dimens.overscanVertical, chapters.isNotEmpty(), isLive, fontScale) {
            tvUpNextMaxHeight(
                screenHeight = screenHeight,
                overscanVertical = dimens.overscanVertical,
                hasChapters = chapters.isNotEmpty(),
                hasSeekBar = !isLive,
                hasLiveRow = isLive,
                fontScale = fontScale,
            )
        }
    val controlsSpacing = tvControlsSpacing(screenHeight)
    val transportPlaySize = tvTransportPlaySize(screenHeight)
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
                                seekOnly -> if (screenHeight <= 480.dp) 16.dp else SeekLeadIn
                                upNextShown -> tvUpNextLeadIn(screenHeight)
                                screenHeight <= 480.dp -> 16.dp
                                else -> ScrimLeadIn
                            },
                        bottom = dimens.overscanVertical,
                    ),
            verticalArrangement = Arrangement.spacedBy(controlsSpacing),
        ) {
            val displayedPositionMs = { scrubTargetMs ?: positionMs() }
            val chapterTitle by remember(chapters, scrubTargetMs) {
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
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = overlayPreferences.fullscreenSeekbarHorizontalPaddingDp.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text =
                            if (showRemaining) {
                                "-" + formatDuration((durationSeconds - positionSeconds).coerceAtLeast(0))
                            } else {
                                formatDuration(positionSeconds.coerceAtLeast(0))
                            },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (scrubTargetMs != null) MaterialTheme.colorScheme.primary else PlayerScrimContent,
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .dpadFocusHighlight(CircleShape)
                                .focusProperties { left = FocusRequester.Cancel }
                                .clickable { showRemaining = !showRemaining }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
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
                        sliderStyle = sliderStyle,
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
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .dpadFocusHighlight(CircleShape)
                                .focusProperties { right = FocusRequester.Cancel }
                                .clickable { showRemaining = !showRemaining }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (isLive && !seekOnly) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.status_live),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isAtLiveEdge) MaterialTheme.colorScheme.primary else PlayerScrimContent,
                        modifier =
                            Modifier
                                .clip(CircleShape)
                                .dpadFocusHighlight(CircleShape)
                                .clickable(enabled = !isAtLiveEdge, onClick = onGoLive)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            AnimatedVisibility(
                visible = !seekOnly,
                enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
                exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(controlsSpacing)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(TransportSpacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (overlayPreferences.nextPrevButtonsEnabled) {
                                TvIconButton(
                                    modifier = Modifier.focusProperties { left = FocusRequester.Cancel },
                                    icon = Icons.Rounded.SkipPrevious,
                                    contentDescription = previousLabel,
                                    onClick = playActions.onPrevious,
                                    onFocusChanged = { focused -> reportFocus(previousLabel, focused) },
                                )
                            }
                            if (showFrameStep) {
                                val previousFrameLabel = stringResource(R.string.previous_frame)
                                TvIconButton(
                                    modifier =
                                        if (overlayPreferences.nextPrevButtonsEnabled) {
                                            Modifier
                                        } else {
                                            Modifier.focusProperties { left = FocusRequester.Cancel }
                                        },
                                    icon = Icons.Rounded.KeyboardArrowLeft,
                                    contentDescription = previousFrameLabel,
                                    onClick = { onStepFrame(false) },
                                    onFocusChanged = { focused -> reportFocus(previousFrameLabel, focused) },
                                )
                            }
                            TvIconButton(
                                modifier =
                                    if (overlayPreferences.nextPrevButtonsEnabled || showFrameStep) {
                                        Modifier
                                    } else {
                                        Modifier.focusProperties { left = FocusRequester.Cancel }
                                    },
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
                                buttonSize = transportPlaySize,
                                iconSize = TransportPlayIconSize * (transportPlaySize / TransportPlaySize),
                                onFocusChanged = { focused -> reportFocus(playPauseLabel, focused) },
                                loading = isBuffering,
                            )
                            if (showFrameStep) {
                                val nextFrameLabel = stringResource(R.string.next_frame)
                                TvIconButton(
                                    icon = Icons.Rounded.KeyboardArrowRight,
                                    contentDescription = nextFrameLabel,
                                    onClick = { onStepFrame(true) },
                                    onFocusChanged = { focused -> reportFocus(nextFrameLabel, focused) },
                                )
                            }
                            if (overlayPreferences.nextPrevButtonsEnabled) {
                                TvIconButton(
                                    icon = Icons.Rounded.SkipNext,
                                    contentDescription = nextLabel,
                                    onClick = playActions.onNext,
                                    onFocusChanged = { focused -> reportFocus(nextLabel, focused) },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        TvPlayerUtilities(
                            isLive = isLive,
                            subtitlesAvailable = subtitlesAvailable,
                            subtitlesOn = subtitlesOn,
                            actions = utilityActions,
                            likeCountText = likeCountText,
                            captionsButton =
                                !overlayPreferences.captionsButtonChosen || overlayPreferences.captionsEnabled,
                            commentsButton = overlayPreferences.commentsEnabled,
                            onFocusChanged = reportFocus,
                            modifier = Modifier.weight(1f),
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
                    // The rail is capped to the room the screen actually has and scrolls inside
                    // it: uncapped, its two sections push the seek bar and transport up over the
                    // title on a short screen. Focus still reaches every card — the scroll
                    // follows the focused card.
                    if (upNextShown) {
                        Box(
                            modifier =
                                Modifier
                                    .heightIn(max = upNextMaxHeight)
                                    .verticalScroll(upNextScrollState),
                        ) {
                            upNext(upNextMaxHeight)
                        }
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
