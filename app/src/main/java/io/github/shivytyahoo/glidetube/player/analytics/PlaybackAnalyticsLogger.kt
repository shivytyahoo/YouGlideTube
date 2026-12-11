package io.github.shivytyahoo.glidetube.player.analytics

import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import io.github.shivytyahoo.glidetube.player.error.PlayerDiagnostics
import io.github.shivytyahoo.glidetube.player.quality.DecoderOverloadPolicy
import kotlin.math.roundToInt

@UnstableApi
class PlaybackAnalyticsLogger(
    private val tag: String,
    private val videoIdProvider: () -> String? = { null },
    // Fires once per format when the decoder cannot sustain the rung; null leaves the
    // logger as a reporter only, which is what the Shorts pool uses.
    private val onDecoderOverload: (() -> Unit)? = null,
    // TV decoders trip the overload line at 20 dropped frames, not 30 (see
    // DecoderOverloadPolicy); the Shorts pool leaves this false and only reports.
    private val isTelevision: Boolean = false,
) : AnalyticsListener {
    private var activeDecoderName: String? = null
    private var activeFormatSummary: String = "unknown"
    private var droppedFramesSinceFormatChange: Int = 0
    private val overloadPolicy = DecoderOverloadPolicy(isTelevision)

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        droppedFramesSinceFormatChange = 0
        overloadPolicy.onFormatChanged()
        activeFormatSummary = format.summary()
        PlayerDiagnostics.logInfo(
            tag,
            "Video format: videoId=${videoIdProvider() ?: "unknown"} $activeFormatSummary",
        )
    }

    override fun onVideoDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        activeDecoderName = decoderName
        val isSoftware =
            decoderName.startsWith("c2.android.") ||
                decoderName.startsWith("OMX.google.")
        val message =
            "Video decoder: $decoderName (${if (isSoftware) "SOFTWARE" else "hardware"}) " +
                "init=${initializationDurationMs}ms format=$activeFormatSummary"
        if (isSoftware) {
            PlayerDiagnostics.logWarning(tag, "⚠ SOFTWARE video decode — high battery cost. $message")
        } else {
            PlayerDiagnostics.logInfo(tag, message)
        }
    }

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrames: Int,
        elapsedMs: Long,
    ) {
        droppedFramesSinceFormatChange += droppedFrames
        val severity =
            if (droppedFrames >= 5 || droppedFramesSinceFormatChange >= 20) {
                "Dropped video frames"
            } else {
                "Minor video frame drops"
            }
        PlayerDiagnostics.logWarning(
            tag,
            "$severity: +$droppedFrames in ${elapsedMs}ms, total=$droppedFramesSinceFormatChange, " +
                "decoder=${activeDecoderName ?: "unknown"}, format=$activeFormatSummary, " +
                "videoId=${videoIdProvider() ?: "unknown"}",
        )
        if (overloadPolicy.onDroppedFrames(droppedFrames, elapsedMs)) onDecoderOverload?.invoke()
    }

    private fun Format.summary(): String {
        val frameRateText = if (frameRate > 0f) " ${frameRate.roundToInt()}fps" else ""
        val bitrateText = if (bitrate > 0) " ${bitrate / 1000}kbps" else ""
        val codecText = codecs?.takeIf { it.isNotBlank() }?.let { " codecs=$it" }.orEmpty()
        return "${sampleMimeType ?: "unknown"} ${width}x$height$frameRateText$bitrateText$codecText".trim()
    }
}
