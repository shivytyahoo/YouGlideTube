package io.github.shivytyahoo.glidetube

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.shivytyahoo.glidetube.data.local.AppFontPreferences
import io.github.shivytyahoo.glidetube.data.local.AppUiModePreferences
import io.github.shivytyahoo.glidetube.data.local.LocalDataManager
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.repository.DeArrowRepository
import io.github.shivytyahoo.glidetube.data.repository.OriginalTitleRepository
import io.github.shivytyahoo.glidetube.innertube.YouTube
import io.github.shivytyahoo.glidetube.notification.NotificationHelper
import io.github.shivytyahoo.glidetube.notification.UpdateCheckWorker
import io.github.shivytyahoo.glidetube.notification.collectFreshCommentInteractions
import io.github.shivytyahoo.glidetube.notification.collectFreshSubscriptionVideos
import io.github.shivytyahoo.glidetube.platform.AppIconController
import io.github.shivytyahoo.glidetube.platform.AppUiMode
import io.github.shivytyahoo.glidetube.platform.AppUiRoot
import io.github.shivytyahoo.glidetube.platform.DeviceFormFactorDetector
import io.github.shivytyahoo.glidetube.player.BackgroundPlaybackPolicy
import io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
import io.github.shivytyahoo.glidetube.player.GlobalPlayerState
import io.github.shivytyahoo.glidetube.player.LifecyclePlaybackPreferences
import io.github.shivytyahoo.glidetube.player.MemoryPressurePolicy
import io.github.shivytyahoo.glidetube.player.PictureInPictureHelper
import io.github.shivytyahoo.glidetube.player.PipQueueNavigation
import io.github.shivytyahoo.glidetube.player.TvMemoryPolicy
import io.github.shivytyahoo.glidetube.ui.GlideApp
import io.github.shivytyahoo.glidetube.ui.IncomingLinks
import io.github.shivytyahoo.glidetube.ui.components.shared.ProvideDateDisplaySettings
import io.github.shivytyahoo.glidetube.ui.components.shared.card.ProvideVideoCardState
import io.github.shivytyahoo.glidetube.ui.linkTextOf
import io.github.shivytyahoo.glidetube.ui.musicCollectionRoute
import io.github.shivytyahoo.glidetube.ui.screens.crash.CrashReportScreen
import io.github.shivytyahoo.glidetube.ui.screens.crash.StartupRecoveryDialog
import io.github.shivytyahoo.glidetube.ui.screens.settings.profiles.PersonGateDialog
import io.github.shivytyahoo.glidetube.ui.screens.settings.profiles.PersonProfilesViewModel
import io.github.shivytyahoo.glidetube.ui.screens.update.UPDATE_ROUTE
import io.github.shivytyahoo.glidetube.ui.startup.GlideTheme
import io.github.shivytyahoo.glidetube.ui.startup.SplashController
import io.github.shivytyahoo.glidetube.ui.startup.ThemeSettings
import io.github.shivytyahoo.glidetube.ui.startup.splashTone
import io.github.shivytyahoo.glidetube.ui.startup.themeSettings
import io.github.shivytyahoo.glidetube.ui.theme.GlideFontFamily
import io.github.shivytyahoo.glidetube.ui.theme.GlideTheme
import io.github.shivytyahoo.glidetube.ui.theme.ThemeMode
import io.github.shivytyahoo.glidetube.ui.theme.ThemeVariant
import io.github.shivytyahoo.glidetube.ui.tv.GlideTvApp
import io.github.shivytyahoo.glidetube.ui.utils.ProvideWindowSizeClass
import io.github.shivytyahoo.glidetube.utils.AppLanguageManager
import io.github.shivytyahoo.glidetube.utils.GlideCrashHandler
import io.github.shivytyahoo.glidetube.utils.StartupSentinel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val PORTRAIT_REEL_ASPECT_RATIO = 9f / 16f

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val links = IncomingLinks()

    private val personProfilesViewModel: PersonProfilesViewModel by viewModels()

    @Inject
    lateinit var originalTitles: OriginalTitleRepository

    @Inject
    lateinit var deArrow: DeArrowRepository

    @Inject
    lateinit var lifecyclePlaybackPreferences: LifecyclePlaybackPreferences

    @Inject
    lateinit var appIconController: AppIconController

    @Inject
    lateinit var appFontPreferences: AppFontPreferences

    @Inject
    lateinit var videoPlayerManager: dagger.Lazy<EnhancedPlayerManager>

    @Inject
    lateinit var widgetContentSync: dagger.Lazy<io.github.shivytyahoo.glidetube.widget.core.refresh.WidgetContentSync>

    @Inject
    lateinit var nowPlayingWidgetPublisher: dagger.Lazy<io.github.shivytyahoo.glidetube.widget.nowplaying.NowPlayingWidgetPublisher>

    // A recreated activity gets its launch intent again; a playlist file in it was already imported.
    private var isRestoringState = false

    private val splashController = SplashController(this)

    private var pipDismissCheckJob: Job? = null
    private var pendingAutoPip = false
    private var cachedAppUiRoot = AppUiRoot.MOBILE

    private fun videoPlaybackStateName(state: Int?): String =
        when (state) {
            androidx.media3.common.Player.STATE_IDLE -> "IDLE"
            androidx.media3.common.Player.STATE_BUFFERING -> "BUFFERING"
            androidx.media3.common.Player.STATE_READY -> "READY"
            androidx.media3.common.Player.STATE_ENDED -> "ENDED"
            null -> "NO_PLAYER"
            else -> "UNKNOWN($state)"
        }

    private fun lifecyclePlaybackSnapshot(): String {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val playerManager =
            io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
                .getInstance()
        val playerState = playerManager.playerState.value
        val player = playerManager.getPlayer()
        return "interactive=${powerManager?.isInteractive} lifecycle=${lifecycle.currentState} " +
            "pip=$isInPictureInPictureMode pendingAutoPip=$pendingAutoPip " +
            "bgPref=${lifecyclePlaybackPreferences.settings.backgroundPlayEnabled} " +
            "shortsBgPref=${lifecyclePlaybackPreferences.settings.shortsBackgroundPlay} " +
            "explicitBg=${GlobalPlayerState.isExplicitBackgroundPlaybackActive.value} " +
            "video=${playerState.currentVideoId} exo=${videoPlaybackStateName(player?.playbackState)} " +
            "pwr=${player?.playWhenReady} playing=${player?.isPlaying} buffering=${playerState.isBuffering} " +
            "pos=${player?.currentPosition}/${player?.duration} idx=${player?.currentMediaItemIndex} count=${player?.mediaItemCount}"
    }

    private fun videoLifecycleLog(message: String) {
        Log.w("GlideVideoLifecycle", "$message | ${lifecyclePlaybackSnapshot()}")
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageManager.wrapContext(newBase, AppLanguageManager.resolveLanguageTag(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        splashController.install(installSplashScreen())

        super.onCreate(savedInstanceState)

        // The startup-crash escape hatch: a mark set here and cleared when the first screen
        // mounts, so a launch that dies before that shows the recovery dialog next time. A
        // recreation (rotation, or the system restoring state) is not a fresh launch.
        val previousLaunchCrashed =
            savedInstanceState == null && StartupSentinel.previousLaunchCrashed(applicationContext)
        StartupSentinel.markLaunchStarted(applicationContext)

        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)

        enableEdgeToEdge(
            statusBarStyle =
                SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ),
            navigationBarStyle =
                SystemBarStyle.auto(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }

        // Player setup reads DataStore and opens the media cache index, so it runs off the main
        // thread and settles after the first frame instead of blocking onCreate.
        lifecycleScope.launch { GlobalPlayerState.initializeAsync(applicationContext) }

        // Snapshot lives in the process, not the activity: onUserLeaveHint/onStop read it
        // synchronously and must still see it after a recreation they run inside of (#817).
        lifecyclePlaybackPreferences.observeIn(lifecycleScope)

        val dataManager = LocalDataManager(applicationContext)

        lifecycleScope.launch {
            io.github.shivytyahoo.glidetube.widget.core.GlideWidgets
                .observeThemeChanges(applicationContext)
        }
        lifecycleScope.launch(Dispatchers.Default) {
            widgetContentSync.get().startIfPlaced()
            nowPlayingWidgetPublisher.get().repairStalePlayback()
        }

        isRestoringState = savedInstanceState != null
        handleIntent(intent)
        isRestoringState = false

        // Read now, alongside the rest of startup, so the theme is usually known by the first composition.
        val storedTheme = MutableStateFlow<ThemeSettings?>(null)
        lifecycleScope.launch { dataManager.themeSettings(appFontPreferences).collect { storedTheme.value = it } }

        setContent {
            // Nothing is composed until the theme is known: the splash covers the wait, and the app
            // composes once in the right theme instead of twice.
            val theme = storedTheme.collectAsState().value ?: return@setContent

            val context = LocalContext.current
            val configuration = LocalConfiguration.current
            val uiPreferences = remember { AppUiModePreferences(applicationContext) }
            val appUiMode by uiPreferences.mode.collectAsState(initial = AppUiMode.AUTOMATIC)
            val deviceFormFactor =
                remember(configuration.uiMode, context) {
                    DeviceFormFactorDetector.detect(context)
                }
            val appUiRoot = appUiMode.resolve(deviceFormFactor)
            SideEffect { cachedAppUiRoot = appUiRoot }

            // Follow system means the same on TV as on a phone: the light-mode and
            // dark-mode theme slots the user picked resolve against the TV's own
            // night mode, instead of SYSTEM being silently coerced to dark and the
            // slot rows in Theme settings doing nothing.
            val rootTheme = theme

            // Check for a crash that happened last session.
            // If found, show the CrashReportScreen instead of the normal UI. It is cleared as soon
            // as it is read, so leaving the screen any way shows it once, not on every launch.
            var pendingCrashLog by remember {
                mutableStateOf(
                    GlideCrashHandler.getLastCrash(applicationContext)?.also {
                        GlideCrashHandler.clearLastCrash(applicationContext)
                    },
                )
            }

            // A launch that died during startup offers the escape hatch instead of the crash
            // report: the report was already consumed above, so continuing here skips it.
            var showRecovery by remember { mutableStateOf(previousLaunchCrashed) }
            if (showRecovery) {
                // The dialog mounting is proof the app can draw UI, so this launch is not a
                // startup crash even if it goes on to crash later.
                SideEffect { StartupSentinel.markReady(applicationContext) }
                GlideTheme(rootTheme.copy(fontFamily = GlideFontFamily)) {
                    StartupRecoveryDialog(
                        onContinue = {
                            pendingCrashLog = null
                            showRecovery = false
                        },
                        onSafeMode = {
                            StartupSentinel.setSafeMode(applicationContext, true)
                            StartupSentinel.restart(applicationContext)
                        },
                        onResetSettings = {
                            lifecycleScope.launch {
                                StartupSentinel.resetSettings(applicationContext)
                                // A reset starts clean: defaults, normal mode, no recovery dialog.
                                StartupSentinel.markReady(applicationContext)
                                StartupSentinel.restart(applicationContext)
                            }
                        },
                    )
                }
                return@setContent
            }

            if (pendingCrashLog != null) {
                SideEffect {
                    splashController.contentReady = true
                    StartupSentinel.markReady(applicationContext)
                }
                GlideTheme(rootTheme.copy(fontFamily = GlideFontFamily)) {
                    CrashReportScreen(
                        report = pendingCrashLog!!,
                        onContinue = { pendingCrashLog = null },
                    )
                }
                return@setContent
            }

            // More than one person and the gate on: ask who's watching before the home loads.
            // The gate is not content, so it does not clear the startup sentinel — a crash
            // after this still offers the recovery dialog next launch. A person switch
            // restarts the process, so the gate only ever shows once per launch.
            var gatePassed by remember { mutableStateOf(false) }
            if (!gatePassed && personProfilesViewModel.shouldShowGate()) {
                val profilesState by personProfilesViewModel.state.collectAsState()
                GlideTheme(rootTheme.copy(fontFamily = GlideFontFamily)) {
                    PersonGateDialog(
                        state = profilesState,
                        onPick = {
                            gatePassed = true
                            personProfilesViewModel.pickPerson(it)
                        },
                        onContinue = {
                            gatePassed = true
                            personProfilesViewModel.passGate()
                        },
                        checkPin = personProfilesViewModel::checkPin,
                    )
                }
                return@setContent
            }

            GlideTheme(rootTheme) {
                val splashTone = splashTone(MaterialTheme.colorScheme.background)
                LaunchedEffect(splashTone) { splashController.rememberTheme(splashTone, appIconController.activeSuffix()) }

                // Date preferences: five DataStore flows used to be opened per video card,
                // metadata line, info section, description sheet and info dialog.
                ProvideWindowSizeClass {
                    ProvideDateDisplaySettings {
                        // Card preferences and watch progress are collected once here. Cards used to
                        // collect them individually, so a feed of ten opened ten Room observers and
                        // fifty DataStore collectors.
                        ProvideVideoCardState(originalTitles, deArrow) {
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .semantics { testTagsAsResourceId = true },
                            ) {
                                // 1. MAIN APP (Home/NavHost)
                                // This loads *behind* the splash screen immediately.
                                // By the time splash fades, this is ready.
                                val deeplinkVideoId by links.videoId
                                val isDeeplinkShort by links.isShort
                                val isDeeplinkShared by links.isShared
                                val openMusicPlayerRequest by links.musicPlayerRequest
                                val pendingRoute by links.route

                                if (appUiRoot == AppUiRoot.TV) {
                                    SideEffect {
                                        splashController.contentReady = true
                                        StartupSentinel.markReady(applicationContext)
                                        // TVs that inset the window for system bars show the
                                        // window background as strips above and below the
                                        // picture; on TV that background is pure black, so
                                        // playback never gets a theme-coloured border.
                                        window.setBackgroundDrawable(
                                            android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK),
                                        )
                                    }
                                    GlideTvApp(
                                        deeplinkVideoId = deeplinkVideoId,
                                        isShort = isDeeplinkShort,
                                        onDeeplinkConsumed = links::consumeVideo,
                                        openMusicPlayerRequest = openMusicPlayerRequest,
                                        pendingRoute = pendingRoute,
                                        onPendingRouteConsumed = links::consumeRoute,
                                    )
                                } else {
                                    GlideApp(
                                        currentTheme = theme.themeMode,
                                        themeVariant = theme.themeVariant,
                                        systemLightThemeMode = theme.systemLightThemeMode,
                                        systemDarkThemeMode = theme.systemDarkThemeMode,
                                        deeplinkVideoId = deeplinkVideoId,
                                        isShort = isDeeplinkShort,
                                        isSharedLink = isDeeplinkShared,
                                        openMusicPlayerRequest = openMusicPlayerRequest,
                                        onDeeplinkConsumed = links::consumeVideo,
                                        pendingRoute = pendingRoute,
                                        onPendingRouteConsumed = links::consumeRoute,
                                        onStartDestinationKnown = {
                                            splashController.contentReady = true
                                            StartupSentinel.markReady(applicationContext)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Safe mode skips the startup network calls along with the warm-ups.
        if (StartupSentinel.isSafeMode(applicationContext)) return
        // Opening the app checks for new subscription videos (throttled), so the bell badge
        // is live on open instead of only after a manual pull-to-refresh in the panel.
        // On TV this catch-up is the only check there is — no periodic background work
        // runs there — so the viewer's own check interval throttles it, exactly as the
        // Notifications page says. A phone keeps its half-hour foreground floor; its
        // background worker honours the interval.
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val preferences = PlayerPreferences(applicationContext)
                val throttleMs = foregroundCheckThrottleMs(preferences)
                if (!preferences.notificationsEnabled.first() || !preferences.notifNewVideosEnabled.first()) return@launch
                if (!YouTube.isSignedIn()) return@launch
                val last = preferences.lastForegroundSubscriptionCheckMs.first()
                if (System.currentTimeMillis() - last < throttleMs) return@launch
                preferences.setLastForegroundSubscriptionCheckMs(System.currentTimeMillis())
                collectFreshSubscriptionVideos(applicationContext)
                // The inbox changed, so the tray summary (and the launcher badge) must follow.
                runCatching { NotificationHelper.syncSubscriptionSummary(applicationContext) }
            }
        }
        // The same throttled open-app check runs the comment-interaction feed, under its
        // own switch (off by default) — a reply or like that arrived since the last check
        // shows in the bell without waiting for the background worker's next cycle.
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val preferences = PlayerPreferences(applicationContext)
                if (!preferences.notificationsEnabled.first() || !preferences.notifCommentInteractionsEnabled.first()) return@launch
                if (!YouTube.isSignedIn()) return@launch
                val last = preferences.lastForegroundCommentCheckMs.first()
                if (System.currentTimeMillis() - last < foregroundCheckThrottleMs(preferences)) return@launch
                preferences.setLastForegroundCommentCheckMs(System.currentTimeMillis())
                collectFreshCommentInteractions(applicationContext)
                runCatching { NotificationHelper.syncCommentInteractionSummary(applicationContext) }
            }
        }
        // TV update catch-up: no periodic worker runs on TV, so opening the app checks
        // for an update at most every twelve hours, the phone worker's own cadence.
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                if (!TvMemoryPolicy.isTv(applicationContext)) return@launch
                val preferences = PlayerPreferences(applicationContext)
                val last = preferences.lastForegroundUpdateCheckMs.first()
                if (System.currentTimeMillis() - last < FOREGROUND_UPDATE_CHECK_MIN_INTERVAL_MS) return@launch
                preferences.setLastForegroundUpdateCheckMs(System.currentTimeMillis())
                UpdateCheckWorker.checkNow(applicationContext)
            }
        }
    }

    override fun onDestroy() {
        videoLifecycleLog("onDestroy")
        val playerManager =
            io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
                .getInstance()
        val playerState = playerManager.playerState.value
        val hasActiveVideo =
            playerState.currentVideoId != null &&
                (playerState.playWhenReady || playerState.isPlaying || playerState.isBuffering)
        val shouldKeepBackgroundPlayback =
            BackgroundPlaybackPolicy.shouldKeepPlaybackInBackground(
                backgroundPlaybackPreferenceEnabled = lifecyclePlaybackPreferences.settings.backgroundPlayEnabled,
                explicitBackgroundPlaybackActive = GlobalPlayerState.isExplicitBackgroundPlaybackActive.value,
                hasActiveVideo = hasActiveVideo,
            )

        if (shouldKeepBackgroundPlayback) {
            handOffVideoPlaybackToBackground()
        } else if (!isChangingConfigurations) {
            GlobalPlayerState.release()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** How long between open-app feed checks: the viewer's interval on TV, a floor on a phone. */
    private suspend fun foregroundCheckThrottleMs(preferences: PlayerPreferences): Long =
        if (TvMemoryPolicy.isTv(applicationContext)) {
            preferences.subscriptionCheckIntervalMinutes.first().coerceAtLeast(15) * 60_000L
        } else {
            FOREGROUND_CHECK_MIN_INTERVAL_MS
        }

    private fun handleIntent(intent: Intent) {
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_UPDATE, false)) {
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_UPDATE)
            links.openRoute(UPDATE_ROUTE)
            return
        }
        if (intent.getBooleanExtra("open_notifications", false)) {
            intent.removeExtra("open_notifications")
            GlobalPlayerState.requestOpenNotifications()
            return
        }
        val commentVideoId = intent.getStringExtra("notification_comment_video_id")
        val commentPostId = intent.getStringExtra("notification_comment_post_id")
        if (commentVideoId != null || commentPostId != null) {
            val entryId = intent.getStringExtra("notification_entry_id")
            val commentId = intent.getStringExtra("notification_comment_id")
            val channelId = intent.getStringExtra("notification_comment_channel_id")
            intent.removeExtra("notification_comment_video_id")
            intent.removeExtra("notification_comment_post_id")
            intent.removeExtra("notification_comment_id")
            intent.removeExtra("notification_entry_id")
            intent.removeExtra("notification_comment_channel_id")
            if (entryId != null) {
                lifecycleScope.launch(Dispatchers.IO) {
                    runCatching { PlayerPreferences(applicationContext).markInboxRead(entryId) }
                    runCatching { NotificationHelper.syncCommentInteractionSummary(applicationContext) }
                }
            }
            if (commentVideoId != null) {
                GlobalPlayerState.requestOpenComments(commentVideoId, commentId)
                links.openVideo(commentVideoId)
            } else if (commentPostId != null) {
                openPostCommentsFromNotification(commentPostId, commentId, channelId)
            }
            return
        }
        val notificationVideoId = intent.getStringExtra("notification_video_id") ?: intent.getStringExtra("video_id")

        val widgetRoute =
            intent.getStringExtra(
                io.github.shivytyahoo.glidetube.widget.core.action.WidgetDeepLink.EXTRA_WIDGET_ROUTE,
            )
        if (widgetRoute != null) {
            intent.removeExtra(io.github.shivytyahoo.glidetube.widget.core.action.WidgetDeepLink.EXTRA_WIDGET_ROUTE)
            links.openRoute(widgetRoute)
            return
        }

        val linkText = linkTextOf(intent)
        if (linkText != null) {
            val understood = links.openLink(linkText, isShared = intent.action == Intent.ACTION_SEND, isRestoring = isRestoringState)
            if (!understood && !isRestoringState) Toast.makeText(this, R.string.link_not_supported, Toast.LENGTH_LONG).show()
            return
        }

        if (intent.getBooleanExtra("open_music_player", false)) {
            links.openMusicPlayer()
            intent.removeExtra("notification_video_id")
            intent.removeExtra("video_id")
            return
        }

        if (intent.getBooleanExtra("open_video_player", false)) {
            intent.removeExtra("open_video_player")
            val currentVideoId = GlobalPlayerState.currentVideo.value?.id
            if (currentVideoId != null) links.openVideo(currentVideoId)
            return
        }

        val isShort = intent.getBooleanExtra("is_short", false) || intent.getBooleanExtra("is_shorts", false)
        notificationVideoId?.let {
            // Opening a video from its tray notification marks it read, so the bell drops with it.
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { PlayerPreferences(applicationContext).markInboxRead(it) }
                runCatching { NotificationHelper.syncSubscriptionSummary(applicationContext) }
            }
            links.openVideo(it, isShort = isShort)
        }
    }

    /**
     * A post notification tap: the channel screen needs the post owner's channel, which
     * the notification may already carry; otherwise it is read off the post's page. When
     * the channel cannot be resolved the in-app inbox opens instead — the notification
     * stays visible there rather than landing nowhere.
     */
    private fun openPostCommentsFromNotification(
        postId: String,
        commentId: String?,
        channelId: String?,
    ) {
        lifecycleScope.launch(Dispatchers.IO) {
            val resolvedChannelId = channelId ?: YouTube.postAuthorChannelId(postId)
            if (resolvedChannelId != null) {
                GlobalPlayerState.requestOpenPostComments(resolvedChannelId, postId, commentId)
            } else {
                GlobalPlayerState.requestOpenNotifications()
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        videoLifecycleLog("onPictureInPictureModeChanged pip=$isInPictureInPictureMode")
        GlobalPlayerState.setPipMode(isInPictureInPictureMode)
        pendingAutoPip = false

        clearWindowBrightnessOverride()
        restoreVideoForPipWindow(isInPictureInPictureMode)

        // Exiting PiP restored nothing, so a player that went audio-only (or left a
        // surface restore pending) while in PiP stayed that way on fullscreen: the
        // picture hung while the session played on. restoreVideoOutput defers itself
        // when the surface is not ready yet, so this is safe to run on every exit.
        if (!isInPictureInPictureMode) {
            val playerManager = videoPlayerManager.get()
            if (playerManager.isInAudioOnlyMode() || playerManager.isVideoSurfaceRestorePending()) {
                playerManager.restoreVideoOutput()
            }
        }

        pipDismissCheckJob?.cancel()
        if (!isInPictureInPictureMode) {
            pipDismissCheckJob =
                lifecycleScope.launch {
                    delay(350L)
                    val stillBackgrounded = !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    if (stillBackgrounded && !isInPictureInPictureMode) {
                        GlobalPlayerState.requestDismiss()
                        io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
                            .getInstance()
                            .stop()
                        io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
                            .getInstance()
                            .stopBackgroundService()
                        // onStop ran while the window was still in PiP, so it skipped this (#1152).
                        pauseShortsPlayers()
                    }
                }
        }
    }

    private fun pauseShortsPlayers() {
        io.github.shivytyahoo.glidetube.player.shorts.ShortsPlayerPool
            .getInstance()
            .pauseAll()
    }

    private fun restoreVideoForPipWindow(isInPictureInPictureMode: Boolean) {
        val playerManager = videoPlayerManager.get()
        if (
            MemoryPressurePolicy.shouldRestoreVideoOnPipEntry(
                isInPictureInPictureMode = isInPictureInPictureMode,
                isAudioOnly = playerManager.isInAudioOnlyMode(),
                isVideoRestorePending = playerManager.isVideoSurfaceRestorePending(),
                explicitBackgroundPlaybackActive = GlobalPlayerState.isExplicitBackgroundPlaybackActive.value,
            )
        ) {
            videoLifecycleLog("restoreVideoOutput for PiP window")
            playerManager.restoreVideoOutput()
        }
    }

    private fun releaseOrientationLock() {
        if (requestedOrientation != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    private fun clearWindowBrightnessOverride() {
        val layoutParams = window.attributes
        if (layoutParams.screenBrightness != android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
            layoutParams.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = layoutParams
        }
    }

    override fun onResume() {
        super.onResume()
        GlideCrashHandler.recordPhase("activity", "onResume pip=$isInPictureInPictureMode")
        videoLifecycleLog("onResume")
        // GlobalPlayerState outlives this Activity, so an instance destroyed straight out of PiP
        // without an onPictureInPictureModeChanged(false) would leave the flag latched true for
        // the rest of the process. Re-reading the real value here is the only reset path.
        GlobalPlayerState.setPipMode(isInPictureInPictureMode)
        pendingAutoPip = false
        pipDismissCheckJob?.cancel()
        PictureInPictureHelper.dismissPopup(this)
    }

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            io.github.shivytyahoo.glidetube.player.PlayerHardwareController.fullscreenVideoActive.value
        ) {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null) {
                val direction =
                    if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                        AudioManager.ADJUST_RAISE
                    } else {
                        AudioManager.ADJUST_LOWER
                    }
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    direction,
                    if (io.github.shivytyahoo.glidetube.player.PlayerHardwareController.inAppVolumeOverlayEnabled.value) {
                        0
                    } else {
                        AudioManager.FLAG_SHOW_UI
                    },
                )
                if (io.github.shivytyahoo.glidetube.player.PlayerHardwareController.inAppVolumeOverlayEnabled.value) {
                    io.github.shivytyahoo.glidetube.player.PlayerHardwareController
                        .notifyVolumeKey()
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            io.github.shivytyahoo.glidetube.player.PlayerHardwareController.fullscreenVideoActive.value
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onStop() {
        super.onStop()
        GlideCrashHandler.recordPhase(
            "activity",
            "onStop pip=$isInPictureInPictureMode " +
                "backgroundPlay=${lifecyclePlaybackPreferences.settings.backgroundPlayEnabled} " +
                "shortsBackground=${lifecyclePlaybackPreferences.settings.shortsBackgroundPlay}",
        )
        videoLifecycleLog("onStop")
        if (!isInPictureInPictureMode && !PictureInPictureHelper.isPopupActive) {
            if (cachedAppUiRoot == AppUiRoot.MOBILE) {
                releaseOrientationLock()
            }
            if (!lifecyclePlaybackPreferences.settings.shortsBackgroundPlay) {
                pauseShortsPlayers()
            }

            if (pendingAutoPip) {
                lifecycleScope.launch {
                    delay(800L)
                    if (
                        pendingAutoPip &&
                        !isInPictureInPictureMode &&
                        !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                    ) {
                        pendingAutoPip = false
                        handleBackgroundPlaybackOnStop()
                    }
                }
            } else {
                handleBackgroundPlaybackOnStop()
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (cachedAppUiRoot == AppUiRoot.TV) return
        val explicitBackgroundPlaybackActive =
            GlobalPlayerState.isExplicitBackgroundPlaybackActive.value
        GlideCrashHandler.recordPhase(
            "activity",
            "onUserLeaveHint autoPip=${lifecyclePlaybackPreferences.settings.autoPipEnabled} " +
                "explicitBackground=$explicitBackgroundPlaybackActive",
        )
        videoLifecycleLog("onUserLeaveHint")
        // Only enter PiP mode if video is playing and has progressed
        // We use the EnhancedPlayerManager directly to get the immediate state
        val playerManager =
            io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
                .getInstance()
        val musicManager = io.github.shivytyahoo.glidetube.player.EnhancedMusicPlayerManager

        val isVideoPlaying =
            playerManager.playerState.value.isPlaying &&
                playerManager.playerState.value.currentVideoId != null &&
                playerManager.getCurrentPosition() > 500 // At least 0.5s in
        val isMusicPlaying = musicManager.playerState.value.isPlaying

        // Only enter PiP for video, not for music (which uses background service)
        val shouldEnterAutoPip =
            BackgroundPlaybackPolicy.shouldEnterAutoPip(
                autoPipEnabled = lifecyclePlaybackPreferences.settings.autoPipEnabled,
                isVideoPlaying = isVideoPlaying,
                explicitBackgroundPlaybackActive = explicitBackgroundPlaybackActive,
            )
        if (shouldEnterAutoPip && !isMusicPlaying) {
            enterPlayerPictureInPictureMode(
                aspectRatio = PictureInPictureHelper.currentVideoAspectRatio,
                isPlaying = true,
            )
            return
        }

        if (!lifecyclePlaybackPreferences.settings.shortsPipEnabled || isMusicPlaying) return
        val shortsPool =
            io.github.shivytyahoo.glidetube.player.shorts.ShortsPlayerPool
                .getInstance()
        if (!shortsPool.isPlaying()) return
        enterPlayerPictureInPictureMode(
            aspectRatio = shortsPool.activeVideoAspectRatio() ?: PORTRAIT_REEL_ASPECT_RATIO,
            isPlaying = true,
            navigation = PictureInPictureHelper.shortsNavigation,
        )
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        GlideCrashHandler.recordPhase("memory", "MainActivity.onTrimMemory level=$level")
        videoPlayerManager.get().handleMemoryPressure(
            trimLevel = level,
            videoVisible = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || isInPictureInPictureMode,
        )
    }

    fun enterPlayerPictureInPictureMode(
        aspectRatio: Float = PictureInPictureHelper.currentVideoAspectRatio,
        isPlaying: Boolean = true,
        openSettingsOnDenied: Boolean = false,
        navigation: PipQueueNavigation? = null,
    ): Boolean {
        if (cachedAppUiRoot == AppUiRoot.TV) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        if (!PictureInPictureHelper.isPipAllowed(this)) {
            if (openSettingsOnDenied) {
                PictureInPictureHelper.openPipSettings(this)
            }
            return false
        }

        pendingAutoPip = true
        val entered =
            PictureInPictureHelper.enterPipMode(
                activity = this,
                aspectRatio = aspectRatio,
                isPlaying = isPlaying,
                autoEnterEnabled = false,
                navigation = navigation,
            )
        if (!entered) {
            pendingAutoPip = false
        }
        return entered
    }

    private fun handOffVideoPlaybackToBackground() {
        GlideCrashHandler.recordPhase("background-handoff", "handOffVideoPlaybackToBackground")
        videoLifecycleLog("handOffVideoPlaybackToBackground")
        val playerManager =
            io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
                .getInstance()
        val playerState = playerManager.playerState.value
        if (
            playerState.currentVideoId != null &&
            (playerState.playWhenReady || playerState.isPlaying || playerState.isBuffering)
        ) {
            val video = GlobalPlayerState.currentVideo.value
            playerManager.startBackgroundService(
                videoId = video?.id ?: playerState.currentVideoId,
                title = video?.title?.ifEmpty { "Playing..." } ?: "Playing...",
                channel = video?.channelName ?: "",
                thumbnail = video?.thumbnailUrl ?: "",
            )
            playerManager.continueVideoPlaybackInBackground()
        }
    }

    private fun handleBackgroundPlaybackOnStop() {
        GlideCrashHandler.recordPhase("background-handoff", "handleBackgroundPlaybackOnStop")
        videoLifecycleLog("handleBackgroundPlaybackOnStop")
        val playerManager =
            io.github.shivytyahoo.glidetube.player.EnhancedPlayerManager
                .getInstance()
        val playerState = playerManager.playerState.value
        val hasActiveVideo =
            playerState.currentVideoId != null &&
                (playerState.playWhenReady || playerState.isPlaying || playerState.isBuffering)

        if (!hasActiveVideo) return

        val shouldKeepBackgroundPlayback =
            BackgroundPlaybackPolicy.shouldKeepPlaybackInBackground(
                backgroundPlaybackPreferenceEnabled = lifecyclePlaybackPreferences.settings.backgroundPlayEnabled,
                explicitBackgroundPlaybackActive = GlobalPlayerState.isExplicitBackgroundPlaybackActive.value,
                hasActiveVideo = hasActiveVideo,
            )

        if (shouldKeepBackgroundPlayback) {
            videoLifecycleLog("handleBackgroundPlaybackOnStop handoff")
            handOffVideoPlaybackToBackground()
        } else {
            videoLifecycleLog("handleBackgroundPlaybackOnStop pause")
            playerManager.pause()
            playerManager.parkVideoForBackground()
            playerManager.stopBackgroundService()
        }
    }

    companion object {
        const val EXTRA_BENCHMARK_BYPASS_ONBOARDING = "io.github.shivytyahoo.glidetube.extra.BENCHMARK_BYPASS_ONBOARDING"

        /** Opening the app checks for new subscription videos at most this often. */
        private const val FOREGROUND_CHECK_MIN_INTERVAL_MS = 30L * 60 * 1000
        private const val FOREGROUND_UPDATE_CHECK_MIN_INTERVAL_MS = 12L * 60 * 60 * 1000
    }
}
