package io.github.shivytyahoo.glidetube.player.factory

import android.os.Handler
import android.os.Looper
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import io.github.shivytyahoo.glidetube.player.quality.MAX_ESTIMATE_BPS
import io.github.shivytyahoo.glidetube.player.quality.SustainedBandwidth
import io.github.shivytyahoo.glidetube.player.quality.SustainedEvidenceSource

/**
 * A [BandwidthMeter] that never reports more than the link has sustained: the delegate meter's
 * own estimate is trusted while few transfers have completed, then capped at the median
 * throughput of the last few transfers with headroom. The delegate already sees every
 * transfer — ExoPlayer registers its meter as the transfer listener — so the cap is fed from
 * the delegate's own bandwidth samples, with no second listener on the data sources.
 */
@UnstableApi
internal class CappedBandwidthMeter(
    private val delegate: DefaultBandwidthMeter,
    // On TV the sustained median needs five samples before it is trusted for a 4K climb;
    // phones keep the three-sample window they have today.
    isTelevision: Boolean = false,
) : BandwidthMeter,
    SustainedEvidenceSource {
    private val sustained =
        SustainedBandwidth(
            minSamples =
                if (isTelevision) {
                    PlayerConfig.TV_TOP_RUNG_MIN_SAMPLES
                } else {
                    PlayerConfig.SUSTAINED_BANDWIDTH_MIN_SAMPLES
                },
        )

    /** Samples the sustained median rests on; the TV climb gate requires five. */
    override val sustainedSampleCount: Int
        get() = sustained.sampleCount

    /** Median throughput of the recent transfers, or null until enough samples exist. */
    override val sustainedBps: Long?
        get() = sustained.sustainedBps

    init {
        delegate.addEventListener(
            Handler(Looper.getMainLooper()),
            object : BandwidthMeter.EventListener {
                override fun onBandwidthSample(
                    elapsedMs: Int,
                    bytesTransferred: Long,
                    bitrateEstimate: Long,
                ) {
                    sustained.recordSample(bytesTransferred, elapsedMs.toLong())
                }
            },
        )
    }

    override fun getBitrateEstimate(): Long {
        // No estimate above the ceiling is trusted: a burst phase reads far past the
        // sustained link, and no rung decision needs more than the ceiling.
        val raw = minOf(delegate.bitrateEstimate, MAX_ESTIMATE_BPS)
        val cap =
            sustained.sustainedBps?.let {
                (it * PlayerConfig.SUSTAINED_BANDWIDTH_HEADROOM)
                    .toLong()
                    .coerceAtLeast(PlayerConfig.SUSTAINED_BANDWIDTH_FLOOR_BPS)
            } ?: return raw
        return minOf(raw, cap, MAX_ESTIMATE_BPS)
    }

    override fun getTimeToFirstByteEstimateUs(): Long = delegate.timeToFirstByteEstimateUs

    override fun getTransferListener(): TransferListener? = delegate.transferListener

    override fun addEventListener(
        handler: Handler,
        eventListener: BandwidthMeter.EventListener,
    ) {
        delegate.addEventListener(handler, eventListener)
    }

    override fun removeEventListener(eventListener: BandwidthMeter.EventListener) {
        delegate.removeEventListener(eventListener)
    }
}
