package io.github.shivytyahoo.glidetube.ui.components.shorts

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.shared.ChannelAvatarImage
import io.github.shivytyahoo.glidetube.ui.components.shared.FocusLiftDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.focusLift
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.controls.PlayerPillIconButton
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimContent
import io.github.shivytyahoo.glidetube.ui.theme.PlayerScrimPanel

private const val DISC_SPIN_MS = 4_000
private val RailSpacing = 16.dp
private val RailButtonSize = 44.dp
private val RailIconSize = 24.dp
private val RailLabelSpacing = 2.dp
private val SoundDiscSize = 36.dp
private val SoundDiscRim = 3.dp

/** The rail's sizes at one screen height; [compact] is for short (TV) screens. */
internal data class ShortsRailMetrics(
    val buttonSize: Dp,
    val iconSize: Dp,
    val spacing: Dp,
    val labelHeight: Dp,
    val discSize: Dp,
)

/**
 * The full rail is about 460dp tall, so on a 360dp screen its top (Like) is clipped
 * away. The compact rail shrinks buttons, labels, spacing and the disc to fit.
 */
internal fun shortsRailMetrics(compact: Boolean): ShortsRailMetrics =
    if (compact) {
        ShortsRailMetrics(36.dp, 20.dp, 4.dp, 14.dp, 24.dp)
    } else {
        ShortsRailMetrics(RailButtonSize, RailIconSize, RailSpacing, 18.dp, SoundDiscSize)
    }

/** The rail's total height with [labelledActions] labelled buttons plus the disc. */
internal fun shortsRailHeight(
    compact: Boolean,
    labelledActions: Int = 5,
): Dp {
    val metrics = shortsRailMetrics(compact)
    val actions = (metrics.buttonSize + RailLabelSpacing + metrics.labelHeight) * labelledActions
    return actions + metrics.discSize + metrics.spacing * labelledActions
}

/** The column of actions down a reel's right edge. Labels are the caller's: a count, a name, or nothing. */
@Composable
internal fun ShortsActionRail(
    isLiked: Boolean,
    likeLabel: String,
    onLikeClick: () -> Unit,
    commentLabel: String,
    onCommentsClick: () -> Unit,
    isSaved: Boolean,
    saveLabel: String,
    onSaveClick: () -> Unit,
    shareLabel: String,
    onShareClick: () -> Unit,
    moreLabel: String,
    onMoreClick: () -> Unit,
    channelAvatarUrl: String,
    channelName: String,
    isDiscSpinning: Boolean,
    modifier: Modifier = Modifier,
    /**
     * On a D-pad surface the rail is entered explicitly: the pager hands focus to the
     * first button through this, and Left on any button hands it back through
     * [pagerFocusRequester]. Both null keeps the touch path exactly as it was.
     */
    railFocusRequester: FocusRequester? = null,
    pagerFocusRequester: FocusRequester? = null,
    onRailFocusChanged: (Boolean) -> Unit = {},
    /** Short screen: smaller buttons, labels and spacing so Like stays on screen. */
    compact: Boolean = false,
) {
    val metrics = shortsRailMetrics(compact)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(metrics.spacing),
        modifier =
            modifier.then(
                if (railFocusRequester != null) {
                    Modifier
                        .onFocusChanged { onRailFocusChanged(it.hasFocus) }
                } else {
                    Modifier
                },
            ),
    ) {
        ShortsRailAction(
            icon = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
            label = likeLabel,
            contentDescription = stringResource(R.string.action_like),
            contentColor = if (isLiked) MaterialTheme.colorScheme.primary else PlayerScrimContent,
            onClick = onLikeClick,
            buttonModifier = railButtonModifier(railFocusRequester, pagerFocusRequester, isFirst = true),
            metrics = metrics,
        )
        ShortsRailAction(
            icon = Icons.Outlined.ChatBubbleOutline,
            label = commentLabel,
            contentDescription = stringResource(R.string.action_comments),
            onClick = onCommentsClick,
            buttonModifier = railButtonModifier(null, pagerFocusRequester),
            metrics = metrics,
        )
        ShortsRailAction(
            icon = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
            label = saveLabel,
            contentDescription = stringResource(R.string.action_save),
            contentColor = if (isSaved) MaterialTheme.colorScheme.primary else PlayerScrimContent,
            onClick = onSaveClick,
            buttonModifier = railButtonModifier(null, pagerFocusRequester),
            metrics = metrics,
        )
        ShortsRailAction(
            icon = Icons.Outlined.Share,
            label = shareLabel,
            contentDescription = stringResource(R.string.action_share),
            onClick = onShareClick,
            buttonModifier = railButtonModifier(null, pagerFocusRequester),
            metrics = metrics,
        )
        ShortsRailAction(
            icon = Icons.Rounded.MoreVert,
            label = moreLabel,
            contentDescription = stringResource(R.string.cd_more_options),
            onClick = onMoreClick,
            buttonModifier = railButtonModifier(null, pagerFocusRequester, isLast = true),
            metrics = metrics,
        )
        ShortsSoundDisc(
            avatarUrl = channelAvatarUrl,
            channelName = channelName,
            spinning = isDiscSpinning,
            discSize = metrics.discSize,
        )
    }
}

@Composable
private fun ShortsRailAction(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    contentColor: Color = PlayerScrimContent,
    buttonModifier: Modifier = Modifier,
    metrics: ShortsRailMetrics = shortsRailMetrics(compact = false),
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val interactionSource = remember { MutableInteractionSource() }
        PlayerPillIconButton(
            onClick = onClick,
            icon = icon,
            contentDescription = contentDescription,
            buttonSize = metrics.buttonSize,
            iconSize = metrics.iconSize,
            contentColor = contentColor,
            haptic = HapticFeedbackType.TextHandleMove,
            interactionSource = interactionSource,
            modifier = buttonModifier.focusLift(interactionSource, FocusLiftDefaults.SMALL_SCALE),
        )
        if (label.isNotBlank()) {
            Spacer(modifier = Modifier.height(RailLabelSpacing))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(shadow = ShortsOverlayDefaults.TextShadow),
                color = PlayerScrimContent,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/**
 * The first button takes the rail's entry requester; every button exits Left back to the
 * pager. On a D-pad surface the rail's other edges clamp: Up on Like, Down on More and
 * Right anywhere stay put instead of escaping to an off-screen page or the nav rail.
 */
private fun railButtonModifier(
    entryRequester: FocusRequester?,
    pagerFocusRequester: FocusRequester?,
    isFirst: Boolean = false,
    isLast: Boolean = false,
): Modifier {
    var modifier: Modifier = Modifier
    if (entryRequester != null) modifier = modifier.focusRequester(entryRequester)
    if (pagerFocusRequester != null) {
        modifier =
            modifier.focusProperties {
                left = pagerFocusRequester
                right = FocusRequester.Cancel
                if (isFirst) up = FocusRequester.Cancel
                if (isLast) down = FocusRequester.Cancel
            }
    }
    return modifier
}

/**
 * The channel's avatar as a record that turns while the reel plays. The transition is only
 * composed while it spins: a hidden or paused page must not own a running animation.
 */
@Composable
private fun ShortsSoundDisc(
    avatarUrl: String,
    channelName: String,
    spinning: Boolean,
    discSize: Dp = SoundDiscSize,
) {
    Box(
        modifier =
            Modifier
                .size(discSize)
                .background(PlayerScrimPanel, CircleShape)
                .padding(SoundDiscRim),
    ) {
        ChannelAvatarImage(
            url = avatarUrl,
            contentDescription = channelName,
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .then(if (spinning) spinningDiscModifier() else Modifier),
        )
    }
}

@Composable
private fun spinningDiscModifier(): Modifier {
    val transition = rememberInfiniteTransition(label = "album_spin")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(DISC_SPIN_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "album_rotation",
    )
    return Modifier.graphicsLayer { rotationZ = rotation }
}
