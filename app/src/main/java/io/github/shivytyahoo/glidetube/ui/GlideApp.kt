package io.github.shivytyahoo.glidetube.ui

import android.app.Activity
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.shivytyahoo.glidetube.MainActivity
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.player.DeepGlideManager
import io.github.shivytyahoo.glidetube.player.EnhancedMusicPlayerManager
import io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.player.SleepTimerManager
import io.github.shivytyahoo.glidetube.ui.components.equalizer.LocalEqualizerState
import io.github.shivytyahoo.glidetube.ui.components.layout.GlideBottomInsets
import io.github.shivytyahoo.glidetube.ui.components.layout.LocalFlowBottomInsets
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.GlideNavigationChrome
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.GlideNavigationDefaults
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.NavigationVisibility
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.flowUsesNavigationRail
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.rememberFlowNavigationScrollState
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.resolveDefaultFlowTab
import io.github.shivytyahoo.glidetube.ui.components.layout.navigation.visibleFlowTabs
import io.github.shivytyahoo.glidetube.ui.components.layout.topbar.ProvideFlowGlobalActions
import io.github.shivytyahoo.glidetube.ui.components.music.common.ProvideMusicPlaybackState
import io.github.shivytyahoo.glidetube.ui.components.music.sheet.LocalMusicMenus
import io.github.shivytyahoo.glidetube.ui.components.music.sheet.rememberMusicMenus
import io.github.shivytyahoo.glidetube.ui.components.musicplayer.common.canTurnLight
import io.github.shivytyahoo.glidetube.ui.components.musicplayer.sheet.rememberMusicPlayerSheetState
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalBatterySaver
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalMediaOpenOrigins
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaMiniBarDefaults
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaOpenOrigins
import io.github.shivytyahoo.glidetube.ui.components.shared.mediaMiniBarBounds
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.PlayerSheetValue
import io.github.shivytyahoo.glidetube.ui.components.videoplayer.rememberPlayerDraggableState
import io.github.shivytyahoo.glidetube.ui.screens.equalizer.EqualizerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.home.HomeViewModel
import io.github.shivytyahoo.glidetube.ui.screens.player.VideoPlayerViewModel
import io.github.shivytyahoo.glidetube.ui.screens.update.UPDATE_ROUTE
import io.github.shivytyahoo.glidetube.ui.screens.update.UpdateLaunchEffect
import io.github.shivytyahoo.glidetube.ui.theme.FestivalBackground
import io.github.shivytyahoo.glidetube.ui.theme.FestivalBackgroundLayer
import io.github.shivytyahoo.glidetube.ui.theme.MorpheCirclesBackground
import io.github.shivytyahoo.glidetube.ui.theme.ThemeMode
import io.github.shivytyahoo.glidetube.ui.theme.ThemeVariant
import io.github.shivytyahoo.glidetube.ui.utils.LocalWindowSizeClass
import io.github.shivytyahoo.glidetube.ui.utils.isMediumWidth
import kotlin.math.roundToInt

@UnstableApi
@Composable
fun GlideApp(
    currentTheme: ThemeMode,
    themeVariant: ThemeVariant,
    systemLightThemeMode: ThemeMode,
    systemDarkThemeMode: ThemeMode,
    deeplinkVideoId: String? = null,
    isShort: Boolean = false,
    isSharedLink: Boolean = false,
    openMusicPlayerRequest: Int = 0,
    onDeeplinkConsumed: () -> Unit = {},
    pendingRoute: String? = null,
    onPendingRouteConsumed: () -> Unit = {},
    onStartDestinationKnown: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? androidx.activity.ComponentActivity
    val navController = rememberNavController()
    val forwardNavigation = remember(navController) { ForwardNavigation(navController) }
    LaunchedEffect(navController) {
        navController.currentBackStack.collect { entries ->
            forwardNavigation.onBackStackChanged(entries.map { ForwardNavigation.reconstructRoute(it) })
        }
    }
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    val playerViewModel: VideoPlayerViewModel = hiltViewModel(activity!!)
    // Activity-scoped so the unread badge has exactly one collector for the whole shell.
    val equalizerViewModel: EqualizerViewModel = hiltViewModel(activity)
    val playerUiStateResult = playerViewModel.uiState.collectAsStateWithLifecycle()
    val playerUiState by playerUiStateResult

    val preferences = remember { PlayerPreferences(context) }
    val isHomeNavigationEnabled by preferences.homeNavigationEnabled.collectAsState(initial = true)
    val isShortsNavigationEnabled by preferences.effectiveShortsNavigationEnabled.collectAsState(initial = true)
    val isMusicNavigationEnabled by preferences.musicNavigationEnabled.collectAsState(initial = true)
    val isSearchNavigationEnabled by preferences.searchNavigationEnabled.collectAsState(initial = false)
    val animatedBackground by preferences.animatedBackground.collectAsState(initial = "none")
    val batterySaver by preferences.batterySaverEnabled.collectAsState(initial = false)
    val disableShortsPlayer by preferences.effectiveDisableShortsPlayer.collectAsState(initial = false)
    val musicPlayerBackgroundStyle by preferences.musicPlayerBackgroundStyle.collectAsState(
        initial = io.github.shivytyahoo.glidetube.data.local.MusicPlayerBackgroundStyle.BLUR_GRADIENT,
    )
    val musicPlayerFollowLightTheme by preferences.musicPlayerFollowLightTheme.collectAsState(initial = false)
    val navTabOrder by preferences.navTabOrder.collectAsState(initial = io.github.shivytyahoo.glidetube.data.local.DEFAULT_NAV_TAB_ORDER)
    val defaultNavTabIndex by preferences.defaultNavTabIndex.collectAsState(initial = 0)
    val subscriptionRefreshOnStartup by preferences.subscriptionRefreshOnStartup.collectAsState(initial = false)
    val bottomNavHideOnScroll by preferences.bottomNavHideOnScroll.collectAsState(initial = true)
    val sleepTimerCloseAppOnExpiry by preferences.sleepTimerCloseAppOnExpiry.collectAsState(
        initial = SleepTimerManager.preferredCloseAppOnExpiry,
    )
    val navigationVisibility =
        NavigationVisibility(
            home = isHomeNavigationEnabled,
            shorts = isShortsNavigationEnabled,
            music = isMusicNavigationEnabled,
            search = isSearchNavigationEnabled,
            categories = false,
        )
    val navigationTabs = remember(navTabOrder, navigationVisibility) { visibleFlowTabs(navTabOrder, navigationVisibility) }
    val defaultTab = resolveDefaultFlowTab(defaultNavTabIndex, navTabOrder, navigationVisibility)
    val defaultStartRoute = defaultTab.route

    // Mini Player Customizations
    val miniPlayerScale by preferences.miniPlayerScale.collectAsState(initial = 0.45f)
    val miniPlayerShowSkipControls by preferences.miniPlayerShowSkipControls.collectAsState(initial = false)
    val miniPlayerShowNextPrevControls by preferences.miniPlayerShowNextPrevControls.collectAsState(initial = false)
    val showRestoredMusicMiniPlayer by produceState<Boolean?>(initialValue = null, preferences) {
        preferences.showRestoredMusicMiniPlayer.collect { value = it }
    }

    // Offline Monitoring
    val currentRoute = remember { mutableStateOf(defaultStartRoute) }

    // Onboarding check. The stored answer stays live so completing setup also
    // releases the update check in this session; the graph's first destination
    // is latched below so that change cannot rebuild the back stack.
    val bypassOnboarding =
        remember(activity) {
            activity?.intent?.getBooleanExtra(MainActivity.EXTRA_BENCHMARK_BYPASS_ONBOARDING, false) == true
        }
    val onboardingDone by preferences.onboardingDone.collectAsStateWithLifecycle(initialValue = null)
    val needsOnboarding = onboardingDone?.let { !(bypassOnboarding || it) }
    var initialNeedsOnboarding by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        DeepGlideManager.initialize(context)
    }
    LaunchedEffect(needsOnboarding) {
        if (needsOnboarding != null && initialNeedsOnboarding == null) {
            initialNeedsOnboarding = needsOnboarding
            onStartDestinationKnown()
        }
    }

    GlideAppSideEffects(
        snackbarHostState = snackbarHostState,
        sleepTimerCloseAppOnExpiry = sleepTimerCloseAppOnExpiry,
        subscriptionRefreshOnStartup = subscriptionRefreshOnStartup,
    )

    HandleIncomingVideo(deeplinkVideoId, isShort, isSharedLink, navController, preferences, onDeeplinkConsumed)
    OfflineMonitor(context, navController, snackbarHostState, currentRoute)

    // A notification tap's post request: open the channel's Community tab on that post's comments.
    val pendingPostComments by GlobalPlayerState.pendingPostComments.collectAsStateWithLifecycle()
    LaunchedEffect(pendingPostComments) {
        val pending = pendingPostComments ?: return@LaunchedEffect
        navController.awaitGraph()
        val channelUrl =
            java.net.URLEncoder.encode("https://www.youtube.com/channel/${pending.channelId}", "UTF-8")
        val commentArg =
            pending.targetCommentId?.let { "&commentId=${java.net.URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        navController.navigate(
            "channel?url=$channelUrl&openPost=${java.net.URLEncoder.encode(pending.postId, "UTF-8")}$commentArg",
        )
        GlobalPlayerState.consumePendingPostComments()
    }

    // A summary notification's request to open the in-app Notifications section.
    val openNotificationsRequest by GlobalPlayerState.openNotificationsRequest.collectAsStateWithLifecycle()
    var lastOpenNotificationsRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(openNotificationsRequest) {
        if (openNotificationsRequest == lastOpenNotificationsRequest) return@LaunchedEffect
        lastOpenNotificationsRequest = openNotificationsRequest
        navController.awaitGraph()
        navController.navigate("notifications")
    }

    val currentEntry by navController.currentBackStackEntryAsState()
    val statusBarHero = remember { StatusBarHeroState() }
    val currentTab = currentEntry?.flowTab()
    val selectedTab by rememberSelectedFlowTab(navController, defaultTab)
    val usesNavigationRail = flowUsesNavigationRail()
    var navigationRailWidth by remember { mutableStateOf(0.dp) }
    var navigationBarHeight by remember { mutableStateOf(GlideNavigationDefaults.BarHeight) }

    GlideStartTabEffects(
        navController = navController,
        currentRoute = currentRoute,
        defaultTab = defaultTab,
        isHomeNavigationEnabled = isHomeNavigationEnabled,
        needsOnboarding = needsOnboarding,
    )

    val navScrollState =
        rememberFlowNavigationScrollState(
            hideOnScroll = bottomNavHideOnScroll,
            routeKey = currentRoute.value,
            locked = currentRoute.value == SHORTS_ROUTE_KEY,
        )

    val isInPipMode by GlobalPlayerState.isInPipMode.collectAsState()
    val currentVideo by GlobalPlayerState.currentVideo.collectAsState()
    val isShortsPlayerRoute = currentRoute.value == SHORTS_ROUTE_KEY

    LaunchedEffect(isShortsPlayerRoute) {
        if (isShortsPlayerRoute) {
            EnhancedPlayerManager.getInstance().pause()
            GlobalPlayerState.hideMiniPlayer()
        }
    }

    CompositionLocalProvider(LocalBatterySaver provides batterySaver) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val screenHeightPx = constraints.maxHeight.toFloat()

            val navBarBottomInset = WindowInsets.navigationBars.getBottom(density)

            val playerSheetState = rememberPlayerDraggableState()
            val mediaOpenOrigins = remember { MediaOpenOrigins() }
            val playerVisibleState = remember { mutableStateOf(false) }
            var playerVisible by playerVisibleState

            val musicPlayerSheetState = rememberMusicPlayerSheetState()
            val musicMenus = rememberMusicMenus()
            val collapseExpandedPlayers: () -> Unit =
                remember(playerSheetState, musicPlayerSheetState) {
                    {
                        if (playerSheetState.currentValue == PlayerSheetValue.Expanded) playerSheetState.collapse()
                        if (musicPlayerSheetState.isExpanded) musicPlayerSheetState.collapse()
                    }
                }
            val currentShortsExitRoute by rememberUpdatedState(shortsExitRoute(navigationTabs))
            val mediaNavigator =
                remember(navController, collapseExpandedPlayers) {
                    GlideMediaNavigator(navController, collapseExpandedPlayers) { currentShortsExitRoute }
                }
            // A page opened from another app would otherwise land under an expanded player.
            HandlePendingRoute(
                pendingRoute,
                navController,
                defaultStartRoute,
                onPendingRouteConsumed,
                onBeforeNavigate = collapseExpandedPlayers,
            )

            val activeVideo = playerUiState.cachedVideo

            GlidePlayerSessionEffects(
                playerSheetState = playerSheetState,
                playerViewModel = playerViewModel,
                playerUiStateResult = playerUiStateResult,
                playerVisibleState = playerVisibleState,
                isInPipMode = isInPipMode,
                openOrigins = mediaOpenOrigins,
            )

            val currentMusicTrack by EnhancedMusicPlayerManager.currentTrack.collectAsStateWithLifecycle()
            var suppressMusicMiniAfterVideo by remember { mutableStateOf(false) }
            val openMusicPlayerOnPlay = preferences.openMusicPlayerOnPlay.collectAsState(initial = false)
            // Shows the player for a song that just started, without a route: a navigation here used to
            // swap the page out and back for a frame, which the mini player now leaves in view.
            val onMusicStarted: () -> Unit =
                remember(musicPlayerSheetState, playerViewModel) {
                    {
                        // One player at a time: a video still cached, even one playing in the
                        // background, would keep the music from showing its own mini player.
                        if (playerViewModel.uiState.value.cachedVideo != null) {
                            playerVisible = false
                            playerViewModel.clearVideo()
                        }
                        suppressMusicMiniAfterVideo = false
                        if (openMusicPlayerOnPlay.value) {
                            musicPlayerSheetState.expand()
                        } else if (musicPlayerSheetState.isDismissed) {
                            musicPlayerSheetState.collapse()
                        }
                    }
                }
            var handledMusicPlayerRequest by remember { mutableIntStateOf(0) }

            LaunchedEffect(activeVideo?.id) {
                if (activeVideo != null) {
                    suppressMusicMiniAfterVideo = true
                }
            }

            LaunchedEffect(currentMusicTrack?.videoId) {
                if (currentMusicTrack == null) {
                    suppressMusicMiniAfterVideo = false
                }
            }

            LaunchedEffect(currentRoute.value) {
                if (currentRoute.value == "musicPlayer") {
                    suppressMusicMiniAfterVideo = false
                }
            }

            LaunchedEffect(currentMusicTrack, showRestoredMusicMiniPlayer) {
                if (currentMusicTrack != null &&
                    showRestoredMusicMiniPlayer == true &&
                    musicPlayerSheetState.isDismissed
                ) {
                    musicPlayerSheetState.collapse()
                } else if (currentMusicTrack == null) {
                    musicPlayerSheetState.dismiss()
                }
            }

            LaunchedEffect(showRestoredMusicMiniPlayer) {
                if (showRestoredMusicMiniPlayer == false && !musicPlayerSheetState.isExpanded) {
                    musicPlayerSheetState.dismiss()
                }
            }

            LaunchedEffect(openMusicPlayerRequest, currentMusicTrack?.videoId) {
                if (openMusicPlayerRequest > handledMusicPlayerRequest && currentMusicTrack != null) {
                    handledMusicPlayerRequest = openMusicPlayerRequest
                    suppressMusicMiniAfterVideo = false
                    if (playerVisible) {
                        playerSheetState.collapse()
                    }
                    musicPlayerSheetState.expand()
                }
            }

            ApplyStatusBarStyle(
                themeMode = currentTheme,
                themeVariant = themeVariant,
                systemLightThemeMode = systemLightThemeMode,
                systemDarkThemeMode = systemDarkThemeMode,
                isFullscreen = false,
                isMusicPlayerImmersive = currentMusicTrack != null && musicPlayerSheetState.isImmersive,
                musicPlayerFollowsTheme =
                    musicPlayerBackgroundStyle == io.github.shivytyahoo.glidetube.data.local.MusicPlayerBackgroundStyle.DEFAULT ||
                        (musicPlayerFollowLightTheme && musicPlayerBackgroundStyle.canTurnLight),
                isShortsPlayer = isShortsPlayerRoute,
                videoPlayerExpanded = playerVisible && playerSheetState.currentValue == PlayerSheetValue.Expanded,
                heroUnderStatusBar =
                    statusBarHero.heroUnderStatusBar &&
                        !musicPlayerSheetState.isExpanded &&
                        playerSheetState.currentValue != PlayerSheetValue.Expanded,
            )

            LaunchedEffect(isInPipMode) {
                if (!isInPipMode) return@LaunchedEffect
                navController.awaitGraph()
                val video = currentVideo
                val route = currentRoute.value
                if (route != SHORTS_ROUTE_KEY && !route.startsWith("player") && video != null) {
                    navController.navigate("player/${video.id}")
                }
            }

            val activeMiniPlayer =
                resolveActiveMiniPlayer(
                    hasVideo = playerUiState.cachedVideo != null,
                    videoVisible = playerVisible,
                    videoInBackground = playerUiState.isBackgroundPlaybackMode,
                    onShortsPlayer = isShortsPlayerRoute,
                    hasMusic = currentMusicTrack != null,
                    musicSuppressed = suppressMusicMiniAfterVideo,
                )
            val isMusicSheetShown = activeMiniPlayer == ActiveMiniPlayer.Music
            val isPlayerCoveringContent =
                (playerVisible && playerSheetState.currentValue == PlayerSheetValue.Expanded) ||
                    (isMusicSheetShown && musicPlayerSheetState.isExpanded)
            val showBottomNav = !isInPipMode && currentTab.showsNavigationBar() && !isPlayerCoveringContent
            val isBottomNavShown = !usesNavigationRail && showBottomNav && navScrollState.isBarVisible
            // The rail is hidden only where content goes truly full screen; the expanded players cover
            // it instead, so opening them never re-lays out the page beneath.
            val currentDestinationRoute = currentEntry?.destination?.route
            val isNavigationRailVisible =
                !isInPipMode &&
                    needsOnboarding != null &&
                    currentDestinationRoute != "onboarding" &&
                    !(currentDestinationRoute == SHORTS_ROUTE_PATTERN && currentTab == null)
            val showVideoBar = activeMiniPlayer == ActiveMiniPlayer.VideoBar && !isInPipMode
            val isMiniBarObscuringContent =
                (isMusicSheetShown && !musicPlayerSheetState.isDismissed && !musicPlayerSheetState.isExpanded) || showVideoBar
            val motionScheme = MaterialTheme.motionScheme
            val barFraction = remember { Animatable(if (isBottomNavShown) 1f else 0f) }
            LaunchedEffect(isBottomNavShown) {
                // The same springs as the bar's own slide, so whatever rides on it stays glued to it.
                barFraction.animateTo(
                    targetValue = if (isBottomNavShown) 1f else 0f,
                    animationSpec = if (isBottomNavShown) motionScheme.defaultSpatialSpec() else motionScheme.fastSpatialSpec(),
                )
            }
            val systemBottomState = rememberUpdatedState(with(density) { navBarBottomInset.toDp() })
            val barHeightState = rememberUpdatedState(if (usesNavigationRail) 0.dp else navigationBarHeight)
            val barShownState = rememberUpdatedState(isBottomNavShown)
            val miniPlayerFraction = remember { Animatable(if (isMiniBarObscuringContent) 1f else 0f) }
            LaunchedEffect(isMiniBarObscuringContent) {
                miniPlayerFraction.animateTo(
                    targetValue = if (isMiniBarObscuringContent) 1f else 0f,
                    animationSpec = motionScheme.defaultSpatialSpec(),
                )
            }
            val miniPlayerShownState = rememberUpdatedState(isMiniBarObscuringContent)
            val miniPlayerHeightState = rememberUpdatedState(MediaMiniBarDefaults.Height + MediaMiniBarDefaults.BottomSpacer)
            val miniPlayerBounds =
                with(density) {
                    mediaMiniBarBounds(
                        containerWidthPx = constraints.maxWidth.toFloat(),
                        startInsetPx = (if (usesNavigationRail && isNavigationRailVisible) navigationRailWidth else 0.dp).toPx(),
                        isCompactWidth = !LocalWindowSizeClass.current.isMediumWidth,
                        compactMarginPx = MediaMiniBarDefaults.CompactMargin.toPx(),
                        largeMarginPx = MediaMiniBarDefaults.LargeMargin.toPx(),
                        maxWidthPx = MediaMiniBarDefaults.MaxWidth.toPx(),
                    )
                }
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val miniPlayerSpanState =
                rememberUpdatedState(
                    miniPlayerBounds.let { bounds ->
                        val left = if (isRtl) constraints.maxWidth - bounds.start - bounds.width else bounds.start
                        left..(left + bounds.width)
                    },
                )
            val bottomInsets =
                remember {
                    GlideBottomInsets(
                        systemInset = systemBottomState,
                        barHeight = barHeightState,
                        barShown = barShownState,
                        miniPlayerHeight = miniPlayerHeightState,
                        miniPlayerShown = miniPlayerShownState,
                        barFraction = { barFraction.value },
                        miniPlayerFraction = { miniPlayerFraction.value },
                        miniPlayerSpanPx = miniPlayerSpanState,
                    )
                }
            GlideNavigationChrome(
                tabs = navigationTabs,
                selectedTab = selectedTab,
                onTabSelected = { tab ->
                    if (currentTab == tab) {
                        TabScrollEventBus.emitScrollToTop(tab.route)
                    } else {
                        currentRoute.value = tab.route
                        navController.navigateToTab(tab, defaultStartRoute)
                    }
                },
                barVisible = showBottomNav && navScrollState.isBarVisible,
                railVisible = isNavigationRailVisible,
                onBarHeightChanged = { navigationBarHeight = it },
                onRailWidthChanged = { navigationRailWidth = it },
                onAnyTap = { navScrollState.reveal() },
            ) {
                ProvideMusicPlaybackState(
                    surfacesVisible = !musicPlayerSheetState.isExpanded && playerSheetState.currentValue != PlayerSheetValue.Expanded,
                ) {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor =
                            if (isInPipMode) {
                                androidx.compose.ui.graphics.Color.Black
                            } else {
                                androidx.compose.material3.MaterialTheme.colorScheme.background
                            },
                        // Pages run under the bottom chrome and clear it themselves through LocalFlowBottomInsets.
                        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ) { paddingValues ->
                        val layoutDirection = LocalLayoutDirection.current
                        val contentPadding =
                            if (
                                isShortsPlayerRoute
                            ) {
                                PaddingValues(
                                    start = paddingValues.calculateStartPadding(layoutDirection),
                                    top = 0.dp,
                                    end = paddingValues.calculateEndPadding(layoutDirection),
                                    bottom = bottomInsets.systemBottom,
                                )
                            } else {
                                paddingValues
                            }
                        Box(
                            modifier =
                                Modifier
                                    .padding(if (isInPipMode) PaddingValues(0.dp) else contentPadding)
                                    .nestedScroll(navScrollState.nestedScrollConnection),
                        ) {
                            // Morphe Circles: behind every screen, frozen while a full-screen
                            // surface (Shorts, expanded player) covers them.
                            MorpheCirclesBackground(
                                modifier = Modifier.fillMaxSize(),
                                animated =
                                    !isShortsPlayerRoute &&
                                        playerSheetState.currentValue != PlayerSheetValue.Expanded &&
                                        !musicPlayerSheetState.isExpanded,
                            )
                            // Festival background: over the circles, same freeze rule, one
                            // choice from Appearance → Animated backgrounds.
                            FestivalBackgroundLayer(
                                background = FestivalBackground.byId(animatedBackground),
                                modifier = Modifier.fillMaxSize(),
                                animated =
                                    !isShortsPlayerRoute &&
                                        playerSheetState.currentValue != PlayerSheetValue.Expanded &&
                                        !musicPlayerSheetState.isExpanded,
                            )
                            if (initialNeedsOnboarding != null) {
                                val homeViewModel: HomeViewModel = hiltViewModel(activity!!)
                                LaunchedEffect(homeViewModel) {
                                    homeViewModel.initialize(context.applicationContext)
                                }

                                ProvideFlowGlobalActions(
                                    onOpenSettings = { navController.navigate("settings") },
                                    onOpenNotifications = { navController.navigate("notifications") },
                                ) {
                                    CompositionLocalProvider(
                                        *mediaNavigationLocals(mediaNavigator),
                                        LocalMediaOpenOrigins provides mediaOpenOrigins,
                                        LocalMusicMenus provides musicMenus,
                                        LocalEqualizerState provides equalizerViewModel.state,
                                        LocalFlowBottomInsets provides bottomInsets,
                                        LocalStatusBarHero provides statusBarHero,
                                        LocalForwardNavigation provides forwardNavigation,
                                    ) {
                                        NavHost(
                                            navController = navController,
                                            startDestination = if (initialNeedsOnboarding == true) "onboarding" else defaultStartRoute,
                                            enterTransition = GlideNavTransitions.enter,
                                            exitTransition = GlideNavTransitions.exit,
                                            popEnterTransition = GlideNavTransitions.popEnter,
                                            popExitTransition = GlideNavTransitions.popExit,
                                            predictivePopEnterTransition = GlideNavTransitions.predictivePopEnter,
                                            predictivePopExitTransition = GlideNavTransitions.predictivePopExit,
                                        ) {
                                            flowAppGraph(
                                                navController = navController,
                                                mediaNavigator = mediaNavigator,
                                                currentRoute = currentRoute,
                                                playerSheetState = playerSheetState,
                                                musicPlayerSheetState = musicPlayerSheetState,
                                                homeViewModel = homeViewModel,
                                                playerViewModel = playerViewModel,
                                                playerUiStateResult = playerUiStateResult,
                                                playerVisibleState = playerVisibleState,
                                                disableShortsPlayer = disableShortsPlayer,
                                                defaultStartRoute = defaultStartRoute,
                                                onMusicStarted = onMusicStarted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val bottomPaddingTarget =
                if (isBottomNavShown) {
                    navigationBarHeight + with(density) { navBarBottomInset.toDp() }
                } else {
                    with(density) { navBarBottomInset.toDp() }
                }
            GlidePlayerOverlays(
                navController = navController,
                mediaNavigator = mediaNavigator,
                playerViewModel = playerViewModel,
                playerUiStateResult = playerUiStateResult,
                playerVisibleState = playerVisibleState,
                playerSheetState = playerSheetState,
                activeVideo = activeVideo,
                isShortsPlayerRoute = isShortsPlayerRoute,
                bottomPadding = bottomPaddingTarget,
                startInset = if (usesNavigationRail && isNavigationRailVisible) navigationRailWidth else 0.dp,
                miniPlayerScale = miniPlayerScale,
                miniPlayerShowSkipControls = miniPlayerShowSkipControls,
                miniPlayerShowNextPrevControls = miniPlayerShowNextPrevControls,
                showMusicSheet = isMusicSheetShown,
                showVideoBar = showVideoBar,
                musicPlayerSheetState = musicPlayerSheetState,
                containerWidth = maxWidth,
                containerHeight = with(density) { screenHeightPx.toDp() },
                miniBarBounds = miniPlayerBounds,
                musicMenus = musicMenus,
                equalizerState = equalizerViewModel.state,
                bottomInsets = bottomInsets,
                openOrigins = mediaOpenOrigins,
                snackbarHostState = snackbarHostState,
            )

            androidx.compose.material3.SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp)
                        .offset {
                            val lift = bottomInsets.floatingBottomPx(this) + 12.dp.toPx()
                            IntOffset(0, -lift.roundToInt())
                        },
            )

            UpdateLaunchEffect(needsOnboarding = needsOnboarding, onOpenUpdate = { navController.navigate(UPDATE_ROUTE) })

            YouGlideTubeLaunchIntro()
        }
    }
}
