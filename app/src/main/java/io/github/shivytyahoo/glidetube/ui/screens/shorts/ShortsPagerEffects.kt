package io.github.shivytyahoo.glidetube.ui.screens.shorts

import android.util.Log
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.model.ShortVideo
import io.github.shivytyahoo.glidetube.player.shorts.ShortsPlayerPool
import io.github.shivytyahoo.glidetube.player.shorts.ShortsRecoveryPolicy
import io.github.shivytyahoo.glidetube.ui.components.shared.LocalBatterySaver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "ShortsPagerEffects"

/** A reel the user swiped past in under a second was never really shown. */
private const val SHOWN_DWELL_MS = 1_000L

/** The audio track's first bytes warmed alongside the video: enough for the first second. */
private const val AUDIO_WARM_BYTES = 1_000_000L

/** A breath between recovery resolves, so a refused reel does not hammer the ladder. */
private const val RECOVERY_RETRY_DELAY_MS = 500L

/**
 * Prepares the settled reel and its neighbours whenever the pager rests, and re-resolves them when
 * the quality preference changes underneath a running reel.
 */
@Composable
internal fun ShortsPagerPlaybackEffects(
    pagerState: PagerState,
    shorts: List<ShortVideo>,
    targetHeight: Int?,
    playerPreferences: PlayerPreferences,
    viewModel: ShortsViewModel,
) {
    val context = LocalContext.current
    val settledPage = pagerState.settledPage
    val settledShortId = shorts.getOrNull(settledPage)?.id
    val preparedShortId = remember { mutableStateOf<String?>(null) }
    val batterySaver = LocalBatterySaver.current

    LaunchedEffect(settledPage, settledShortId, targetHeight, batterySaver) {
        val height = targetHeight ?: return@LaunchedEffect
        val current = shorts.getOrNull(settledPage) ?: return@LaunchedEffect
        preparedShortId.value = null
        val playerPool = ShortsPlayerPool.getInstance()
        playerPool.initialize(context)
        playerPool.setCurrentVideo(current)
        val preferredLang = playerPreferences.preferredAudioLanguage.first()

        playerPool.activatePlayer(settledPage, current.id)
        // A refused stream used to freeze the reel for good: the player errored to IDLE, the
        // dead URLs stayed cached, and swiping back only resumed the dead player. Now the
        // failure invalidates the cache and re-resolves fresh URLs from an ungated client,
        // resuming near the freeze point. Bounded per settle so it cannot loop; swiping away
        // cancels it, and swiping back grants a fresh budget. A neighbour's failure only
        // invalidates its cache — its own settle-time prepare does the rest.
        launch {
            var attemptsUsed = 0
            playerPool.playbackErrors.collect { error ->
                if (error.index != settledPage || error.videoId != current.id) {
                    viewModel.invalidatePlaybackStreams(error.videoId)
                    return@collect
                }
                if (!ShortsRecoveryPolicy.shouldRecover(error.errorCode, attemptsUsed)) return@collect
                while (attemptsUsed < ShortsRecoveryPolicy.MAX_ATTEMPTS_PER_SETTLE) {
                    attemptsUsed++
                    viewModel.invalidatePlaybackStreams(current.id)
                    val recovered =
                        prepareReel(
                            playerPool,
                            viewModel,
                            settledPage,
                            current,
                            height,
                            preferredLang,
                            shouldPlay = true,
                            startPositionMs = error.positionMs,
                        )
                    if (recovered) break
                    if (attemptsUsed < ShortsRecoveryPolicy.MAX_ATTEMPTS_PER_SETTLE) {
                        delay(RECOVERY_RETRY_DELAY_MS)
                    }
                }
            }
        }
        prepareReel(playerPool, viewModel, settledPage, current, height, preferredLang, shouldPlay = true)
        viewModel.loadShortDetails(current.id)
        // The reel's own AI chip reads the watch page, so it loads with the reel, not on sheet open.
        viewModel.loadShortDescription(current.id)
        launch {
            delay(SHOWN_DWELL_MS)
            viewModel.onReelShown(current.id)
        }

        playerPool.releaseUnusedPlayers(settledPage)
        preparedShortId.value = current.id
    }

    // Keyed on the neighbours' ids as well as the page: enrichment can reorder the reels after the
    // current one, and the pool would otherwise keep buffering whichever short used to sit there.
    // Kept apart from the effect above so a neighbour change never re-activates a paused reel.
    val previousShortId = shorts.getOrNull(settledPage - 1)?.id
    val nextShortId = shorts.getOrNull(settledPage + 1)?.id
    val preloadShortId = shorts.getOrNull(settledPage + 2)?.id
    val preloadShortId3 = shorts.getOrNull(settledPage + 3)?.id
    val preloadShortId4 = shorts.getOrNull(settledPage + 4)?.id
    val preloadShortId5 = shorts.getOrNull(settledPage + 5)?.id
    val preloadBehindId2 = shorts.getOrNull(settledPage - 2)?.id
    val preloadBehindId3 = shorts.getOrNull(settledPage - 3)?.id
    val preloadBehindId4 = shorts.getOrNull(settledPage - 4)?.id
    val preloadBehindId5 = shorts.getOrNull(settledPage - 5)?.id
    LaunchedEffect(
        settledPage,
        settledShortId,
        previousShortId,
        nextShortId,
        preloadShortId,
        preloadShortId3,
        preloadShortId4,
        preloadShortId5,
        preloadBehindId2,
        preloadBehindId3,
        preloadBehindId4,
        preloadBehindId5,
        targetHeight,
    ) {
        val height = targetHeight ?: return@LaunchedEffect
        val currentId = settledShortId ?: return@LaunchedEffect
        val settled = settledPage
        val playerPool = ShortsPlayerPool.getInstance()
        // Each resolve mints a BotGuard PoToken, and those serialise on one process-wide WebView, so
        // the neighbours wait for the short the user is looking at rather than queue ahead of it.
        snapshotFlow { preparedShortId.value }.first { it == currentId }
        val preferredLang = playerPreferences.preferredAudioLanguage.first()

        shorts.getOrNull(settled + 1)?.let { next ->
            launch { prepareReel(playerPool, viewModel, settled + 1, next, height, preferredLang, shouldPlay = false) }
        }
        shorts.getOrNull(settled - 1)?.let { previous ->
            launch { prepareReel(playerPool, viewModel, settled - 1, previous, height, preferredLang, shouldPlay = false) }
        }
        // Two to five ahead and behind: resolved, and their first bytes warmed into the
        // shared cache — never handed to a player (the 3 slots already hold current, next
        // and previous). DASH reels warm too: the generated manifest's segments are byte
        // ranges of the same video URL the player reads through the same cache. Sequential
        // and last, so warming never competes with the visible short; the effect's
        // cancellation on the next settle stops the queue mid-flight. Battery saver:
        // speculative warming is the first thing to go — current, next and previous are the
        // pool's own slots and stay, so swiping never stalls.
        if (!batterySaver) {
            launch {
                for (offset in listOf(2, 3, 4, 5, -2, -3, -4, -5)) {
                    val reel = shorts.getOrNull(settled + offset) ?: continue
                    val streams = runCatching { viewModel.getPlaybackStreams(reel.id, height, preferredLang) }.getOrNull() ?: continue
                    runCatching { playerPool.warmAhead(reel.id, streams.videoUrl) }
                    streams.audioUrl?.let { audioUrl ->
                        runCatching { playerPool.warmAhead(reel.id, audioUrl, AUDIO_WARM_BYTES) }
                    }
                }
            }
        }
    }

    val previousTargetHeight = remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(targetHeight) {
        val height = targetHeight ?: return@LaunchedEffect
        val previous = previousTargetHeight.value
        previousTargetHeight.value = height
        // The first non-null value is the preference loading, not the user changing it. The settle
        // effect above already prepares at that height.
        if (previous == null || height == previous) return@LaunchedEffect

        val settled = pagerState.settledPage
        val playerPool = ShortsPlayerPool.getInstance()
        val preferredLang = playerPreferences.preferredAudioLanguage.first()

        shorts.getOrNull(settled)?.let { current -> reloadReel(playerPool, viewModel, settled, current, height, preferredLang) }
        shorts.getOrNull(settled + 1)?.let { next ->
            launch { reloadReel(playerPool, viewModel, settled + 1, next, height, preferredLang) }
        }
        shorts.getOrNull(settled - 1)?.let { previousShort ->
            launch { reloadReel(playerPool, viewModel, settled - 1, previousShort, height, preferredLang) }
        }
    }
}

private suspend fun prepareReel(
    playerPool: ShortsPlayerPool,
    viewModel: ShortsViewModel,
    index: Int,
    short: ShortVideo,
    targetHeight: Int,
    preferredLang: String,
    shouldPlay: Boolean,
    startPositionMs: Long = 0L,
): Boolean {
    try {
        val streams = viewModel.getPlaybackStreams(short.id, targetHeight, preferredLang)
        if (streams == null) {
            Log.w(TAG, "No stream URL resolved for ${short.id}")
            return false
        }
        playerPool.prepare(
            index = index,
            videoId = short.id,
            videoUrl = streams.videoUrl,
            audioUrl = streams.audioUrl,
            shouldPlay = shouldPlay,
            videoDashManifest = streams.videoDashManifest,
            audioDashManifest = streams.audioDashManifest,
            startPositionMs = startPositionMs,
        )
        return true
    } catch (e: Exception) {
        Log.e(TAG, "Failed to prepare player for ${short.id}", e)
        return false
    }
}

private suspend fun reloadReel(
    playerPool: ShortsPlayerPool,
    viewModel: ShortsViewModel,
    index: Int,
    short: ShortVideo,
    targetHeight: Int,
    preferredLang: String,
) {
    try {
        val streams = viewModel.getPlaybackStreams(short.id, targetHeight, preferredLang) ?: return
        playerPool.reloadWithVideoUrl(index, short.id, streams.videoUrl, streams.videoDashManifest)
    } catch (e: Exception) {
        Log.e(TAG, "Quality change: failed to reload ${short.id}", e)
    }
}
