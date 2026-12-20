package io.github.shivytyahoo.glidetube.player.stream

import io.github.shivytyahoo.glidetube.player.sabr.SabrRoutingPolicy

/**
 * Who wins the direct-client race: the token-free fast clients (VISIONOS, then
 * IOS_PRODUCER, sequential) against the first gated client (ANDROID_VR) started
 * alongside them so its latency overlaps instead of adding.
 *
 * The gated branch never wins merely by answering first: its URLs are the ones GVS
 * cuts off mid-playback, so it wins only after the fast branch has failed or timed
 * out. A quality-incomplete fast result (below the upgrade floor) is likewise not
 * accepted while a fuller gated result is still pending — and a fuller gated result
 * beats it. A complete fast result wins at once, cancelling the gated branch, so the
 * common path pays no extra latency.
 */
internal object ClientRacePolicy {
    enum class Winner {
        FAST,
        GATED,
        WAIT,
    }

    /**
     * @param fastHeight tallest rung the fast branch returned, null when it failed.
     * @param gatedHeight tallest rung the gated branch returned, null when it failed.
     * @param fastTimedOut the race deadline passed with the fast branch still running:
     *   start speed wins over waiting out the whole sequential fast ladder.
     */
    fun decide(
        fastDone: Boolean,
        fastHeight: Int?,
        gatedDone: Boolean,
        gatedHeight: Int?,
        fastTimedOut: Boolean = false,
    ): Winner {
        if (!fastDone) {
            // The gated branch may only take over once the fast branch has had its
            // chance: failed, or past the race deadline with a complete result in hand.
            return if (fastTimedOut && gatedDone && gatedHeight != null && !isIncomplete(gatedHeight)) {
                Winner.GATED
            } else {
                Winner.WAIT
            }
        }
        if (fastHeight == null) {
            return when {
                !gatedDone -> Winner.WAIT
                gatedHeight != null -> Winner.GATED
                else -> Winner.FAST
            }
        }
        if (!isIncomplete(fastHeight)) return Winner.FAST
        // Quality-incomplete: reject it while a fuller result may still land.
        if (!gatedDone) return Winner.WAIT
        return if (gatedHeight != null && gatedHeight > fastHeight) Winner.GATED else Winner.FAST
    }

    fun isIncomplete(height: Int): Boolean = SabrRoutingPolicy.shouldAttemptSabrUpgrade(height)
}
