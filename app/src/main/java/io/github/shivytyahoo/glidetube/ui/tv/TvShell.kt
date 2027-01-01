package io.github.shivytyahoo.glidetube.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavGraph
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import dev.chrisbanes.haze.HazeState
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.music.model.MusicTrack
import io.github.shivytyahoo.glidetube.ui.TabScrollEventBus
import io.github.shivytyahoo.glidetube.ui.components.layout.GlideBottomInsets
import io.github.shivytyahoo.glidetube.ui.components.layout.LocalFlowBottomInsets
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaMiniBarDefaults
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeViewModel
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.music.MusicViewModel
import io.github.shivytyahoo.glidetube.ui.screens.search.SearchViewModel
import io.github.shivytyahoo.glidetube.ui.screens.subscriptions.SubscriptionsViewModel
import io.github.shivytyahoo.glidetube.ui.tv.components.TvNavRail
import io.github.shivytyahoo.glidetube.ui.tv.components.railFocusDirection
import io.github.shivytyahoo.glidetube.ui.tv.music.TvMiniPlayer
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TvNavHost
import io.github.shivytyahoo.glidetube.ui.tv.navigation.TvNavigation
import io.github.shivytyahoo.glidetube.ui.tv.theme.LocalTvDimens
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * TV browse shell: content laid out against the collapsed rail width, with the mini player floating
 * over its bottom edge; the rail lies over both, so its focus expansion never reflows the page. Coming
 * back from the rail returns focus to the item it left.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TvShell(
    navigation: TvNavigation,
    needsOnboarding: Boolean = false,
    navController: NavHostController,
    homeViewModel: HomeViewModel,
    musicViewModel: MusicViewModel,
    musicPlayerViewModel: MusicPlayerViewModel,
    subscriptionsViewModel: SubscriptionsViewModel,
    searchViewModel: SearchViewModel,
    onPlayVideo: (Video) -> Unit,
    onPlayPlaylist: (videos: List<Video>, startIndex: Int, title: String, shuffle: Boolean) -> Unit,
    onPlayVideoId: (String) -> Unit,
    shortsContentEnabled: Boolean = true,
    disableShortsPlayer: Boolean = false,
    activeMusicTrack: MusicTrack?,
    onExpandMusic: () -> Unit,
    onDismissMusic: () -> Unit,
    modifier: Modifier = Modifier,
    /** The glass blur's state, null with battery saver: the rail stays solid then. */
    hazeState: HazeState? = null,
) {
    val dimens = LocalTvDimens.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    // A destination's route is its pattern, arguments included; the shell compares bare routes,
    // so the query part is dropped before anything below reads it.
    val currentRoute = backStackEntry?.destination?.route?.substringBefore("?")
    val rootRoutes = navigation.rootRoutes
    val isOnDetailRoute = currentRoute != null && currentRoute !in rootRoutes
    var lastRoot by rememberSaveable { mutableStateOf(navigation.startTab.route) }
    LaunchedEffect(currentRoute) {
        if (currentRoute != null && currentRoute in rootRoutes) lastRoot = currentRoute
    }
    val currentRoot = currentRoute?.takeIf { it in rootRoutes } ?: lastRoot
    val backStack by navController.currentBackStack.collectAsStateWithLifecycle()
    val isOnboarding =
        tvOnboardingVisible(
            needsOnboarding = needsOnboarding,
            currentRoute = currentRoute,
            backStackRoutes = backStack.map { it.destination.route?.substringBefore("?") },
        )
    val miniPlayerShown = rememberUpdatedState(activeMusicTrack != null)
    // Phone pages pad their ends by these insets, so they scroll clear of the floating mini player here too.
    val bottomInsets =
        remember(dimens) {
            GlideBottomInsets(
                systemInset = mutableStateOf(0.dp),
                barHeight = mutableStateOf(0.dp),
                barShown = mutableStateOf(false),
                miniPlayerHeight = mutableStateOf(MediaMiniBarDefaults.Height + dimens.overscanVertical),
                miniPlayerShown = miniPlayerShown,
                barFraction = { 0f },
                miniPlayerFraction = { if (miniPlayerShown.value) 1f else 0f },
            )
        }
    var railHasFocus by remember { mutableStateOf(false) }
    // Set when the rail took focus only because the page had nothing to hold it yet, as while it loads;
    // the page takes it back once it can, unless the remote has been used in the rail since.
    var railHoldsFocusForPage by remember { mutableStateOf(false) }
    var contentHasFocus by remember { mutableStateOf(false) }
    val railFocusRequester = remember { FocusRequester() }
    val pageFocusRequester = remember { FocusRequester() }
    val miniPlayerFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val layoutDirection = LocalLayoutDirection.current
    val contentFocusRequester = remember { FocusRequester() }

    // Registered before the NavHost, so a page's own Back (a settings sub-page, a list mode) and the
    // NavHost's pop come first: a detail route pops, another root returns to the start tab. Only on the
    // start tab itself does Back reach this, moving focus to the rail, and from the rail the app exits.
    BackHandler(enabled = !isOnDetailRoute && currentRoot == navigation.startTab.route && !railHasFocus) {
        railFocusRequester.requestFocus(railFocusDirection(layoutDirection))
    }

    // A reselect issued while a detail page sits over the root cannot be delivered
    // yet: the root screen is not composed, so its TabScrollEventBus collector is not
    // listening. Remember it and emit once the pop lands back on the root; drop it if
    // the user moves to another root instead.
    var pendingReselectRoute by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentRoute, pendingReselectRoute) {
        val pending = pendingReselectRoute ?: return@LaunchedEffect
        when {
            currentRoute == pending -> {
                pendingReselectRoute = null
                TabScrollEventBus.emitScrollToTop(pending)
            }

            currentRoute != null && currentRoute in rootRoutes -> {
                pendingReselectRoute = null
            }
        }
    }

    fun navigateToRoot(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Navigating to a root with restoreState brings back the pages last opened over it, so the root the
    // remote is already under, and the start root (always at the bottom of the stack), are popped to instead.
    fun selectRoot(route: String) {
        // Already on the root itself: the screen is listening, so the reselect scrolls
        // it up and refreshes it right away, exactly as tapping the tab does on the phone.
        if (route == currentRoute) {
            TabScrollEventBus.emitScrollToTop(route)
            return
        }
        // On a detail page under the root (a channel, playlist, artist, ...): popping
        // back used to be all TV did, so the root just reappeared stale — no scroll, no
        // refresh — while the phone's tab tap refreshes it. Pop, then deliver the same
        // reselect once the root is back on top, so it scrolls up and refreshes too.
        if (route == currentRoot || route == navigation.startTab.route) {
            val popped = navController.popBackStack(route, inclusive = false, saveState = true)
            if (!popped) navigateToRoot(route)
            pendingReselectRoute = route
            return
        }
        navigateToRoot(route)
    }

    // Choosing a destination on the rail hands focus to the page, which closes the rail. It waits for the
    // page that is leaving to finish its crossfade (it stays focusable until then) or, on a reselect, for
    // the page's own scroll back to the top, so the restored focus doesn't pull it back down.
    // The route is read from the back stack when the selection happens: the rail's items keep the click
    // handlers of their first composition, which saw no route yet.
    var pageFocusRequest by remember { mutableStateOf<PageFocusRequest?>(null) }

    fun selectFromRail(route: String) {
        val reselect =
            route ==
                navController.currentBackStackEntry
                    ?.destination
                    ?.route
                    ?.substringBefore("?")
        // On a reselect the scroll event must not be emitted yet: the focus effect below
        // subscribes only after recomposition, so an event emitted here is missed and
        // focus waits out the whole timeout. The effect emits it once subscribed.
        if (!reselect) selectRoot(route)
        pageFocusRequest = PageFocusRequest(route, afterScroll = reselect)
    }
    LaunchedEffect(pageFocusRequest) {
        val request = pageFocusRequest ?: return@LaunchedEffect
        if (request.afterScroll) {
            coroutineScope {
                val scrolled = async { TabScrollEventBus.scrollToTopEvents.first { it == request.route } }
                TabScrollEventBus.emitScrollToTop(request.route)
                withTimeoutOrNull(PAGE_SCROLL_WAIT_MS) { scrolled.await() }
            }
        } else {
            navController.visibleEntries.first { entries -> entries.count { it.destination !is NavGraph } <= 1 }
        }
        if (railHasFocus) railHoldsFocusForPage = !contentFocusRequester.requestFocus()
        pageFocusRequest = null
    }

    // Onboarding is full-screen: no rail, no mini player, no browse focus machinery.
    if (isOnboarding) {
        CompositionLocalProvider(LocalFlowBottomInsets provides bottomInsets) {
            TvNavHost(
                navController = navController,
                startRoute = "onboarding",
                onboardingTargetRoute = navigation.startTab.route,
                homeViewModel = homeViewModel,
                musicViewModel = musicViewModel,
                musicPlayerViewModel = musicPlayerViewModel,
                subscriptionsViewModel = subscriptionsViewModel,
                searchViewModel = searchViewModel,
                onPlayVideo = onPlayVideo,
                onPlayPlaylist = onPlayPlaylist,
                onPlayVideoId = onPlayVideoId,
                shortsContentEnabled = shortsContentEnabled,
                disableShortsPlayer = disableShortsPlayer,
                onSelectRoot = ::selectRoot,
                modifier = modifier.fillMaxSize(),
            )
        }
        return
    }
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(start = dimens.railCollapsedWidth)
                    .onFocusChanged { contentHasFocus = it.hasFocus }
                    // A page composes its first focusable item when its data arrives, which is a new
                    // layout; until something holds focus, each one offers focus to the page, so the
                    // remote starts on the content instead of the rail.
                    .onGloballyPositioned {
                        if ((!railHasFocus || railHoldsFocusForPage) && !contentHasFocus) contentFocusRequester.requestFocus()
                    }.focusRequester(contentFocusRequester)
                    .focusRestorer()
                    .focusGroup(),
        ) {
            CompositionLocalProvider(LocalFlowBottomInsets provides bottomInsets) {
                TvNavHost(
                    navController = navController,
                    startRoute = navigation.startTab.route,
                    homeViewModel = homeViewModel,
                    musicViewModel = musicViewModel,
                    musicPlayerViewModel = musicPlayerViewModel,
                    subscriptionsViewModel = subscriptionsViewModel,
                    searchViewModel = searchViewModel,
                    onPlayVideo = onPlayVideo,
                    onPlayPlaylist = onPlayPlaylist,
                    onPlayVideoId = onPlayVideoId,
                    shortsContentEnabled = shortsContentEnabled,
                    disableShortsPlayer = disableShortsPlayer,
                    onSelectRoot = ::selectRoot,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .focusRequester(pageFocusRequester)
                            .focusRestorer()
                            .focusGroup()
                            // A page's last row can sit under the floating mini player, where the D-pad
                            // finds nothing below it, so Down that moves nowhere goes to the mini player.
                            .onKeyEvent { event ->
                                if (activeMusicTrack == null || !event.isPress(Key.DirectionDown)) return@onKeyEvent false
                                if (!focusManager.moveFocus(FocusDirection.Down)) miniPlayerFocusRequester.requestFocus()
                                true
                            },
                )
            }
            activeMusicTrack?.let { track ->
                TvMiniPlayer(
                    track = track,
                    onExpand = onExpandMusic,
                    onDismiss = onDismissMusic,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = dimens.overscanHorizontal)
                            .padding(bottom = dimens.overscanVertical)
                            .focusRequester(miniPlayerFocusRequester)
                            // An item under the bar is not above it either, so Up that moves nowhere goes back
                            // into the page, which pivots the item it lands on into view above the bar.
                            .onKeyEvent { event ->
                                if (!event.isPress(Key.DirectionUp)) return@onKeyEvent false
                                if (!focusManager.moveFocus(FocusDirection.Up)) pageFocusRequester.requestFocus()
                                true
                            },
                )
            }
        }
        AnimatedVisibility(
            visible = railHasFocus,
            enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(WideNavigationRailDefaults.colors().modalScrimColor),
            )
        }
        TvNavRail(
            tabs = navigation.tabs,
            selectedRoute = currentRoot,
            onSelect = ::selectFromRail,
            onFocusChanged = {
                railHasFocus = it
                if (!it) railHoldsFocusForPage = false
            },
            focusRequester = railFocusRequester,
            onOtherEntry = { contentFocusRequester.requestFocus().also { taken -> railHoldsFocusForPage = !taken } },
            nowPlayingTitle = activeMusicTrack?.title,
            onOpenNowPlaying = onExpandMusic,
            hazeState = hazeState,
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .onPreviewKeyEvent {
                        railHoldsFocusForPage = false
                        false
                    },
        )
    }
}

/**
 * Onboarding owns the shell only before browsing starts. A null current route while the
 * shell is being restored over a browse back stack must not recreate the onboarding graph.
 */
internal fun tvOnboardingVisible(
    needsOnboarding: Boolean,
    currentRoute: String?,
    backStackRoutes: List<String?>,
): Boolean =
    needsOnboarding &&
        backStackRoutes.none { it != null && it != "onboarding" } &&
        (currentRoute == null || currentRoute == "onboarding")

private fun KeyEvent.isPress(key: Key): Boolean = this.key == key && type == KeyEventType.KeyDown

/** The longest a rail reselect waits for the page to report it is back at the top. */
private const val PAGE_SCROLL_WAIT_MS = 1_000L

/** A rail selection whose page should take focus once [route] is settled. */
private class PageFocusRequest(
    val route: String,
    val afterScroll: Boolean,
)
