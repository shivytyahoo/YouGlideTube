package io.github.shivytyahoo.glidetube.player.quality

/**
 * Whether the decoder is keeping up, judged on Media3's dropped-frame reports: a rung the
 * hardware cannot sustain drops frames while the audio clock still advances, so neither the
 * rebuffer stall net nor the bandwidth ABR ever sees it — the buffer stays full and the
 * estimate stays high. Thirty dropped frames inside ten seconds is the overload line: a
 * healthy decoder drops a frame here and there, a struggling 4K one drops dozens a second.
 * The window keeps scattered drops across a long video from adding up to a step-down, and
 * the one-shot flag means one format change earns at most one step-down — the next rung
 * gets its own window. A format change resets both, so stepping down re-arms the policy
 * for the rung that replaces it.
 */
internal class DecoderOverloadPolicy(
    // A TV decoder that drops ~20 frames in 10 s already stutters visibly while the buffer
    // stays full, so the TV line is drawn there; a phone keeps the 30-frame line it has today.
    private val isTelevision: Boolean = false,
) {
    companion object {
        const val OVERLOAD_DROPPED_FRAMES = 30
        const val TV_OVERLOAD_DROPPED_FRAMES = 20
        const val OVERLOAD_WINDOW_MS = 10_000L
    }

    private val overloadDroppedFrames = if (isTelevision) TV_OVERLOAD_DROPPED_FRAMES else OVERLOAD_DROPPED_FRAMES

    private val batches = ArrayDeque<Pair<Int, Long>>()
    private var windowMs = 0L
    private var overloadReported = false

    fun onFormatChanged() {
        batches.clear()
        windowMs = 0L
        overloadReported = false
    }

    /**
     * One dropped-frame report: [dropped] frames late over [elapsedMs] since the last
     * report. True the first time the drops inside the window reach the overload line.
     */
    fun onDroppedFrames(
        dropped: Int,
        elapsedMs: Long,
    ): Boolean {
        if (overloadReported || dropped <= 0) return false
        val span = elapsedMs.coerceIn(0L, OVERLOAD_WINDOW_MS)
        batches.addLast(dropped to span)
        windowMs += span
        while (windowMs > OVERLOAD_WINDOW_MS && batches.isNotEmpty()) {
            windowMs -= batches.removeFirst().second
        }
        if (batches.sumOf { it.first } < overloadDroppedFrames) return false
        overloadReported = true
        return true
    }
}
