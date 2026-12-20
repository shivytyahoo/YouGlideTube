package io.github.shivytyahoo.glidetube.player.quality

import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.BandwidthMeter
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import io.github.shivytyahoo.glidetube.player.config.VideoSizeCap
import io.github.shivytyahoo.glidetube.player.config.adaptiveTrackSelectorDefaults
import io.github.shivytyahoo.glidetube.player.config.resetVideoSizeTo
import io.github.shivytyahoo.glidetube.player.state.EnhancedPlayerState
import io.github.shivytyahoo.glidetube.player.state.QualityOption
import io.github.shivytyahoo.glidetube.player.stream.VideoCodecUtils
import io.github.shivytyahoo.glidetube.utils.ShivLog
import kotlinx.coroutines.flow.MutableStateFlow
import org.schabi.newpipe.extractor.stream.VideoStream

@UnstableApi
class QualityManager(
    private val bandwidthMeter: BandwidthMeter?,
    private val trackSelector: DefaultTrackSelector?,
    private val videoSizeCap: VideoSizeCap,
    private val stateFlow: MutableStateFlow<EnhancedPlayerState>,
    // Receives the stream to switch to and the position playback must resume from.
    private val onQualitySwitch: (VideoStream, Long) -> Unit,
    // A weak device ranks H.264 first whatever the preference says; on TV the codec families
    // rank by the hardware-probed order instead. Both default to today's behaviour.
    weakDevice: Boolean = false,
    private val familyOrder: List<String>? = null,
    // The track selector's mime order on TV, so a later quality switch does not silently
    // revert it to the phone order.
    private val tvMimeTypes: Array<String>? = null,
    // TV-only policy: the initial pick is capped at 1080p, top-rung climbs need sustained
    // evidence, and a decoder overload lands on a known-good rung. False keeps phones
    // exactly as they are.
    private val isTelevision: Boolean = false,
    // Warms a tapped rung's first bytes into the cache before the switch moves to it.
    private val onWarmRung: ((VideoStream, Long) -> Unit)? = null,
) {
    /**
     * The phone weak-device policy (H.264 first, single-family ladder) must not run on
     * TV: a 2 GB TV reports a small heap, so it counted as weak, Auto anchored in H.264
     * and its ladder topped out at 1080p even where the hardware probes prove VP9/AV1
     * decode 2160p. On TV the probed family order and the decoder gate decide instead;
     * weak phones keep the H.264 policy exactly as before.
     */
    private val weakDevice: Boolean = weakDevice && !isTelevision

    companion object {
        private const val TAG = "QualityManager"
        private const val MIN_QUALITY_SWITCH_INTERVAL_MS = 10_000L

        fun normalizeQualityHeight(rawHeight: Int): Int = VideoCodecUtils.normalizeQualityHeight(rawHeight)
    }

    // Quality mode tracking
    var isAdaptiveQualityEnabled = true
        private set

    /** The rung actually playing under a manual pin, after clamping to what this video offers. */
    var manualQualityHeight: Int? = null
        private set

    /**
     * The height the viewer actually asked for, preserved separately from the effective
     * clamp above: a 4320p pin on a video that tops out at 2160p plays 2160p here and
     * asks for 4320p again on the next video. Cleared only by choosing Auto.
     */
    var requestedManualHeight: Int? = null
        private set

    /** The codec family the viewer tapped, when the tap named one. */
    var requestedManualCodec: String? = null
        private set

    /** Whether the display shows HDR; Auto ladders drop HDR rungs when it does not. */
    var displaySupportsHdr: Boolean = true

    // Adaptive quality monitoring
    var lastBandwidthCheckTime = 0L
        private set
    var lastAdaptiveQualityHeight = 0
        private set
    var consecutiveBufferingCount = 0
        private set

    private var lastQualitySwitchTime = 0L

    /**
     * The loaded source is a multi-representation DASH manifest — a generated ladder, or
     * YouTube's own manifest — so a quality change can move within it instead of reloading.
     * A player-response `dashManifestUrl` alone does not prove this: a pinned load bypasses
     * the native manifest for a generated single-representation one.
     */
    var isMultiRungDashSource = false

    /** Media3 is adapting over a ladder source, so Auto's own bandwidth checks stand down. */
    var isAdaptiveLadderActive = false

    /**
     * The rungs of the manifest actually loaded, snapshotted at load time. The rung
     * check used to recompute the ladder from the current anchor, mode and failure
     * set — all of which move between load and tap — so a rung the manifest plainly
     * carried read as absent and the switch reloaded, discarding the buffer.
     */
    private var loadedLadderStreams: List<VideoStream> = emptyList()

    fun setLoadedLadder(streams: List<VideoStream>) {
        loadedLadderStreams = streams
    }

    /**
     * The tallest rung this video may climb back to after the decoder failed a taller one:
     * Auto's upgrade path climbs on bandwidth alone, and bandwidth is fine at a rung the
     * decoder cannot play, so without the cap it would climb straight back into the stutter.
     * Null until a decoder step-down sets it; a new video clears it.
     */
    var decoderLimitedMaxHeight: Int? = null
        private set

    // Available streams
    private var availableVideoStreams: List<VideoStream> = emptyList()
    private var currentVideoStream: VideoStream? = null

    var preferredCodecKey: String? = null

    // Track failed streams
    private val failedStreamUrls = mutableSetOf<String>()
    private val failedStreamVariants = mutableSetOf<String>()
    var streamErrorCount = 0
        private set

    /**
     * Update available video streams.
     */
    fun setAvailableStreams(streams: List<VideoStream>) {
        availableVideoStreams = streams.distinctBy { it.getContent() }.sortedByDescending { qualityHeight(it) }
    }

    /**
     * Set the current video stream.
     */
    fun setCurrentStream(stream: VideoStream?) {
        currentVideoStream = stream
        lastAdaptiveQualityHeight = stream?.let(::qualityHeight) ?: 0
    }

    /**
     * Get the current video stream.
     */
    fun getCurrentStream(): VideoStream? = currentVideoStream

    /**
     * Reset quality state for a new video.
     * Defaults to adaptive mode; call setManualMode() after if user has non-AUTO preference.
     * A viewer-tapped manual request survives: it is restored on the new video, clamped
     * to what that video offers, until the viewer chooses Auto.
     */
    fun resetForNewVideo() {
        failedStreamUrls.clear()
        failedStreamVariants.clear()
        streamErrorCount = 0
        currentVideoStream = null
        isAdaptiveQualityEnabled = true
        manualQualityHeight = null
        consecutiveBufferingCount = 0
        lastQualitySwitchTime = 0L
        isMultiRungDashSource = false
        isAdaptiveLadderActive = false
        loadedLadderStreams = emptyList()
        decoderLimitedMaxHeight = null
        applyAdaptiveTrackSelectorDefaults()
    }

    /**
     * Set manual (fixed) quality mode at the effective [height] this video can serve.
     * Called when user has a non-AUTO quality preference, and with [userRequested] when
     * the viewer tapped the rung themselves: only a tap records the request that later
     * videos restore, so a preference change is never overridden by an old preference.
     */
    fun setManualMode(
        height: Int,
        userRequested: Boolean = false,
        codecKey: String? = null,
    ) {
        isAdaptiveQualityEnabled = false
        manualQualityHeight = normalizeQualityHeight(height)
        if (userRequested) {
            requestedManualHeight = normalizeQualityHeight(height)
            requestedManualCodec = codecKey
        }
        Log.d(TAG, "Manual quality mode set: ${manualQualityHeight}p (adaptive disabled)")
    }

    /**
     * The stream the preserved manual request resolves to on this video, or null when no
     * request is standing. The effective rung clamps to the tallest at or below the
     * request; the request itself is untouched.
     */
    fun resolveRequestedManualStream(): VideoStream? = requestedManualHeight?.let { pickManualStream(it, requestedManualCodec) }

    /** Records a viewer-tapped manual request from a path that constrains the selector itself (live, SABR). */
    fun recordManualRequest(
        height: Int,
        codecKey: String? = null,
    ) {
        requestedManualHeight = normalizeQualityHeight(height)
        requestedManualCodec = codecKey
    }

    /** Choosing Auto anywhere clears the standing manual request. */
    fun clearManualRequest() {
        requestedManualHeight = null
        requestedManualCodec = null
    }

    /**
     * Mark a stream URL as failed.
     */
    fun markStreamFailed(url: String) {
        failedStreamUrls.add(url)
        availableVideoStreams.firstOrNull { streamKey(it) == url }?.let { stream ->
            failedStreamVariants.add(failureVariantKey(stream))
        }
        streamErrorCount++
        Log.w(TAG, "Stream marked as failed: $url - Error count: $streamErrorCount")
    }

    /** Counts one stream error that did not mark a stream failed (that path counts itself). */
    fun incrementStreamErrors() {
        streamErrorCount++
    }

    /**
     * Reset stream error count.
     */
    fun resetStreamErrors() {
        streamErrorCount = 0
    }

    /**
     * Check if a stream URL has failed.
     */
    fun hasStreamFailed(url: String): Boolean {
        if (failedStreamUrls.contains(url)) return true
        return availableVideoStreams
            .firstOrNull { streamKey(it) == url }
            ?.let { failedStreamVariants.contains(failureVariantKey(it)) }
            ?: false
    }

    /**
     * Get all working streams (streams that haven't failed).
     */
    fun getWorkingStreams(): List<VideoStream> =
        availableVideoStreams.filter {
            !failedStreamUrls.contains(streamKey(it)) &&
                !failedStreamVariants.contains(failureVariantKey(it))
        }

    private fun qualityHeight(stream: VideoStream): Int = normalizeQualityHeight(VideoCodecUtils.qualityHeightFromStream(stream))

    /**
     * Select smart initial quality based on bandwidth.
     */
    fun selectSmartInitialQuality(): VideoStream? {
        val estimatedBandwidth = bandwidthMeter?.bitrateEstimate ?: PlayerConfig.INITIAL_BANDWIDTH_ESTIMATE
        val smartStream =
            AutoQualityPolicy.cappedInitialPick(getWorkingStreams(), estimatedBandwidth, preferredCodecKey, weakDevice, familyOrder)
        Log.d(
            TAG,
            "Smart quality selection: bandwidth=${estimatedBandwidth / 1_000_000}Mbps, selected=${smartStream?.let(::qualityHeight)}p",
        )
        return smartStream
    }

    /**
     * Cap Media3's rendered rung at [stream]'s height for a fresh Auto load. The anchor alone
     * cannot lower it: Media3 picks the ladder's initial rung from the live bandwidth estimate,
     * which a burst phase inflates far above the sustained link. The anchor is moved to the
     * capped pick too, so the ceiling, the logged anchor and the shown quality agree.
     */
    fun applyStartLowConstraint(stream: VideoStream?) {
        if (!isAdaptiveQualityEnabled || stream == null) return
        // On TV the start-low pick is capped at 1080p until sustained evidence exists: a
        // burst-inflated estimate would otherwise start every video at a 4K rung the link
        // and the decoder have not proven they can hold.
        val capped = if (isTelevision) tvInitialCap(stream) else stream
        if (!isMultiRungDashSource && adaptiveLadder(capped).size < 2) return
        currentVideoStream = capped
        lastAdaptiveQualityHeight = qualityHeight(capped)
        // Ceiling only: Media3 may render any rung at or below the start-low pick, so a
        // weak link steps down inside the ladder instead of being boxed at the ceiling.
        switchDashQualitySeamlessly(capped.height, qualityHeight(capped), exactBox = false)
    }

    /**
     * The tallest known-good rung at or below the TV initial cap, VP9 first at that height,
     * or [stream] itself when nothing qualifies — the cap never strands a video with no rung.
     */
    private fun tvInitialCap(stream: VideoStream): VideoStream {
        if (qualityHeight(stream) <= PlayerConfig.TV_INITIAL_MAX_HEIGHT) return stream
        return getWorkingStreams()
            .filter { qualityHeight(it) <= PlayerConfig.TV_INITIAL_MAX_HEIGHT }
            .minWithOrNull(
                compareByDescending<VideoStream> { qualityHeight(it) }
                    .thenBy { VideoCodecUtils.codecRankWithPreference(it, preferredCodecKey, weakDevice, familyOrder) }
                    .thenBy { it.bitrate },
            ) ?: stream
    }

    /**
     * Buffer that must be ahead before Auto climbs a rung. On TV the gate is scaled to the
     * TV buffer window: the phone gate (30 s) sat outside the low-RAM TV window, so no climb
     * was ever reachable there and Auto stayed at the start-low rung.
     */
    private fun abrMinBufferForQualityIncreaseMs(): Int =
        if (isTelevision) {
            PlayerConfig.TV_ABR_MIN_BUFFER_FOR_QUALITY_INCREASE_MS
        } else {
            PlayerConfig.ABR_MIN_BUFFER_FOR_QUALITY_INCREASE_MS
        }

    /**
     * Whether a climb to [next] is proven on TV: below 1440p the phone gate is enough, but
     * a top rung needs the top-rung buffer banked and a sustained median from at least five
     * samples covering the rung's bitrate with headroom. A meter that cannot report
     * sustained evidence never climbs.
     */
    private fun tvTopRungClimbAllowed(
        next: VideoStream,
        bufferedAheadMs: Long,
    ): Boolean {
        val nextHeight = qualityHeight(next)
        if (nextHeight < 1080) return true
        val evidence = bandwidthMeter as? SustainedEvidenceSource
        if (nextHeight >= 1440) {
            if (bufferedAheadMs < PlayerConfig.TV_TOP_RUNG_MIN_BUFFERED_MS) return false
            if (evidence == null) return false
            if (evidence.sustainedSampleCount < PlayerConfig.TV_TOP_RUNG_MIN_SAMPLES) return false
        }
        // A 1080p climb on TV also needs demonstrated throughput, not one fast chunk: the
        // low-RAM buffer window is shallow, so climbing on a burst drains it and stalls.
        // A meter that cannot report sustained evidence keeps the old buffer-only gate.
        val sustained = evidence?.sustainedBps ?: return nextHeight < 1440
        return sustained >= (next.bitrate.toLong() * PlayerConfig.SUSTAINED_BANDWIDTH_HEADROOM).toLong()
    }

    /** The rungs around [anchor] whether a quality is pinned or not. A pinned load plays the
     * same ladder with the pin as a track-selector constraint, so switches within it need no reload. */
    fun pinnedLadder(anchor: VideoStream?): List<VideoStream> =
        AdaptiveLadder.rungs(
            anchor,
            getWorkingStreams(),
            // A pinned quality is the viewer's explicit choice: it escapes the decoder gate
            // and the HDR drop the way it escapes the size cap.
            decodes = if (manualQualityHeight == null) decodesRung else null,
            weakDevice = weakDevice,
            preferredCodec = preferredCodecKey,
            familyOrder = familyOrder,
            displaySupportsHdr = displaySupportsHdr || manualQualityHeight != null,
        )

    /** The decoder gate for Auto ladders; null keeps every rung, which is also what tests see. */
    var decodesRung: ((VideoStream) -> Boolean)? = null

    /** The qualities Auto hands to Media3 around [anchor], or none while a quality is pinned. */
    fun adaptiveLadder(anchor: VideoStream?): List<VideoStream> = if (isAdaptiveQualityEnabled) pinnedLadder(anchor) else emptyList()

    /**
     * Constrain the track selector to the pinned height. No-op unless a quality is pinned and
     * its ladder has at least two rungs: a single-representation load already plays only the
     * pin, and a switch before the load lands has nothing to constrain yet.
     */
    fun applyPinConstraint() {
        val pinHeight = manualQualityHeight ?: return
        if (isAdaptiveQualityEnabled) return
        val anchor = currentVideoStream ?: return
        if (!isMultiRungDashSource && pinnedLadder(anchor).size < 2) return
        // A manual pin is an exact box: the selector may not render above or below it.
        switchDashQualitySeamlessly(anchor.height, pinHeight, anchor, exactBox = true)
    }

    /**
     * Whether [targetStream]'s height is a rung of the loaded multi-rung manifest. Call
     * before adopting the target as the current stream. A native manifest carries every
     * format, so any available stream is a rung of it; a generated ladder carries one
     * variant per height, so a target at a carried height resolves to that variant
     * ([loadedRungVariant]) instead of reloading for another family. Only a height the
     * loaded ladder does not carry still needs a reload.
     */
    fun isRungOfLoadedLadder(targetStream: VideoStream): Boolean {
        if (!isMultiRungDashSource) return false
        if (!isAdaptiveLadderActive) return true
        if (loadedLadderStreams.isNotEmpty()) {
            val targetHeight = qualityHeight(targetStream)
            return loadedLadderStreams.any { qualityHeight(it) == targetHeight }
        }
        val anchor = currentVideoStream ?: return false
        return pinnedLadder(anchor).any { qualityHeight(it) == qualityHeight(targetStream) }
    }

    /**
     * The loaded ladder's own variant at [targetStream]'s height, when the target is not
     * itself in the ladder. Null on a native manifest (every family is really there) and
     * when the height is not carried.
     */
    fun loadedRungVariant(targetStream: VideoStream): VideoStream? {
        if (!isAdaptiveLadderActive || loadedLadderStreams.isEmpty()) return null
        if (loadedLadderStreams.any { streamKey(it) == streamKey(targetStream) }) return null
        val targetHeight = qualityHeight(targetStream)
        return loadedLadderStreams.firstOrNull { qualityHeight(it) == targetHeight }
    }

    /**
     * Build quality options list for UI.
     */
    fun buildQualityOptions(): List<QualityOption> {
        return listOf(
            QualityOption(height = 0, label = "Auto", bitrate = 0L),
        ) +
            availableVideoStreams
                .groupBy { "${qualityHeight(it)}_${VideoCodecUtils.codecKeyFromStream(it)}" }
                .values
                .mapNotNull { streams ->
                    val bestStream = streams.minByOrNull { it.bitrate } ?: return@mapNotNull null
                    val height = qualityHeight(bestStream)
                    val codecKey = VideoCodecUtils.codecKeyFromStream(bestStream)
                    val fps = VideoCodecUtils.frameRateFromStream(bestStream)
                    QualityOption(
                        height = height,
                        label = "${VideoCodecUtils.qualityLabelWithFrameRate(height, fps)} ${VideoCodecUtils.codecLabelFromKey(codecKey)}",
                        bitrate = bestStream.bitrate.toLong(),
                        codecKey = codecKey,
                        streamKey = streamKey(bestStream),
                    )
                }.sortedWith(
                    compareByDescending<QualityOption> { it.height }
                        .thenBy { VideoCodecUtils.codecRankWithPreference(it.codecKey, preferredCodecKey, weakDevice, familyOrder) }
                        .thenByDescending { it.bitrate },
                )
    }

    /**
     * The stream a manual pick resolves to: the exact rung when the ladder has it, else the
     * tallest working rung at or below the request — never a rung above it — or the lowest
     * working rung when nothing sits at or below it. The effective pin is the rung actually
     * playing; the request itself is preserved separately for the next video.
     */
    private fun pickManualStream(
        requestedHeight: Int,
        requestedCodec: String? = null,
    ): VideoStream? {
        val working = getWorkingStreams()
        preferredStream(working.filter { qualityHeight(it) == requestedHeight }, requestedCodec)?.let { return it }
        val below = working.filter { qualityHeight(it) < requestedHeight }
        if (below.isNotEmpty()) {
            val height = below.maxOf(::qualityHeight)
            return preferredStream(below.filter { qualityHeight(it) == height }, requestedCodec)
        }
        val above = working.filter { qualityHeight(it) > requestedHeight }
        if (above.isEmpty()) return null
        val height = above.minOf(::qualityHeight)
        return preferredStream(above.filter { qualityHeight(it) == height }, requestedCodec)
    }

    /**
     * The stream a height resolves to: codec preference first, then the lightest
     * bitrate in that family — the same rung the ladder carries, and the one that
     * banks buffer fastest. Picking the heaviest copy both missed the ladder and
     * made the switch fetch more bytes than the height needs.
     */
    private fun preferredStream(
        streams: List<VideoStream>,
        requestedCodec: String? = null,
    ): VideoStream? =
        streams.minWithOrNull(
            compareBy<VideoStream> {
                if (requestedCodec != null && VideoCodecUtils.codecKeyFromStream(it) == requestedCodec) 0 else 1
            }.thenBy { VideoCodecUtils.codecRankWithPreference(it, preferredCodecKey, weakDevice, familyOrder) }
                .thenBy { it.bitrate },
        )

    /**
     * Switch quality by height. Height 0 means auto (adaptive).
     */
    fun switchQualityByHeight(
        height: Int,
        currentPosition: Long,
        videoId: String? = null,
    ): Boolean {
        // Height 0 means Auto (adaptive quality)
        if (height == 0) {
            enableAdaptiveQuality(currentPosition)
            return true
        }

        val requestedHeight = normalizeQualityHeight(height)
        // The rung the tap resolves to: the exact rung when the ladder has it, else the
        // tallest working rung at or below it. A tap that resolves to nothing leaves the
        // mode untouched instead of pinning a height with no stream behind it.
        val targetStream = pickManualStream(requestedHeight)
        if (targetStream == null) {
            Log.w(TAG, "No stream found for ${height}p, available: ${availableVideoStreams.map { qualityHeight(it) }}")
            return false
        }
        val targetHeight = qualityHeight(targetStream)
        if (targetHeight != requestedHeight) {
            Log.w(TAG, "No stream for ${requestedHeight}p, falling back to the nearest rung ${targetHeight}p")
        }

        // The request is recorded even when this video clamps it, and even when the
        // effective rung does not move: the next video asks for the full request again.
        requestedManualHeight = requestedHeight
        requestedManualCodec = null

        // Check if we're already pinned at this rung
        if (manualQualityHeight == targetHeight && currentVideoStream?.let(::streamKey) == streamKey(targetStream)) {
            Log.d(TAG, "Already at ${targetHeight}p, no change needed")
            return false
        }

        // Disable adaptive and set fixed quality
        isAdaptiveQualityEnabled = false
        manualQualityHeight = targetHeight

        Log.d(TAG, "Switching to FIXED quality: ${targetHeight}p")

        // Decide the path before adopting the target: the rung check anchors on the loaded
        // ladder's family, which the current stream still carries.
        val fromStream = currentVideoStream
        val seamless = isRungOfLoadedLadder(targetStream)
        // A carried height in another family resolves to the ladder's variant: the
        // switch stays seamless and the state names the rung actually playing.
        val effectiveStream = if (seamless) loadedRungVariant(targetStream) ?: targetStream else targetStream
        currentVideoStream = effectiveStream
        // Warming a seamless switch races the player's own fetch of the same rung
        // for bandwidth and the cache lock; only a reload needs the head start.
        if (!seamless) onWarmRung?.invoke(targetStream, currentPosition)
        if (seamless) {
            switchDashQualitySeamlessly(effectiveStream.height, targetHeight, effectiveStream, exactBox = true)
        } else {
            onQualitySwitch(targetStream, currentPosition)
        }
        logQualitySwitch(videoId, fromStream, effectiveStream, viaSeamless = seamless, manual = true)

        stateFlow.value =
            stateFlow.value.copy(
                currentQuality = targetHeight,
                effectiveQuality = targetHeight,
                currentQualityKey = streamKey(effectiveStream),
            )
        return true
    }

    fun switchQuality(
        option: QualityOption,
        currentPosition: Long,
        videoId: String? = null,
    ): Boolean {
        option.streamKey?.let { return switchQualityByStreamKey(it, currentPosition, videoId) }
        return switchQualityByHeight(option.height, currentPosition, videoId)
    }

    fun switchQualityByStreamKey(
        streamKey: String,
        currentPosition: Long,
        videoId: String? = null,
    ): Boolean {
        val targetStream = availableVideoStreams.firstOrNull { streamKey(it) == streamKey }
        if (targetStream == null) {
            Log.w(TAG, "No stream found for key=$streamKey")
            return false
        }

        val targetHeight = qualityHeight(targetStream)
        val targetCodec = VideoCodecUtils.codecKeyFromStream(targetStream)
        // Decide the path before adopting the target: the rung check anchors on the loaded
        // ladder, which the current stream still carries.
        val fromStream = currentVideoStream
        val seamless = isRungOfLoadedLadder(targetStream)
        val effectiveStream = if (seamless) loadedRungVariant(targetStream) ?: targetStream else targetStream
        isAdaptiveQualityEnabled = false
        manualQualityHeight = targetHeight
        requestedManualHeight = targetHeight
        requestedManualCodec = targetCodec
        currentVideoStream = effectiveStream
        Log.d(TAG, "Switching to FIXED quality: ${targetHeight}p ${VideoCodecUtils.codecLabelFromKey(targetCodec)}")

        if (!seamless) onWarmRung?.invoke(targetStream, currentPosition)
        if (seamless) {
            switchDashQualitySeamlessly(effectiveStream.height, targetHeight, effectiveStream, exactBox = true)
        } else {
            onQualitySwitch(targetStream, currentPosition)
        }
        logQualitySwitch(videoId, fromStream, effectiveStream, viaSeamless = seamless, manual = true)

        stateFlow.value =
            stateFlow.value.copy(
                currentQuality = targetHeight,
                effectiveQuality = targetHeight,
                currentQualityKey = streamKey(effectiveStream),
            )
        return true
    }

    /**
     * Enable adaptive quality mode. A pinned single-stream source reloads whenever a ladder can
     * take over from it, not only when the starting quality differs — but when the ladder is
     * already loaded, lifting the pin constraint is the whole switch and no reload is needed.
     */
    private fun enableAdaptiveQuality(currentPosition: Long) {
        val alreadyAdapting = isAdaptiveQualityEnabled && isAdaptiveLadderActive
        val wasPinned = manualQualityHeight != null || requestedManualHeight != null
        isAdaptiveQualityEnabled = true
        manualQualityHeight = null
        requestedManualHeight = null
        requestedManualCodec = null

        Log.d(TAG, "Enabling adaptive quality mode")
        applyAdaptiveTrackSelectorDefaults()
        if (alreadyAdapting && !wasPinned) {
            stateFlow.value = stateFlow.value.copy(currentQuality = 0, currentQualityKey = null)
            return
        }

        // The ladder is already loaded — a pinned ladder load, or a native multi-rung manifest —
        // so Media3 adapts over it once the pin constraint is lifted. Reloading here would
        // only discard the buffer. Pin-to-Auto reapplies the start-low ceiling, though:
        // lifting the pin straight to the device cap lets a burst-inflated estimate jump
        // to the top rung and stall, exactly what the fresh-load ceiling prevents.
        if (isMultiRungDashSource) {
            stateFlow.value = stateFlow.value.copy(currentQuality = 0, currentQualityKey = null)
            if (wasPinned) {
                selectSmartInitialQuality()?.let { applyStartLowConstraint(it) }
            } else {
                lastAdaptiveQualityHeight = currentVideoStream?.let(::qualityHeight) ?: 0
            }
            return
        }

        val estimatedBandwidth = bandwidthMeter?.bitrateEstimate ?: PlayerConfig.INITIAL_BANDWIDTH_ESTIMATE
        val targetStream =
            AutoQualityPolicy.cappedInitialPick(getWorkingStreams(), estimatedBandwidth, preferredCodecKey, weakDevice, familyOrder)
        Log.d(TAG, "Auto quality: estimated bandwidth ${estimatedBandwidth / 1_000_000}Mbps -> ${targetStream?.let(::qualityHeight)}p")

        val heightChanges = targetStream != null && qualityHeight(targetStream) != currentVideoStream?.let(::qualityHeight)
        if (targetStream != null && (heightChanges || adaptiveLadder(targetStream).isNotEmpty())) {
            val selectedHeight = qualityHeight(targetStream)
            currentVideoStream = targetStream
            onQualitySwitch(targetStream, currentPosition)

            stateFlow.value =
                stateFlow.value.copy(
                    currentQuality = 0,
                    effectiveQuality = selectedHeight,
                    currentQualityKey = null,
                )
            lastAdaptiveQualityHeight = selectedHeight
        } else {
            stateFlow.value = stateFlow.value.copy(currentQuality = 0, currentQualityKey = null)
            lastAdaptiveQualityHeight = currentVideoStream?.let(::qualityHeight) ?: 0
        }
    }

    /**
     * Check if we can upgrade quality based on current bandwidth.
     * Called periodically when playback is smooth.
     */
    fun checkAdaptiveQualityUpgrade(
        currentPosition: Long,
        bufferedAheadMs: Long = -1L,
    ) {
        if (!isAdaptiveQualityEnabled) return
        val current = currentVideoStream ?: return
        if (isAdaptiveLadderActive) {
            // Media3 owns the ladder, but the load-time ceiling caps it at the start-low rung:
            // raise the ceiling one rung only once the buffer proves the link sustains more.
            // A pinned quality never reaches here (guard above), so this cannot raise a pin.
            if (bufferedAheadMs < abrMinBufferForQualityIncreaseMs()) return
            val estimatedBandwidth = bandwidthMeter?.bitrateEstimate ?: return
            val ceilingStream =
                getWorkingStreams()
                    .filter { qualityHeight(it) == lastAdaptiveQualityHeight }
                    .minWithOrNull(
                        compareBy<VideoStream> { VideoCodecUtils.codecRankWithPreference(it, preferredCodecKey, weakDevice, familyOrder) }
                            .thenBy { it.bitrate },
                    ) ?: current
            val next =
                AutoQualityPolicy.stepUp(ceilingStream, getWorkingStreams(), estimatedBandwidth, preferredCodecKey, weakDevice, familyOrder)
                    ?: return
            val nextHeight = qualityHeight(next)
            if (nextHeight == lastAdaptiveQualityHeight) return
            val decoderCap = decoderLimitedMaxHeight
            if (decoderCap != null && nextHeight > decoderCap) return
            if (isTelevision && !tvTopRungClimbAllowed(next, bufferedAheadMs)) return
            val now = System.currentTimeMillis()
            if (now - lastQualitySwitchTime < MIN_QUALITY_SWITCH_INTERVAL_MS) return
            currentVideoStream = next
            lastAdaptiveQualityHeight = nextHeight
            lastQualitySwitchTime = now
            // One rung at a time, deliberately: on a 2 GB TV a jump to the top rung on a
            // burst estimate drains the shallow buffer before the ABR can react. The
            // ceiling is ceiling-only, so stepping back down inside it is instant.
            switchDashQualitySeamlessly(next.height, nextHeight, exactBox = false)
            Log.d(
                TAG,
                "Adaptive UPGRADE (ladder): ${qualityHeight(ceilingStream)}p -> ${nextHeight}p (bufferedAhead=${bufferedAheadMs}ms)",
            )
            stateFlow.value =
                stateFlow.value.copy(
                    currentQuality = 0,
                    effectiveQuality = nextHeight,
                    currentQualityKey = null,
                )
            return
        }
        // Same gate as the ladder branch above: a reload-based step-up on a shallow buffer
        // discards what little is banked and reloads at a rung the link may not carry.
        if (bufferedAheadMs < abrMinBufferForQualityIncreaseMs()) return
        val estimatedBandwidth = bandwidthMeter?.bitrateEstimate ?: return
        val next =
            AutoQualityPolicy.stepUp(current, getWorkingStreams(), estimatedBandwidth, preferredCodecKey, weakDevice, familyOrder) ?: return
        val decoderCap = decoderLimitedMaxHeight
        if (decoderCap != null && qualityHeight(next) > decoderCap) return
        if (isTelevision && !tvTopRungClimbAllowed(next, bufferedAheadMs)) return
        Log.d(
            TAG,
            "Adaptive UPGRADE: ${qualityHeight(current)}p -> ${qualityHeight(next)}p (bandwidth: ${estimatedBandwidth / 1_000_000}Mbps)",
        )
        performAdaptiveQualitySwitch(next, currentPosition)
    }

    /**
     * One stable telemetry line per stall event, kept in-app for the Diagnostics report.
     * The stream is passed in because the ladder-build call sites log the anchor stream,
     * which the manager may not have adopted yet.
     */
    fun logPlayStall(
        videoId: String?,
        stream: VideoStream?,
        bufferedAheadMs: Long,
    ) {
        val itag =
            stream?.itagItem?.id?.toString()
                ?: runCatching { stream?.id }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "?"
        ShivLog.i(
            "playStall id=${videoId ?: "?"} itag=$itag h=${stream?.let(::qualityHeight) ?: 0}p " +
                "br=${stream?.bitrate?.toLong() ?: -1L} est=${bandwidthMeter?.bitrateEstimate ?: -1L} " +
                "bufAheadMs=$bufferedAheadMs rebuffers=$consecutiveBufferingCount " +
                "ladder=${if (isAdaptiveLadderActive) "y" else "n"} pinned=${if (isAdaptiveQualityEnabled) "n" else "y"}",
        )
    }

    /**
     * One stable telemetry line per quality switch, kept in-app for the Diagnostics report.
     * The effective rung is the target stream: on a reload it is the stream the reload loads,
     * on a seamless switch it is the rung the selector is constrained to. `src` is the loaded
     * source's shape, so a future report can tell a real step-down from a state-only one.
     */
    fun logQualitySwitch(
        videoId: String?,
        fromStream: VideoStream?,
        targetStream: VideoStream?,
        viaSeamless: Boolean,
        manual: Boolean = false,
    ) {
        val itag =
            targetStream?.itagItem?.id?.toString()
                ?: runCatching { targetStream?.id }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "?"
        ShivLog.i(
            "qualitySwitch id=${videoId ?: "?"} from=${fromStream?.let(::qualityHeight) ?: 0}p " +
                "to=${targetStream?.let(::qualityHeight) ?: 0}p itag=$itag " +
                "via=${if (viaSeamless) "seamless" else "reload"} src=${if (isMultiRungDashSource) "ladder" else "single"} " +
                "origin=${if (manual) "manual" else "auto"}",
        )
    }

    /**
     * The decoder cannot sustain the current rung — dropped frames faster than the eye can
     * miss, while the buffer stays full and the bandwidth estimate stays high. In Auto mode
     * it steps down through the same stall path a rebuffer takes, and caps this video's
     * climb at the rung it landed on so Auto does not climb back into the stutter. A manual
     * pick stays locked: the rung stutters at the height the viewer chose instead of the
     * player dropping to one they did not choose. True when the rung actually moved down.
     */
    fun onDecoderOverload(
        currentPosition: Long,
        videoId: String?,
        bufferedAheadMs: Long,
    ): Boolean {
        // A manual pick stays locked: only Auto steps down on a decoder overload.
        if (manualQualityHeight != null) {
            Log.d(TAG, "Decoder overload ignored: manual quality ${manualQualityHeight}p stays locked")
            return false
        }
        val current = currentVideoStream ?: return false
        val before = qualityHeight(current)
        if (isTelevision) {
            // A decoder overload is not a bandwidth problem — the link is fine — so the
            // bandwidth jump-down below would land on the same rung. Step straight to a
            // known-good rung instead: the tallest VP9/H.264 rung at or below 1080p, or
            // two rungs down when no such rung exists.
            val target = tvSafeStepDown(current)
            if (target != null) {
                if (isAdaptiveQualityEnabled) {
                    performAdaptiveQualitySwitch(target, currentPosition, force = true, videoId = videoId)
                } else {
                    switchQualityByStreamKey(streamKey(target), currentPosition, videoId)
                }
                val after = currentVideoStream?.let(::qualityHeight) ?: return false
                if (after >= before) return false
                decoderLimitedMaxHeight = after
                Log.d(TAG, "Decoder overload (TV): ${before}p -> ${after}p, capped climb at ${after}p")
                return true
            }
            // No safe rung exists: fall through to the stall path below.
        }
        checkAdaptiveQualityDowngrade(
            forceCheck = true,
            currentPosition = currentPosition,
            videoId = videoId,
            bufferedAheadMs = bufferedAheadMs,
        )
        val after = currentVideoStream?.let(::qualityHeight) ?: return false
        if (after >= before) return false
        decoderLimitedMaxHeight = after
        return true
    }

    /**
     * The TV safe rung for [current]: the tallest VP9/H.264 rung at or below 1080p other
     * than the current stream, or two rungs down in the same family when no such rung
     * exists. Null when even two steps down have nowhere to go.
     */
    private fun tvSafeStepDown(current: VideoStream): VideoStream? {
        val safeFamilies = setOf("vp9", "h264")
        val currentKey = streamKey(current)
        val safe =
            getWorkingStreams()
                .filter { streamKey(it) != currentKey && qualityHeight(it) <= PlayerConfig.TV_SAFE_MAX_HEIGHT }
                .filter { VideoCodecUtils.codecKeyFromStream(it) in safeFamilies }
                .minWithOrNull(
                    compareByDescending<VideoStream> { qualityHeight(it) }
                        .thenBy { VideoCodecUtils.codecRankWithPreference(it, preferredCodecKey, weakDevice, familyOrder) }
                        .thenBy { it.bitrate },
                )
        if (safe != null) return safe
        val oneDown =
            AutoQualityPolicy.stepDown(current, getWorkingStreams(), preferredCodecKey, weakDevice, familyOrder)
                ?: return null
        return AutoQualityPolicy.stepDown(oneDown, getWorkingStreams(), preferredCodecKey, weakDevice, familyOrder) ?: oneDown
    }

    /**
     * Check if we need to downgrade quality due to buffering or low bandwidth.
     */
    fun checkAdaptiveQualityDowngrade(
        forceCheck: Boolean,
        currentPosition: Long,
        videoId: String? = null,
        bufferedAheadMs: Long = -1L,
    ) {
        // A ladder source stalls too: Media3's ABR keeps the top rung while the link cannot
        // sustain it, so the stall safety net (forceCheck) must act even while the ladder
        // is active. Only the periodic bandwidth check stands down to Media3.
        if (isAdaptiveLadderActive && !forceCheck) return
        // A manual pick stays locked: the periodic bandwidth check never moves it, and a
        // stall episode is logged but does not step it down either — the viewer chose this
        // rung, so the player keeps buffering and retrying at it instead of dropping to
        // one they did not choose. Only Auto steps down, on a stall or on low bandwidth.
        if (!isAdaptiveQualityEnabled) {
            if (!forceCheck) return
            logPlayStall(videoId, currentVideoStream, bufferedAheadMs)
            return
        }
        val current = currentVideoStream ?: return
        val streams = getWorkingStreams()
        if (forceCheck) {
            val estimatedBandwidth = bandwidthMeter?.bitrateEstimate
            // A stall is ground truth even when the estimate is burst-inflated: jumpDown
            // returns null then (the fitting rung is not below the current one) and the net
            // used to log and do nothing while the video sat stopped. Step one rung down.
            val lower =
                estimatedBandwidth?.let { AutoQualityPolicy.jumpDown(current, streams, it, preferredCodecKey, weakDevice, familyOrder) }
                    ?: AutoQualityPolicy.stepDown(current, streams, preferredCodecKey, weakDevice, familyOrder)
            // No lower rung exists: already at the bottom, so the stall is the link, not the
            // choice. Log it so the report shows the net fired and had nowhere to go.
            logPlayStall(videoId, current, bufferedAheadMs)
            if (lower == null) return
            // One stall episode, one switch: the tracker re-reports every second while
            // buffering, and switching on every report cascaded reloads to the bottom rung.
            if (isTelevision &&
                lastQualitySwitchTime > 0L &&
                System.currentTimeMillis() - lastQualitySwitchTime < PlayerConfig.TV_STALL_SWITCH_COOLDOWN_MS
            ) {
                Log.d(TAG, "Adaptive DOWNGRADE (buffering): held by the TV stall-switch cooldown")
                return
            }
            Log.d(TAG, "Adaptive DOWNGRADE (buffering): ${qualityHeight(current)}p -> ${qualityHeight(lower)}p")
            // A stall is ground truth, so the stall path skips the switch debounce: the
            // 19:34:48 stall in Report 55 logged but did not switch because the debounce held
            // it 3 s after the previous switch. One decision per 3-stall episode (the caller
            // resets the count after each forceCheck) keeps this from thrashing.
            performAdaptiveQualitySwitch(lower, currentPosition, force = true, videoId = videoId)
            return
        }
        val estimatedBandwidth = bandwidthMeter?.bitrateEstimate ?: return
        val lower = AutoQualityPolicy.jumpDown(current, streams, estimatedBandwidth, preferredCodecKey, weakDevice, familyOrder) ?: return
        logPlayStall(videoId, current, bufferedAheadMs)
        Log.d(
            TAG,
            "Adaptive DOWNGRADE (low bandwidth): ${qualityHeight(current)}p -> ${qualityHeight(lower)}p " +
                "(bandwidth: ${estimatedBandwidth / 1_000_000}Mbps)",
        )
        performAdaptiveQualitySwitch(lower, currentPosition, videoId = videoId)
    }

    /**
     * Perform the actual quality switch for adaptive mode.
     * Includes time-based debounce to prevent rapid switching; a stall ([force]) skips it.
     */
    private fun performAdaptiveQualitySwitch(
        targetStream: VideoStream,
        currentPosition: Long,
        force: Boolean = false,
        videoId: String? = null,
    ) {
        // Automatic switches only run in Auto mode: every caller is gated, and this guard
        // keeps a future caller from moving a pinned rung by mistake.
        if (!isAdaptiveQualityEnabled) return
        val targetHeight = qualityHeight(targetStream)
        // Don't switch if we just switched recently (same height debounce)
        if (targetHeight == lastAdaptiveQualityHeight) {
            Log.d(TAG, "Adaptive: Skipping switch, already at ${targetHeight}p")
            return
        }

        val now = System.currentTimeMillis()
        if (!force && now - lastQualitySwitchTime < MIN_QUALITY_SWITCH_INTERVAL_MS) {
            Log.d(
                TAG,
                "Adaptive: Debouncing quality switch (${now - lastQualitySwitchTime}ms since last switch, min=${MIN_QUALITY_SWITCH_INTERVAL_MS}ms)",
            )
            return
        }

        // Decide the path before adopting the target: the rung check anchors on the loaded
        // ladder's family, which the current stream still carries.
        val fromStream = currentVideoStream
        val seamless = isRungOfLoadedLadder(targetStream)
        // Only a reload warms: a seamless switch fetches through the player itself,
        // and a parallel warm of the same rung only competes with it.
        if (!seamless) onWarmRung?.invoke(targetStream, currentPosition)
        currentVideoStream = targetStream
        lastAdaptiveQualityHeight = targetHeight
        lastQualitySwitchTime = now

        if (seamless) {
            // The rung is already in the loaded manifest: move the ceiling and keep the
            // buffer. Reloading here would discard it for no gain — the ladder does not
            // change. Ceiling-only, so the ABR can still step below the target on a dip.
            switchDashQualitySeamlessly(targetStream.height, targetHeight, exactBox = false)
        } else {
            // The ladder source survives a reload, so move the selector ceiling to the new rung
            // first or Media3 keeps rendering the old one.
            if (isAdaptiveLadderActive) {
                switchDashQualitySeamlessly(targetStream.height, targetHeight, exactBox = false)
            }
            onQualitySwitch(targetStream, currentPosition)
        }
        logQualitySwitch(videoId, fromStream, targetStream, viaSeamless = seamless)

        stateFlow.value =
            stateFlow.value.copy(
                currentQuality = 0,
                effectiveQuality = targetHeight,
                currentQualityKey = null,
            )
    }

    /**
     * Switch quality seamlessly via TrackSelector on a DASH source.
     *
     * Auto moves a ceiling only ([exactBox] false): minimum size stays 0, so Media3's
     * ABR renders any rung at or below the ceiling and steps down inside the ladder the
     * moment the link dips, while the device cap and display viewport still bound it.
     * A manual pin is an exact box ([exactBox] true): minimum and maximum both name the
     * rung, the viewport is cleared so a rung above the display still plays, and the
     * tapped family leads the mime preference.
     */
    private fun switchDashQualitySeamlessly(
        maxHeight: Int,
        qualityHeight: Int,
        targetStream: VideoStream? = null,
        exactBox: Boolean,
    ) {
        trackSelector?.let { selector ->
            val mimeTypes =
                if (exactBox && targetStream != null && tvMimeTypes == null) {
                    VideoCodecUtils.preferredVideoMimeTypes(VideoCodecUtils.codecKeyFromStream(targetStream))
                } else {
                    tvMimeTypes ?: PlayerConfig.PREFERRED_VIDEO_MIME_TYPES
                }
            val builder =
                selector
                    .buildUponParameters()
                    .setPreferredVideoMimeTypes(*mimeTypes)
            if (exactBox) {
                builder
                    .clearViewportSizeConstraints()
                    .setMinVideoSize(0, (maxHeight - 1).coerceAtLeast(0))
                    .setMaxVideoSize(Int.MAX_VALUE, maxHeight)
            } else {
                builder
                    .resetVideoSizeTo(videoSizeCap)
                    .setMinVideoSize(0, 0)
                    .setMaxVideoSize(
                        videoSizeCap.maxWidth,
                        minOf(videoSizeCap.maxHeight, maxHeight),
                    )
            }
            selector.setParameters(builder.build())
            Log.d(
                TAG,
                "DASH seamless quality switch: ${if (exactBox) "exact" else "ceiling"} " +
                    "raw max height ${maxHeight}px for ${qualityHeight}p",
            )
        }
    }

    /**
     * Apply default track selector parameters for adaptive quality.
     */
    fun applyAdaptiveTrackSelectorDefaults() {
        trackSelector?.let { selector ->
            selector.setParameters(adaptiveTrackSelectorDefaults(selector.buildUponParameters(), videoSizeCap, tvMimeTypes).build())
        }
    }

    private fun streamKey(stream: VideoStream): String = stream.getContent().takeIf { it.isNotBlank() } ?: stream.hashCode().toString()

    private fun failureVariantKey(stream: VideoStream): String {
        val height = qualityHeight(stream)
        val codec = VideoCodecUtils.codecKeyFromStream(stream)
        val itag =
            stream.itagItem?.id?.toString()
                ?: runCatching { stream.id }.getOrNull()?.takeIf { it.isNotBlank() }
        return listOfNotNull("${height}p", codec, itag?.let { "itag=$it" }).joinToString("|")
    }

    /**
     * Increment buffering count for adaptive quality tracking.
     */
    fun incrementBufferingCount() {
        // Counted in pinned mode too, so the stall is logged per episode even though a
        // manual pick no longer steps down on it (see checkAdaptiveQualityDowngrade).
        consecutiveBufferingCount++
    }

    /**
     * Reset buffering count (called when playback is smooth).
     */
    fun resetBufferingCount() {
        consecutiveBufferingCount = 0
    }

    /**
     * Check if buffering threshold is reached for quality downgrade. On TV one stall
     * episode is enough — the stall net is the only thing that steps a 4K rung down while
     * the buffer stays full — while phones keep the three-episode threshold. The threshold
     * only ever steps Auto down; a manual pick holds at any count.
     */
    fun hasReachedBufferingThreshold(): Boolean =
        consecutiveBufferingCount >=
            if (isTelevision) {
                PlayerConfig.TV_BUFFERING_COUNT_THRESHOLD
            } else {
                PlayerConfig.BUFFERING_COUNT_THRESHOLD
            }

    /**
     * Update bandwidth check time.
     */
    fun updateBandwidthCheckTime() {
        lastBandwidthCheckTime = System.currentTimeMillis()
    }

    /**
     * Check if enough time has passed since last bandwidth check.
     */
    fun shouldCheckBandwidth(): Boolean {
        val currentTime = System.currentTimeMillis()
        return currentTime - lastBandwidthCheckTime >= PlayerConfig.BANDWIDTH_CHECK_INTERVAL_MS
    }

    /**
     * Attempt quality downgrade when stream is corrupted.
     * Returns the new stream or null if no alternatives available.
     */
    fun attemptQualityDowngrade(): VideoStream? {
        if (!isAdaptiveQualityEnabled) {
            Log.w(TAG, "Manual quality selected - skipping automatic downgrade")
            return currentVideoStream
        }

        val workingStreams = getWorkingStreams()

        if (workingStreams.isEmpty()) {
            Log.e(TAG, "No working streams available - all streams failed")
            return null
        }

        if (failedStreamUrls.size >= availableVideoStreams.size) {
            Log.e(TAG, "All available streams exhausted - stopping playback")
            return null
        }

        // Prefer MP4 over WebM for better compatibility
        val lowerQualityStream =
            workingStreams
                .sortedWith(
                    compareBy(
                        { it.format?.mimeType?.contains("webm", ignoreCase = true) == true },
                        { qualityHeight(it) },
                    ),
                ).firstOrNull()

        if (lowerQualityStream != null) {
            val lowerHeight = qualityHeight(lowerQualityStream)
            Log.w(
                TAG,
                "Downgrading quality to ${lowerHeight}p (${lowerQualityStream.format?.mimeType}) - Failed: ${failedStreamUrls.size}/${availableVideoStreams.size}",
            )
            currentVideoStream = lowerQualityStream
            streamErrorCount = 0

            stateFlow.value =
                stateFlow.value.copy(
                    currentQuality = lowerHeight,
                    currentQualityKey = streamKey(lowerQualityStream),
                    isBuffering = true,
                )

            return lowerQualityStream
        }

        return null
    }

    fun fallbackToAlternateCodec(currentPosition: Long): Boolean {
        val current = currentVideoStream ?: return false
        val failingCodec = VideoCodecUtils.codecKeyFromStream(current)
        if (!failingCodec.equals("av1", ignoreCase = true)) return false

        val currentHeight = qualityHeight(current)

        val candidate =
            getWorkingStreams()
                .filter { !VideoCodecUtils.codecKeyFromStream(it).equals("av1", ignoreCase = true) }
                .minWithOrNull(
                    compareBy<VideoStream> { kotlin.math.abs(qualityHeight(it) - currentHeight) }
                        .thenBy { VideoCodecUtils.playbackCodecRank(it) }
                        .thenBy { it.bitrate },
                )
        if (candidate == null) {
            Log.w(TAG, "Codec fallback: no non-AV1 stream available for ${currentHeight}p")
            return false
        }

        val targetHeight = qualityHeight(candidate)
        // A manual pick stays locked: the codec may change at the same rung, but the
        // resolution never drops to a lower rung on its own. Only Auto falls back down.
        // Checked before the current stream is marked failed, so refusing the fallback
        // leaves the pinned stream untouched for the denial recovery to re-resolve.
        if (!isAdaptiveQualityEnabled && targetHeight != currentHeight) {
            Log.w(TAG, "Codec fallback: manual ${currentHeight}p has no non-AV1 stream at the same height — keeping it")
            return false
        }
        markStreamFailed(current.getContent())

        val targetCodec = VideoCodecUtils.codecKeyFromStream(candidate)
        currentVideoStream = candidate
        streamErrorCount = 0
        lastAdaptiveQualityHeight = targetHeight
        if (!isAdaptiveQualityEnabled) manualQualityHeight = targetHeight

        Log.w(
            TAG,
            "Codec fallback: ${VideoCodecUtils.codecLabelFromKey(
                failingCodec,
            )} ${currentHeight}p gated by CDN (403) → ${VideoCodecUtils.codecLabelFromKey(targetCodec)} ${targetHeight}p",
        )

        onQualitySwitch(candidate, currentPosition)

        stateFlow.value =
            stateFlow.value.copy(
                currentQuality = if (isAdaptiveQualityEnabled) 0 else targetHeight,
                effectiveQuality = targetHeight,
                currentQualityKey = if (isAdaptiveQualityEnabled) null else streamKey(candidate),
                isBuffering = true,
                error = null,
            )
        return true
    }
}
