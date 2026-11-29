package io.github.shivytyahoo.glidetube.player.stream

import android.util.Log
import io.github.shivytyahoo.glidetube.data.local.PlayerPreferences
import io.github.shivytyahoo.glidetube.data.local.SessionHistory
import io.github.shivytyahoo.glidetube.data.local.VideoQuality
import io.github.shivytyahoo.glidetube.data.model.Video
import io.github.shivytyahoo.glidetube.data.repository.SponsorBlockRepository
import io.github.shivytyahoo.glidetube.data.repository.YouTubeRepository
import io.github.shivytyahoo.glidetube.data.video.DownloadedVideo
import io.github.shivytyahoo.glidetube.data.video.VideoDownloadManager
import io.github.shivytyahoo.glidetube.di.IoDispatcher
import io.github.shivytyahoo.glidetube.di.NetworkIoDispatcher
import io.github.shivytyahoo.glidetube.player.sabr.SabrRoutingPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** The preference reads every stream resolution needs. */
internal data class StreamPreferences(
    val quality: VideoQuality,
    val audioLanguage: String,
    val codecKey: String,
    val subtitleLanguage: String,
    /** A forced method is Watch-only: live always plays through the live branch. */
    val method: PlaybackMethod,
)

/**
 * What a failed extraction means for the player screen. A wall (BOT_WALL or NETWORK_WALL) is
 * never an error to show — the load retries silently instead — so it maps to no cause and the
 * generic retryable error. Only a sign-in wall still surfaces, because that video genuinely
 * needs an account.
 */
internal fun failureCauseForBlock(block: PlaybackBlock?): Throwable? =
    when (block) {
        PlaybackBlock.BOT_WALL, PlaybackBlock.NETWORK_WALL -> null
        PlaybackBlock.LOGIN_REQUIRED -> PlaybackBlockedException(block)
        null -> null
    }

/**
 * Turns a video id into something the player screen can play.
 *
 * A finished download wins outright and costs no network; otherwise it runs the InnerTube client
 * ladder, escalates to a SABR session when expired URLs force it, and falls back to a premiere
 * countdown when nothing plays. It owns every network call the load makes and holds no player-screen
 * state: results are handed back as [ResolvedPlayback] steps, in the order the screen has to act on
 * them.
 */
class PlaybackLoadResolver
    @Inject
    constructor(
        private val repository: YouTubeRepository,
        private val viewHistory: SessionHistory,
        private val playerPreferences: PlayerPreferences,
        private val videoDownloadManager: VideoDownloadManager,
        private val sponsorBlockRepository: SponsorBlockRepository,
        @NetworkIoDispatcher private val networkDispatcher: CoroutineDispatcher,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        /**
         * @param scope the caller's load job, which owns the extraction so it ends with that job.
         * @param isCurrent whether the load that started this resolution is still the current one.
         * @param resolveUpcoming the caller's premiere lookup, kept there because the decision reads
         *   the video the screen already has cached.
         */
        suspend fun resolve(
            scope: CoroutineScope,
            request: PlaybackResolutionRequest,
            isCurrent: () -> Boolean,
            resolveUpcoming: suspend (videoId: String, knownUpcoming: Boolean) -> UpcomingPremiere,
            onStep: suspend (ResolvedPlayback) -> Unit,
        ) {
            val videoId = request.videoId

            try {
                val localCopy = localCopyOf(videoId)
                currentCoroutineContext().ensureActive()
                if (localCopy != null) {
                    Log.d(TAG, "Found offline video at ${localCopy.filePath}")
                    val storedSponsorBlockJson = videoDownloadManager.getSponsorBlockData(videoId)
                    if (!isCurrent()) return
                    onStep(
                        ResolvedPlayback.LocalCopyReady(
                            localFilePath = localCopy.filePath,
                            offlineSegments = sponsorBlockRepository.parseSegments(storedSponsorBlockJson),
                            needsSponsorBlockBackfill = storedSponsorBlockJson == null,
                            downloadedVideo = localCopy.video,
                        ),
                    )
                    return
                }

                // The forced method is read up front: the extraction it launches and the
                // preferences it reads must agree on one method for this load.
                val method = withContext(ioDispatcher) { playerPreferences.playbackMethod.first() }
                // A user-forced SABR load is the same forced-SABR extraction as a 403-expiry
                // reload, including its fallback to the full ladder below.
                val forceSabr = request.escalateToSabr || method == PlaybackMethod.SABR
                val innerTubeDeferred =
                    scope.async(networkDispatcher) {
                        extractInnerTube(
                            videoId,
                            forceSabr = forceSabr,
                            // The SABR upgrade for a quality-incomplete direct ladder must not
                            // hold first frame: extract direct-only here and run the upgrade in
                            // the background once the direct result has shipped (see
                            // maybeStartBackgroundSabrUpgrade). A forced-SABR reload has no
                            // direct result to ship, so it keeps the inline path.
                            skipSabrUpgrade = !forceSabr,
                            forcedMethod = method,
                        )
                    }

                // Startup-critical disk reads, resolved in parallel with stream extraction so the
                // playback-preparation path below never blocks on DataStore/DB.
                val savedPositionDeferred =
                    scope.async(ioDispatcher) {
                        request.resumePositionOverrideMs?.takeIf { it > 0L }
                            ?: viewHistory.getPlaybackPosition(videoId).first()
                    }
                val autoplayDeferred = scope.async(ioDispatcher) { playerPreferences.autoplayEnabled.first() }
                val preferences = withContext(ioDispatcher) { readStreamPreferences(request.isWifi, method) }

                val playbackLoadTimeoutMs = if (forceSabr) SABR_LOAD_TIMEOUT_MS else LOAD_TIMEOUT_MS
                withTimeout(playbackLoadTimeoutMs) {
                    resolveStreams(
                        scope = scope,
                        request = request,
                        preferences = preferences,
                        forceSabr = forceSabr,
                        innerTubeDeferred = innerTubeDeferred,
                        savedPositionDeferred = savedPositionDeferred,
                        autoplayDeferred = autoplayDeferred,
                        isCurrent = isCurrent,
                        resolveUpcoming = resolveUpcoming,
                        onStep = onStep,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Video info load timed out for $videoId", e)
                if (isCurrent()) {
                    onStep(upcomingOrFailure(videoId, PlaybackFailure.TIMEOUT, null, null, resolveUpcoming))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Exception loading video $videoId", e)
                if (isCurrent()) {
                    onStep(upcomingOrFailure(videoId, PlaybackFailure.UNEXPECTED, e, null, resolveUpcoming))
                }
            }
        }

        private suspend fun resolveStreams(
            scope: CoroutineScope,
            request: PlaybackResolutionRequest,
            preferences: StreamPreferences,
            forceSabr: Boolean,
            innerTubeDeferred: Deferred<InnerTubeVideoStreamExtractor.VideoExtractionResult?>,
            savedPositionDeferred: Deferred<Long>,
            autoplayDeferred: Deferred<Boolean>,
            isCurrent: () -> Boolean,
            resolveUpcoming: suspend (String, Boolean) -> UpcomingPremiere,
            onStep: suspend (ResolvedPlayback) -> Unit,
        ) {
            val videoId = request.videoId
            Log.d(TAG, "Loading video $videoId with preferred quality: ${preferences.quality.label} (isWifi=${request.isWifi})")

            var innerTubeResult = innerTubeDeferred.await()
            currentCoroutineContext().ensureActive()
            if (!isCurrent()) return

            if (forceSabr && innerTubeResult == null) {
                // The blanket refusal below was written when every fast client was session-gated, so
                // a re-extraction could only hand back the URLs that had just 403'd. The full ladder
                // now steps over a walled VISIONOS to TV_TIZEN (#921), so one retry is a real second
                // chance, and the only thing standing between a device that cannot mint a PoToken
                // (no or broken WebView) and playback that never resumes. Still budgeted per video.
                //
                // This is also the forced-SABR deviation from a strict no-fallback rule, and it
                // is deliberate: a SABR session never receives an init segment, so ExoPlayer
                // cannot sniff it and a SABR-only load would fail however long the pipeline
                // waits (measured 2026-09-21). A forced SABR that extracts nothing therefore
                // falls back to the re-minted direct ladder instead of failing the video.
                Log.w(TAG, "Forced-SABR reload for $videoId produced no SABR session — retrying the full client ladder")
                innerTubeResult =
                    withTimeoutOrNull(INNERTUBE_TIMEOUT_MS) {
                        InnerTubeVideoStreamExtractor.extract(videoId, forceSabr = false)
                    }?.takeIf { innerTubeCanStartPlayback(it) }
                currentCoroutineContext().ensureActive()
                if (!isCurrent()) return
            }

            if (forceSabr && innerTubeResult == null) {
                Log.e(TAG, "Forced-SABR reload for $videoId produced no playable session — giving up on this attempt")
                if (isCurrent()) {
                    onStep(ResolvedPlayback.Failed(PlaybackFailure.EXTRACTION, extractionFailureCause(videoId), relatedVideos = null))
                }
                return
            }

            val liveFromInnerTube =
                innerTubeResult?.isLive == true &&
                    (!innerTubeResult.liveHlsUrl.isNullOrEmpty() || !innerTubeResult.liveDashUrl.isNullOrEmpty())

            // The related lane, the autoplay candidates and the queue all read this one list, and
            // it is filled from the watch response once playback is under way rather than held for
            // here: a load that waited on it would be waiting on a second request.
            val relatedVideos = emptyList<Video>()

            if (liveFromInnerTube && innerTubeResult != null) {
                onStep(ResolvedPlayback.Live(innerTubeResult, relatedVideos))
            } else if (innerTubeResult != null && innerTubeHasPlayableVod(innerTubeResult)) {
                onStep(
                    ResolvedPlayback.VodFromInnerTube(
                        result = innerTubeResult,
                        relatedVideos = relatedVideos,
                        preferredQuality = preferences.quality,
                        preferredAudioLanguage = preferences.audioLanguage,
                        preferredCodecKey = preferences.codecKey,
                        preferredSubtitleLanguage = preferences.subtitleLanguage,
                        resumePositionOverrideMs = request.resumePositionOverrideMs,
                        // Only the user's own SABR choice prefers SABR rendering: a 403-expiry
                        // reload keeps the measured behaviour of playing its direct formats.
                        sabrPreferred = preferences.method == PlaybackMethod.SABR,
                    ),
                )
                // First frame is already on its way: the <720p SABR upgrade runs in the
                // background now and only its outcome is recorded. A late win is never swapped
                // into playback — Media3 owns the prepared source and there is no safe
                // mid-playback ladder swap. The forced-SABR reload already ran its upgrade
                // inline, so it never starts a second one here. A forced method never starts
                // one either: its outcome could never be used under the forced client.
                if (!forceSabr && preferences.method == PlaybackMethod.AUTO) {
                    maybeStartBackgroundSabrUpgrade(scope, videoId, innerTubeResult, isCurrent)
                }
            } else {
                Log.e(TAG, "InnerTube resolved nothing playable for $videoId and no offline copy found.")
                onStep(
                    upcomingOrFailure(videoId, PlaybackFailure.EXTRACTION, extractionFailureCause(videoId), relatedVideos, resolveUpcoming),
                )
            }
        }

        private suspend fun upcomingOrFailure(
            videoId: String,
            failure: PlaybackFailure,
            cause: Throwable?,
            relatedVideos: List<Video>?,
            resolveUpcoming: suspend (String, Boolean) -> UpcomingPremiere,
        ): ResolvedPlayback {
            val upcoming = resolveUpcoming(videoId, false)
            return if (upcoming.isUpcoming) {
                ResolvedPlayback.Upcoming(relatedVideos.orEmpty(), upcoming.scheduledStartMs, upcoming.details)
            } else {
                ResolvedPlayback.Failed(failure, cause, relatedVideos)
            }
        }

        private fun extractionFailureCause(videoId: String): Throwable? =
            failureCauseForBlock(InnerTubeVideoStreamExtractor.blockOf(videoId))

        /**
         * Starts the <720p SABR upgrade for a direct result that already shipped, as a child of
         * the load job so it ends with the load and dies when a newer load supersedes it. The
         * upgrade is bounded by [SabrRoutingPolicy.UPGRADE_BUDGET_MS] inside the extractor and
         * its outcome is only recorded: by the time it lands, playback has started on the direct
         * result, and a second Vod step would be dropped by the preparer's
         * `isPreparedForPlayback` guard (and would double-fire the watch-history ping and the
         * auto-download resolution), so nothing is re-emitted.
         */
        private fun maybeStartBackgroundSabrUpgrade(
            scope: CoroutineScope,
            videoId: String,
            direct: InnerTubeVideoStreamExtractor.VideoExtractionResult,
            isCurrent: () -> Boolean,
        ) {
            if (direct.isLive || direct.sabrInfo != null) return
            val directMaxHeight = direct.videoFormats.maxOfOrNull { it.height ?: 0 } ?: 0
            if (!SabrRoutingPolicy.shouldAttemptSabrUpgrade(directMaxHeight)) return
            if (!isCurrent()) return
            scope.launch(networkDispatcher) {
                try {
                    val upgraded = InnerTubeVideoStreamExtractor.upgradeToSabr(videoId, direct)
                    if (!isCurrent()) return@launch
                    val sabrHeight = upgraded.sabrInfo?.videoHeight
                    if (SabrRoutingPolicy.backgroundUpgradeWon(directMaxHeight, sabrHeight)) {
                        Log.w(
                            TAG,
                            "Background SABR upgrade for $videoId would have won " +
                                "(${directMaxHeight}p → ${sabrHeight}p) but arrived after first frame — " +
                                "keeping direct playback",
                        )
                    } else {
                        Log.d(
                            TAG,
                            "Background SABR upgrade for $videoId did not beat direct ${directMaxHeight}p — " +
                                "keeping direct playback",
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.d(TAG, "Background SABR upgrade failed for $videoId: ${e.message}")
                }
            }
        }

        private suspend fun extractInnerTube(
            videoId: String,
            forceSabr: Boolean,
            skipSabrUpgrade: Boolean = false,
            forcedMethod: PlaybackMethod = PlaybackMethod.AUTO,
        ): InnerTubeVideoStreamExtractor.VideoExtractionResult? =
            try {
                if (forceSabr) {
                    InnerTubeVideoStreamExtractor.extract(videoId, forceSabr = true, forcedMethod = forcedMethod)
                } else {
                    withTimeoutOrNull(INNERTUBE_TIMEOUT_MS) {
                        InnerTubeVideoStreamExtractor.extract(
                            videoId,
                            forceSabr = false,
                            skipSabrUpgrade = skipSabrUpgrade,
                            forcedMethod = forcedMethod,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "InnerTube extraction failed for $videoId: ${e.message}")
                null
            }

        private suspend fun readStreamPreferences(
            isWifi: Boolean,
            method: PlaybackMethod,
        ): StreamPreferences =
            StreamPreferences(
                quality =
                    if (isWifi) {
                        playerPreferences.defaultQualityWifi.first()
                    } else {
                        playerPreferences.defaultQualityCellular.first()
                    },
                audioLanguage = playerPreferences.preferredAudioLanguage.first(),
                codecKey = playerPreferences.videoCodecPriority.first(),
                subtitleLanguage = playerPreferences.preferredSubtitleLanguage.first(),
                method = method,
            )

        private suspend fun localCopyOf(videoId: String): DownloadedVideo? =
            try {
                videoDownloadManager.findLocalCopy(videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Local copy lookup failed for $videoId", e)
                null
            }

        internal companion object {
            const val TAG = "PlaybackLoadResolver"
            const val INNERTUBE_TIMEOUT_MS = 25_000L
            const val LOAD_TIMEOUT_MS = 30_000L
            const val SABR_LOAD_TIMEOUT_MS = 120_000L

            /**
             * A SABR session used to count as unplayable on its own: the server never sends an
             * init segment to ExoPlayer's generic sources, so a SABR-only load failed however
             * long the pipeline waited (measured 2026-09-21). That is still true of the generic
             * sources — but the native SABR datasource fetches init segments through the
             * session itself, and MediaLoader falls back to it when no direct source resolves.
             * A resolved session is therefore playable; playability is the direct formats OR
             * the session.
             */
            fun innerTubeHasPlayableVod(result: InnerTubeVideoStreamExtractor.VideoExtractionResult): Boolean {
                if (result.isLive) return false
                val hasVideo = result.videoFormats.any { !it.url.isNullOrEmpty() }
                val hasAudio = result.audioFormats.any { !it.url.isNullOrEmpty() }
                return (hasVideo && hasAudio) || result.sabrInfo != null
            }

            fun innerTubeCanStartPlayback(result: InnerTubeVideoStreamExtractor.VideoExtractionResult): Boolean {
                val hasLiveManifest =
                    result.isLive &&
                        (!result.liveHlsUrl.isNullOrEmpty() || !result.liveDashUrl.isNullOrEmpty())
                return hasLiveManifest || innerTubeHasPlayableVod(result)
            }
        }
    }
