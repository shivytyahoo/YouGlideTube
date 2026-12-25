package io.github.shivytyahoo.glidetube.ui.tv.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItemDefaults
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.chrisbanes.haze.HazeState
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.ui.components.PlayingWaveform
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.GlideTab
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.icon
import io.github.shivytyahoo.glidetube.ui.components.music.common.LocalMusicNowPlayingAnimates
import io.github.shivytyahoo.glidetube.ui.components.shared.dpadFocusHighlight
import io.github.shivytyahoo.glidetube.ui.theme.morpheGlassFill
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TV_NOTIFICATIONS_ROUTE
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TV_SETTINGS_ROUTE
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens

/**
 * The TV navigation rail: M3's wide rail with the user's tabs, and Notifications and Settings at
 * its foot, Settings last. It expands
 * with labels while it holds focus and lies over the content, which is laid out against the collapsed
 * width, so expanding never moves the page.
 *
 * Focus enters on the selected destination when it comes from the screen edge the rail sits on (a
 * D-pad press, or the shell's Back); that edge is the right one in a right-to-left language. Any other entry is Compose handing out initial focus after the focused item went away, which
 * would otherwise land here as the first item on screen, so it goes to [onOtherEntry] when that takes it.
 */
@Composable
fun TvNavRail(
    tabs: List<GlideTab>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    focusRequester: FocusRequester,
    onOtherEntry: () -> Boolean,
    modifier: Modifier = Modifier,
    nowPlayingTitle: String? = null,
    onOpenNowPlaying: () -> Unit = {},
    /** The glass blur's state, null with battery saver: the rail stays solid then. */
    hazeState: HazeState? = null,
) {
    val state = rememberWideNavigationRailState()
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(hasFocus) {
        if (hasFocus) state.expand() else state.collapse()
    }
    val expanded = state.targetValue == WideNavigationRailValue.Expanded
    val selectedRequester = remember { FocusRequester() }
    // Explicit foot routes: geometric search cannot see a tab scrolled out of the
    // rail's tab column, so Down from the last tab and Up from the foot are wired.
    val lastTabRequester = remember { FocusRequester() }
    // Now Playing owns its requester: sharing the last tab's made one of the two
    // unreachable by the wired Down/Up chain (and Down skipped it entirely).
    val nowPlayingRequester = remember { FocusRequester() }
    val notificationsRequester = remember { FocusRequester() }
    val settingsRequester = remember { FocusRequester() }
    val towardRail = railFocusDirection(LocalLayoutDirection.current)
    val colors = MaterialTheme.colorScheme
    // The mobile nav pill's glass, thinned the same way: the rail blurs the frozen
    // background behind it instead of sitting on a solid fill. The blur's source is
    // the background layers only, so it renders once over static content.
    val isDark = colors.background.luminance() < 0.5f
    val glass = colors.surfaceVariant.copy(alpha = if (isDark) 0.22f else 0.45f)
    val railContainerColor =
        when {
            hazeState != null -> Color.Transparent
            expanded -> colors.surfaceContainer
            else -> colors.background
        }

    WideNavigationRail(
        modifier =
            modifier
                .fillMaxHeight()
                .onFocusChanged {
                    hasFocus = it.hasFocus
                    onFocusChanged(it.hasFocus)
                }.focusRequester(focusRequester)
                .focusProperties {
                    onEnter = {
                        val redirected = requestedFocusDirection != towardRail && onOtherEntry()
                        if (!redirected) selectedRequester.requestFocus()
                    }
                    onExit = { if (requestedFocusDirection == towardRail) cancelFocusChange() }
                }.focusGroup()
                .then(if (hazeState != null) Modifier.morpheGlassFill(glass, RectangleShape, hazeState) else Modifier),
        state = state,
        colors = WideNavigationRailDefaults.colors(containerColor = railContainerColor),
        contentPadding = PaddingValues(0.dp),
    ) {
        // The rail owns its full height instead of asking M3's arrangement to place separate
        // children: with every tab present, their combined height exceeds shorter TV viewports,
        // and an arrangement can only put the foot below the screen. Here the logo and foot keep
        // their measured heights inside the overscan-safe area, while only the tabs scroll.
        Column(
            modifier =
                Modifier
                    .fillMaxHeight()
                    .padding(vertical = LocalTvDimens.current.overscanVertical),
        ) {
            TvRailLogo()
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
            ) {
                // Music keeps playing under the browse screens; its entry sits right under Music (after the last
                // tab when Music is hidden) and is the one stop away from the full player.
                val nowPlayingAfter = tabs.lastOrNull { it == GlideTab.Music } ?: tabs.lastOrNull()
                val nowPlayingFollowsLastTab = nowPlayingTitle != null && nowPlayingAfter == tabs.lastOrNull()
                tabs.forEach { tab ->
                    val selected = tab.route == selectedRoute
                    TvRailItem(
                        selected = selected,
                        icon = tab.icon(selected),
                        label = stringResource(tab.labelRes),
                        expanded = expanded,
                        onClick = { onSelect(tab.route) },
                        modifier =
                            (if (selected) Modifier.focusRequester(selectedRequester) else Modifier)
                                .then(
                                    if (tab == tabs.lastOrNull()) {
                                        Modifier
                                            .focusRequester(lastTabRequester)
                                            .focusProperties {
                                                down =
                                                    if (nowPlayingFollowsLastTab) {
                                                        nowPlayingRequester
                                                    } else {
                                                        notificationsRequester
                                                    }
                                            }
                                    } else {
                                        Modifier
                                    },
                                ),
                    )
                    if (tab == nowPlayingAfter && nowPlayingTitle != null) {
                        TvRailNowPlayingItem(
                            title = nowPlayingTitle,
                            expanded = expanded,
                            onClick = onOpenNowPlaying,
                            modifier =
                                Modifier
                                    .focusRequester(nowPlayingRequester)
                                    .then(
                                        if (tab == tabs.lastOrNull()) {
                                            Modifier.focusProperties {
                                                up = lastTabRequester
                                                down = notificationsRequester
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                        )
                    }
                }
            }
            // Notifications and Settings stay outside the scrolling tabs, pinned to the rail's
            // floor together with Settings last, as the official TV rail places it.
            Column {
                val nowPlayingAfterLastTab =
                    nowPlayingTitle != null &&
                        (tabs.lastOrNull { it == GlideTab.Music } ?: tabs.lastOrNull()) == tabs.lastOrNull()
                val notificationsSelected = selectedRoute == TV_NOTIFICATIONS_ROUTE
                TvRailItem(
                    selected = notificationsSelected,
                    icon = if (notificationsSelected) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                    label = stringResource(R.string.notifications),
                    expanded = expanded,
                    onClick = { onSelect(TV_NOTIFICATIONS_ROUTE) },
                    modifier =
                        (if (notificationsSelected) Modifier.focusRequester(selectedRequester) else Modifier)
                            .focusRequester(notificationsRequester)
                            .focusProperties {
                                up = if (nowPlayingAfterLastTab) nowPlayingRequester else lastTabRequester
                                down = settingsRequester
                            },
                )
                val settingsSelected = selectedRoute == TV_SETTINGS_ROUTE
                TvRailItem(
                    selected = settingsSelected,
                    icon = if (settingsSelected) Icons.Filled.Settings else Icons.Outlined.Settings,
                    label = stringResource(R.string.settings),
                    expanded = expanded,
                    onClick = { onSelect(TV_SETTINGS_ROUTE) },
                    modifier =
                        (if (settingsSelected) Modifier.focusRequester(selectedRequester) else Modifier)
                            .focusRequester(settingsRequester)
                            .focusProperties { up = notificationsRequester },
                )
            }
        }
    }
}

/**
 * One destination on [TvNavRail], in M3's rail item colours. M3's own rail item draws its ripple on
 * the indicator and passes it presses alone, so it never shows focus; a Surface draws the theme's
 * focus ring on its pill shape instead. Collapsed it shows the icon, expanded the label beside it.
 */
@Composable
private fun TvRailItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WideNavigationRailItemDefaults.colors()
    TvRailItemLayout(
        selected = selected,
        expanded = expanded,
        onClick = onClick,
        modifier = modifier,
        icon = { Icon(imageVector = icon, contentDescription = label) },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.selectedTextColor else colors.unselectedTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The rail's entry for the music that is playing: the music lists' playing bars in the accent colour
 * (they move only while it plays and nothing covers the screens), and "Now playing" over the song.
 */
@Composable
private fun TvRailNowPlayingItem(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvRailSessionItem(
        modifier = modifier,
        heading = stringResource(R.string.tv_rail_now_playing),
        title = title,
        description = stringResource(R.string.tv_rail_now_playing_description, title),
        expanded = expanded,
        onClick = onClick,
    ) {
        // The bars animate only while the rail is open: collapsed, the item is a 64 dp icon
        // and the infinite transition would keep producing frames under every scroll.
        PlayingWaveform(color = MaterialTheme.colorScheme.primary, animate = expanded && LocalMusicNowPlayingAnimates.current)
    }
}

/** A rail entry for something playing: [icon] in the icons' box, then [heading] in the accent colour over [title]. */
@Composable
private fun TvRailSessionItem(
    modifier: Modifier = Modifier,
    heading: String,
    title: String,
    description: String,
    expanded: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    TvRailItemLayout(
        selected = false,
        expanded = expanded,
        onClick = onClick,
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = description },
        icon = {
            Box(modifier = Modifier.size(NowPlayingIconSize), contentAlignment = Alignment.Center) { icon() }
        },
    ) {
        Column {
            Text(
                text = heading,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TvRailItemLayout(
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: @Composable () -> Unit,
    label: @Composable () -> Unit,
) {
    val colors = WideNavigationRailItemDefaults.colors()
    val motion = MaterialTheme.motionScheme
    val dimens = LocalTvDimens.current
    Surface(
        selected = selected,
        onClick = onClick,
        modifier =
            modifier
                .padding(horizontal = dimens.railItemHorizontalMargin, vertical = 4.dp)
                .dpadFocusHighlight(CircleShape),
        shape = CircleShape,
        color = if (selected) colors.selectedIndicatorColor else Color.Transparent,
        contentColor = if (selected) colors.selectedIconColor else colors.unselectedIconColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = dimens.railItemHorizontalPadding, vertical = dimens.railItemVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(motion.defaultEffectsSpec()) + expandHorizontally(motion.defaultSpatialSpec()),
                exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastSpatialSpec()),
            ) {
                Box(
                    modifier =
                        Modifier
                            .widthIn(max = RailLabelMaxWidth)
                            .padding(start = 12.dp, end = 8.dp),
                ) { label() }
            }
        }
    }
}

/** The brand badge at the rail's head, hidden when the Show app logo setting is off. */
@Composable
private fun TvRailLogo() {
    val context = LocalContext.current
    val preferences =
        remember(context) {
            io.github.shivytyahoo.glidetube.data.local
                .PlayerPreferences(context)
        }
    val showLogo by preferences.showAppLogoIcon
        .collectAsStateWithLifecycle(initialValue = true)
    if (!showLogo) return
    val dimens = LocalTvDimens.current
    Box(modifier = Modifier.padding(start = dimens.railItemHorizontalMargin, top = 8.dp, bottom = 8.dp)) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(width = dimens.railLogoWidth, height = dimens.railLogoHeight),
        )
    }
}

/** The bars sit in the same box as the other items' icons, so the labels line up. */
private val NowPlayingIconSize = 24.dp

/** Keeps a long song title from widening the open rail past M3's wide-rail width. */
private val RailLabelMaxWidth = 200.dp

/** The D-pad direction that points from the content toward the rail, which sits at the start edge. */
fun railFocusDirection(layoutDirection: LayoutDirection): FocusDirection =
    if (layoutDirection == LayoutDirection.Rtl) FocusDirection.Right else FocusDirection.Left
