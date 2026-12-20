package io.github.shivytyahoo.glidetube.player.quality

import io.github.shivytyahoo.glidetube.player.config.PlayerConfig

/**
 * The sustained throughput of completed transfers, as a guard against the bandwidth meter's
 * burst-inflated estimate: the first chunk of a fetch arrives in a burst, so a single sample
 * can claim a hundred times the link's real speed. The median of the last few samples is
 * immune to that — one burst sample cannot move it — while still following a genuinely faster
 * or slower link within a few transfers. Null until enough samples exist, so an early pick
 * never trusts a half-formed window.
 */
internal class SustainedBandwidth(
    // TV climbs to the top rungs need five samples before the median is trusted; phones
    // keep the three-sample window they have today.
    private val minSamples: Int = PlayerConfig.SUSTAINED_BANDWIDTH_MIN_SAMPLES,
) {
    private val samples = ArrayDeque<Long>()

    /** How many samples the window holds: the TV climb gate reads this, not just the median. */
    @get:Synchronized
    val sampleCount: Int
        get() = samples.size

    /**
     * One completed transfer: [bytesTransferred] bytes in [elapsedMs] milliseconds.
     * Small or near-instant transfers are ignored: a few kilobytes served from cache or
     * a burst head measures the burst, not the link, and one such sample claims hundreds
     * of megabits on a slow connection. Throughput is capped at [MAX_ESTIMATE_BPS] for
     * the same reason — no rung decision needs more.
     */
    @Synchronized
    fun recordSample(
        bytesTransferred: Long,
        elapsedMs: Long,
    ) {
        if (bytesTransferred < MIN_SAMPLE_BYTES || elapsedMs < MIN_SAMPLE_MS) return
        val throughputBps =
            (bytesTransferred * 8L * 1_000L / elapsedMs).coerceAtMost(MAX_ESTIMATE_BPS)
        samples.addLast(throughputBps)
        while (samples.size > PlayerConfig.SUSTAINED_BANDWIDTH_WINDOW_SAMPLES) samples.removeFirst()
    }

    /** Median throughput of the recent samples in bits per second, or null when too few. */
    @get:Synchronized
    val sustainedBps: Long?
        get() {
            if (samples.size < minSamples) return null
            val sorted = samples.sorted()
            return sorted[sorted.size / 2]
        }
}

/** Smallest transfer that measures the link rather than a cache hit or burst head. */
internal const val MIN_SAMPLE_BYTES = 128L * 1024L

/** Shortest transfer that measures the link rather than a burst head. */
internal const val MIN_SAMPLE_MS = 30L

/** Ceiling on any bandwidth estimate a rung decision trusts. */
internal const val MAX_ESTIMATE_BPS = 60_000_000L
